package rocks.minestom.crafting;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.utils.inventory.PlayerInventoryUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class RecipeDiscovery {
    private static final Logger LOGGER = LoggerFactory.getLogger(RecipeDiscovery.class);

    private final CraftingManager manager;
    private final Map<Material, Set<Key>> items = new HashMap<>();
    private final Map<Integer, Set<Key>> occupied = new HashMap<>();
    private final Map<Integer, Set<Key>> blocks = new HashMap<>();
    private final Set<Key> initial = new HashSet<>();

    RecipeDiscovery(CraftingManager manager, Path directory) {
        this.manager = manager;

        if (!Files.isDirectory(directory)) {
            return;
        }

        try (var paths = Files.walk(directory)) {
            paths.filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".json")).forEach(this::read);
        } catch (IOException exception) {
            LOGGER.warn("Failed to read recipe advancements in {}", directory, exception);
        }
    }

    private void read(Path path) {
        try (var reader = Files.newBufferedReader(path)) {
            var definition = JsonParser.parseReader(reader).getAsJsonObject();
            var rewards = definition.getAsJsonObject("rewards");
            var requirements = definition.getAsJsonArray("requirements");

            if (rewards == null || !rewards.has("recipes") || requirements == null || requirements.size() != 1) {
                return;
            }

            var recipes = new HashSet<Key>();

            for (var reward : rewards.getAsJsonArray("recipes")) {
                var id = Key.key(reward.getAsString());

                if (this.manager.getBook().recipes().contains(id)) {
                    recipes.add(id);
                }
            }

            if (recipes.isEmpty()) {
                return;
            }

            for (var name : requirements.get(0).getAsJsonArray()) {
                var criterion = definition.getAsJsonObject("criteria").getAsJsonObject(name.getAsString());
                var conditions = criterion.getAsJsonObject("conditions");

                switch (Key.key(criterion.get("trigger").getAsString()).asString()) {
                    case "minecraft:tick" -> {
                        if (conditions == null || conditions.isEmpty()) {
                            this.initial.addAll(recipes);
                        }
                    }
                    case "minecraft:inventory_changed" -> this.inventoryCriterion(conditions, recipes);
                    case "minecraft:enter_block" -> {
                        if (conditions.size() == 1 && conditions.has("blocks")) {
                            var block = Block.fromKey(Key.key(conditions.get("blocks").getAsString()));

                            if (block != null) {
                                this.blocks.computeIfAbsent(block.id(), ignored -> new HashSet<>()).addAll(recipes);
                            }
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Failed to read recipe advancement {}", path, exception);
        }
    }

    private void inventoryCriterion(JsonObject conditions, Set<Key> recipes) {
        if (conditions.size() != 1) {
            return;
        }

        if (conditions.has("items") && conditions.getAsJsonArray("items").size() == 1) {
            var predicate = conditions.getAsJsonArray("items").get(0).getAsJsonObject();
            var ingredient = this.manager.parseIngredient(predicate.get("items"));

            if (predicate.size() == 1 && ingredient != null) {
                for (var item : ingredient.getMaterials()) {
                    this.items.computeIfAbsent(item, ignored -> new HashSet<>()).addAll(recipes);
                }
            }
        } else if (conditions.has("slots")) {
            var slots = conditions.getAsJsonObject("slots");
            var range = slots.getAsJsonObject("occupied");

            if (slots.size() == 1 && range != null && range.size() == 1 && range.has("min")) {
                this.occupied.computeIfAbsent(range.get("min").getAsInt(), ignored -> new HashSet<>()).addAll(recipes);
            }
        }
    }

    void inventory(Player player, Material changed, boolean initialScan) {
        var recipes = new HashSet<>(this.items.getOrDefault(changed, Set.of()));

        if (initialScan || !this.occupied.isEmpty()) {
            var count = 0;

            for (var slot = 0; slot < player.getInventory().getSize(); slot++) {
                var item = player.getInventory().getItemStack(slot);

                if (PlayerInventoryUtils.isPlayerInventorySlot(slot) && !item.isAir()) {
                    count++;

                    if (initialScan) {
                        recipes.addAll(this.items.getOrDefault(item.material(), Set.of()));
                    }
                }
            }

            for (var entry : this.occupied.entrySet()) {
                if (count >= entry.getKey()) {
                    recipes.addAll(entry.getValue());
                }
            }
        }

        this.manager.getBook().discover(player, recipes);
    }

    void tick(Player player) {
        var book = this.manager.getBook();
        book.discover(player, this.initial);

        if (this.blocks.isEmpty() || this.blocks.values().stream().allMatch(keys -> book.discovered(player).containsAll(keys))) {
            return;
        }

        var instance = player.getInstance();
        var iterator = player.getBoundingBox().getBlocks(player.getPosition());

        while (iterator.hasNext()) {
            var point = iterator.next();
            var position = new BlockVec(point.blockX(), point.blockY(), point.blockZ());

            if (instance.isChunkLoaded(position)) {
                var recipes = this.blocks.get(instance.getBlock(position).id());

                if (recipes != null) {
                    book.discover(player, recipes);
                }
            }
        }
    }
}
