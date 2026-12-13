package rocks.minestom.crafting;

import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.minestom.server.item.Material;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ItemTagManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(ItemTagManager.class);

    private final Map<Key, Set<Material>> resolved;

    public ItemTagManager(Path tagDirectory) {
        this.resolved = new HashMap<>();
        var definitions = new HashMap<Key, List<Entry>>();

        try (var files = Files.walk(tagDirectory)) {
            files.filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".json"))
                .sorted().forEach(path -> readDefinition(tagDirectory, path, definitions));
        } catch (IOException exception) {
            LOGGER.warn("Failed to read item tags in {}", tagDirectory, exception);
        }

        var dependencies = new HashMap<Key, Set<Key>>();
        var dependents = new HashMap<Key, Set<Key>>();
        var ready = new ArrayDeque<Key>();

        for (var required : List.of(true, false)) {
            for (var definition : definitions.entrySet()) {
                var key = definition.getKey();
                var nested = dependencies.computeIfAbsent(key, ignored -> new HashSet<>());

                for (var entry : definition.getValue()) {
                    if (entry.tag() && entry.required() == required && definitions.containsKey(entry.key())
                        && !reaches(dependencies, entry.key(), key)) {
                        nested.add(entry.key());
                        dependents.computeIfAbsent(entry.key(), ignored -> new HashSet<>()).add(key);
                    }
                }
            }
        }

        for (var key : definitions.keySet()) {
            if (dependencies.get(key).isEmpty()) {
                ready.add(key);
            }
        }

        while (!ready.isEmpty()) {
            var key = ready.removeFirst();
            this.resolve(key, definitions.get(key));

            for (var dependent : dependents.getOrDefault(key, Set.of())) {
                var remaining = dependencies.get(dependent);
                remaining.remove(key);

                if (remaining.isEmpty()) {
                    ready.add(dependent);
                }
            }
        }
    }

    private static boolean reaches(Map<Key, Set<Key>> dependencies, Key start, Key destination) {
        var pending = new ArrayDeque<Key>();
        var visited = new HashSet<Key>();
        pending.add(start);

        while (!pending.isEmpty()) {
            var current = pending.removeFirst();

            if (current.equals(destination)) {
                return true;
            }

            if (visited.add(current)) {
                pending.addAll(dependencies.getOrDefault(current, Set.of()));
            }
        }

        return false;
    }

    private static void readDefinition(Path directory, Path path, Map<Key, List<Entry>> definitions) {
        try (var reader = Files.newBufferedReader(path)) {
            var name = directory.relativize(path).toString().replace('\\', '/');
            var key = Key.key("minecraft", name.substring(0, name.length() - 5));
            var entries = new ArrayList<Entry>();

            for (var value : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("values")) {
                var object = value.isJsonObject() ? value.getAsJsonObject() : null;
                var required = object == null || CraftingManager.flag(object, "required", true);
                var id = object == null ? value.getAsString() : object.get("id").getAsString();
                var tag = id.startsWith("#");
                entries.add(new Entry(Key.key(tag ? id.substring(1) : id), tag, required));
            }

            definitions.put(key, entries);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Failed to read item tag {}", path, exception);
        }
    }

    public Set<Material> materials(Key tagKey) {
        return this.resolved.getOrDefault(tagKey, Set.of());
    }

    private void resolve(Key key, List<Entry> entries) {
        var materials = new LinkedHashSet<Material>();

        for (var entry : entries) {
            if (entry.tag()) {
                var nested = this.resolved.get(entry.key());

                if (nested != null) {
                    materials.addAll(nested);
                    continue;
                }
            } else {
                var material = Material.fromKey(entry.key());

                if (material != null) {
                    materials.add(material);
                    continue;
                }
            }

            if (entry.required()) {
                LOGGER.warn("Ignoring item tag {} with missing or cyclic reference {}", key, entry.key());
                return;
            }
        }

        this.resolved.put(key, Collections.unmodifiableSet(materials));
    }

    private record Entry(Key key, boolean tag, boolean required) {
    }
}
