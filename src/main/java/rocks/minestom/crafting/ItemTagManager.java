package rocks.minestom.crafting;

import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.minestom.server.item.Material;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

        var visited = new HashSet<Key>();

        for (var key : definitions.keySet()) {
            this.resolve(key, definitions, visited);
        }
    }

    private static void readDefinition(Path directory, Path path, Map<Key, List<Entry>> definitions) {
        try (var reader = Files.newBufferedReader(path)) {
            var name = directory.relativize(path).toString().replace('\\', '/');
            var key = Key.key("minecraft", name.substring(0, name.length() - 5));
            var entries = new ArrayList<Entry>();

            for (var value : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("values")) {
                var object = value.isJsonObject() ? value.getAsJsonObject() : null;
                var required = object == null || !object.has("required") || object.get("required").getAsBoolean();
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

    private void resolve(Key key, Map<Key, List<Entry>> definitions, Set<Key> visited) {
        if (!visited.add(key) || !definitions.containsKey(key)) {
            return;
        }

        var materials = new LinkedHashSet<Material>();

        for (var entry : definitions.get(key)) {
            if (entry.tag()) {
                this.resolve(entry.key(), definitions, visited);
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
