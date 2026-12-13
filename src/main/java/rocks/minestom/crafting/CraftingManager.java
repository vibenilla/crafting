package rocks.minestom.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerDeathEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.FireworkExplosion.Shape;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import rocks.minestom.crafting.recipe.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;

public final class CraftingManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(CraftingManager.class);

    private final ItemTagManager tagManager;
    private final CraftingMaps maps;
    private final CraftingBook book = new CraftingBook(this);
    private final RecipeDiscovery discovery;
    private final List<CraftingRecipe> recipes = new ArrayList<>();
    private final Map<AbstractInventory, CraftingWorkspace> workspaces = Collections.synchronizedMap(new IdentityHashMap<>());
    private final Map<UUID, List<ItemStack>> pendingReturns = new ConcurrentHashMap<>();
    private volatile BiPredicate<Player, ItemStack> dropHandler = CraftingTransfer::spawn;
    private final EventListener<PlayerTickEvent> tickListener = EventListener.of(PlayerTickEvent.class, event -> this.tick(event.getPlayer()));
    private final EventListener<PlayerDeathEvent> deathListener = EventListener.of(PlayerDeathEvent.class, event -> this.reset(event.getPlayer(), true));

    public CraftingManager(Path dataDirectory) {
        this(dataDirectory, new CraftingMaps.Memory());
    }

    public CraftingManager(Path dataDirectory, CraftingMaps maps) {
        this.maps = maps;
        var tagDirectory = dataDirectory.resolve("tags").resolve("item");
        this.tagManager = new ItemTagManager(tagDirectory);
        this.loadRecipes(dataDirectory.resolve("recipe"));
        this.discovery = new RecipeDiscovery(this, dataDirectory.resolve("advancement").resolve("recipes"));
        LOGGER.info("Registered {} crafting recipes.", this.recipes.size());
    }

    public CraftingMaps getMaps() {
        return this.maps;
    }

    public CraftingBook getBook() {
        return this.book;
    }

    public void setDropHandler(BiPredicate<Player, ItemStack> dropHandler) {
        this.dropHandler = Objects.requireNonNull(dropHandler);
    }

    boolean drop(Player player, ItemStack item) {
        return this.dropHandler.test(player, item);
    }

    void returnItem(Player player, ItemStack item, boolean dropOnly) {
        var remaining = dropOnly ? item : CraftingTransfer.store(player, item);

        if (!remaining.isAir() && !this.drop(player, remaining)) {
            this.defer(player, remaining);
        }
    }

    private void defer(Player player, ItemStack item) {
        this.pendingReturns.compute(player.getUuid(), (ignored, pending) -> {
            var items = pending == null ? new ArrayList<ItemStack>() : pending;
            items.add(item);
            return items;
        });
    }

    void restorePending(Player player) {
        var items = this.pendingReturns.remove(player.getUuid());

        if (items != null) {
            for (var item : items) {
                var remaining = CraftingTransfer.store(player, item);

                if (!remaining.isAir()) {
                    this.defer(player, remaining);
                }
            }
        }
    }

    private void loadRecipes(Path recipeDirectory) {
        if (!Files.exists(recipeDirectory)) {
            LOGGER.warn("Recipe directory {} is missing.", recipeDirectory);
            return;
        }

        try (var files = Files.walk(recipeDirectory)) {
            files
                    .filter(Files::isRegularFile)
                    .filter(filePath -> filePath.toString().endsWith(".json"))
                    .sorted()
                    .forEach(path -> this.readRecipe(recipeDirectory, path));
        } catch (IOException exception) {
            LOGGER.error("Failed to enumerate recipes in {}", recipeDirectory, exception);
        }
    }

    private void readRecipe(Path directory, Path recipePath) {
        var previousSize = this.recipes.size();

        try (var reader = Files.newBufferedReader(recipePath)) {
            var recipeObject = JsonParser.parseReader(reader).getAsJsonObject();
            var recipeType = Key.key(recipeObject.get("type").getAsString()).asString();

            switch (recipeType) {
                case "minecraft:crafting_shaped" -> this.loadShaped(recipeObject);
                case "minecraft:crafting_shapeless" -> this.loadShapeless(recipeObject);
                case "minecraft:crafting_transmute" -> this.loadTransmute(recipeObject);
                case "minecraft:crafting_special_mapextending" -> this.recipes.add(new MapExtendingCraftingRecipe(
                    this.ingredient(recipeObject, "map"), this.ingredient(recipeObject, "material"), RecipeResult.read(recipeObject.get("result"), true), this.maps));
                case "minecraft:crafting_special_repairitem" -> this.recipes.add(new RepairItemCraftingRecipe());
                case "minecraft:crafting_decorated_pot" -> this.recipes.add(new DecoratedPotCraftingRecipe(
                    this.ingredient(recipeObject, "back"), this.ingredient(recipeObject, "left"), this.ingredient(recipeObject, "right"),
                    this.ingredient(recipeObject, "front"), RecipeResult.read(recipeObject.get("result"), false)));
                case "minecraft:crafting_special_bannerduplicate" -> this.recipes.add(new BannerDuplicateCraftingRecipe(
                    this.ingredient(recipeObject, "banner"), RecipeResult.read(recipeObject.get("result"), false)));
                case "minecraft:crafting_special_shielddecoration" -> this.recipes.add(new ShieldDecorationCraftingRecipe(
                    this.ingredient(recipeObject, "target"), this.ingredient(recipeObject, "banner"), RecipeResult.read(recipeObject.get("result"), false)));
                case "minecraft:crafting_special_firework_rocket" -> this.recipes.add(new FireworkRocketCraftingRecipe(
                    this.ingredient(recipeObject, "shell"), this.ingredient(recipeObject, "fuel"), this.ingredient(recipeObject, "star"),
                    RecipeResult.read(recipeObject.get("result"), false)));
                case "minecraft:crafting_special_firework_star_fade" -> this.recipes.add(new FireworkStarFadeCraftingRecipe(
                    this.ingredient(recipeObject, "target"), this.ingredient(recipeObject, "dye"), RecipeResult.read(recipeObject.get("result"), false)));
                case "minecraft:crafting_special_firework_star" -> {
                    var shapes = new LinkedHashMap<Shape, Ingredient>();
                    var definitions = recipeObject.getAsJsonObject("shapes");

                    for (var name : definitions.keySet()) {
                        shapes.put(Shape.valueOf(name.toUpperCase(Locale.ROOT)), this.ingredient(definitions, name));
                    }

                    this.recipes.add(new FireworkStarCraftingRecipe(this.ingredient(recipeObject, "fuel"), this.ingredient(recipeObject, "dye"),
                        this.ingredient(recipeObject, "trail"), this.ingredient(recipeObject, "twinkle"), shapes, RecipeResult.read(recipeObject.get("result"), false)));
                }
                case "minecraft:crafting_special_bookcloning" -> {
                    var generations = bounds(recipeObject.get("allowed_generations"), 0, 1, 2);
                    this.recipes.add(new BookCloningCraftingRecipe(this.ingredient(recipeObject, "source"), this.ingredient(recipeObject, "material"),
                        generations.minimum(), generations.maximum(), RecipeResult.read(recipeObject.get("result"), false)));
                }
                case "minecraft:crafting_dye" -> this.recipes.add(new ArmorDyeCraftingRecipe(
                    this.ingredient(recipeObject, "target"), this.ingredient(recipeObject, "dye"), RecipeResult.read(recipeObject.get("result"), false)));
                case "minecraft:crafting_imbue" -> this.recipes.add(new TippedArrowCraftingRecipe(
                    this.ingredient(recipeObject, "source"), this.ingredient(recipeObject, "material"), RecipeResult.read(recipeObject.get("result"), false)));
            }

            if (this.recipes.size() > previousSize) {
                var name = directory.relativize(recipePath).toString().replace('\\', '/');
                this.book.add(Key.key("minecraft", name.substring(0, name.length() - 5)), this.recipes.getLast(), recipeObject);
            }
        } catch (Exception exception) {
            if (this.recipes.size() > previousSize) {
                this.recipes.removeLast();
            }

            LOGGER.error("Failed to parse recipe {}", recipePath, exception);
        }
    }

    private void loadShaped(JsonObject recipeObject) {
        var keyObject = recipeObject.getAsJsonObject("key");
        var patternArray = recipeObject.getAsJsonArray("pattern");
        var resultElement = recipeObject.get("result");

        if (keyObject == null || patternArray == null || resultElement == null) {
            return;
        }

        var symbolIngredients = new LinkedHashMap<Character, Ingredient>();

        for (var entry : keyObject.entrySet()) {
            if (entry.getKey().length() != 1 || entry.getKey().equals(" ")) {
                return;
            }

            var ingredient = this.parseIngredient(entry.getValue());

            if (ingredient == null) {
                return;
            }

            symbolIngredients.put(entry.getKey().charAt(0), ingredient);
        }

        if (patternArray.isEmpty() || patternArray.size() > 3) {
            return;
        }

        var rawWidth = patternArray.get(0).getAsString().length();
        var left = rawWidth;
        var right = -1;
        var top = patternArray.size();
        var bottom = -1;

        for (var row = 0; row < patternArray.size(); row++) {
            if (!patternArray.get(row).isJsonPrimitive() || !patternArray.get(row).getAsJsonPrimitive().isString()) {
                return;
            }

            var patternRow = patternArray.get(row).getAsString();

            if (rawWidth > 3 || patternRow.length() != rawWidth) {
                return;
            }

            for (var column = 0; column < rawWidth; column++) {
                if (patternRow.charAt(column) != ' ') {
                    left = Math.min(left, column);
                    right = Math.max(right, column);
                    top = Math.min(top, row);
                    bottom = row;
                }
            }
        }

        if (right < left) {
            return;
        }

        var patternWidth = right - left + 1;
        var patternHeight = bottom - top + 1;
        var patternIngredients = new Ingredient[patternWidth * patternHeight];
        var unusedSymbols = new HashSet<>(symbolIngredients.keySet());

        for (var rowIndex = 0; rowIndex < patternHeight; rowIndex++) {
            var patternRow = patternArray.get(top + rowIndex).getAsString().substring(left, right + 1);

            for (var columnIndex = 0; columnIndex < patternRow.length(); columnIndex++) {
                var patternSymbol = patternRow.charAt(columnIndex);
                var ingredient = symbolIngredients.get(patternSymbol);

                if (patternSymbol != ' ' && ingredient == null) {
                    return;
                }

                unusedSymbols.remove(patternSymbol);
                patternIngredients[columnIndex + rowIndex * patternWidth] = ingredient;
            }
        }

        var resultStack = RecipeResult.read(resultElement, false).create();

        if (!unusedSymbols.isEmpty() || resultStack.isAir()) {
            return;
        }

        this.recipes.add(new ShapedCraftingRecipe(patternWidth, patternHeight, patternIngredients, resultStack));
    }

    private void loadShapeless(JsonObject recipeObject) {
        var ingredientArray = recipeObject.getAsJsonArray("ingredients");
        var resultElement = recipeObject.get("result");

        if (ingredientArray == null || ingredientArray.isEmpty() || ingredientArray.size() > 9 || resultElement == null) {
            return;
        }

        var ingredients = new ArrayList<Ingredient>();

        for (var element : ingredientArray) {
            var ingredient = this.parseIngredient(element);

            if (ingredient != null) {
                ingredients.add(ingredient);
            }
        }

        if (ingredients.size() != ingredientArray.size()) {
            return;
        }

        var resultStack = RecipeResult.read(resultElement, false).create();

        if (resultStack.isAir()) {
            return;
        }

        this.recipes.add(new ShapelessCraftingRecipe(ingredients, resultStack));
    }

    private void loadTransmute(JsonObject recipeObject) {
        var inputElement = recipeObject.get("input");
        var materialElement = recipeObject.get("material");
        var resultElement = recipeObject.get("result");

        if (inputElement == null || materialElement == null || resultElement == null) {
            return;
        }

        var baseIngredient = this.parseIngredient(inputElement);
        var catalystIngredient = this.parseIngredient(materialElement);

        if (baseIngredient == null || catalystIngredient == null) {
            return;
        }

        var bounds = bounds(recipeObject.get("material_count"), 1, 1, 8);
        var addCount = flag(recipeObject, "add_material_count_to_result", false);
        this.recipes.add(new TransmuteCraftingRecipe(baseIngredient, catalystIngredient, bounds.minimum(), bounds.maximum(),
            addCount, RecipeResult.read(resultElement, true)));
    }

    static boolean flag(JsonObject object, String name, boolean fallback) {
        if (!object.has(name)) {
            return fallback;
        }

        var value = object.getAsJsonPrimitive(name);

        if (!value.isBoolean()) {
            throw new IllegalArgumentException("Invalid flag: " + name);
        }

        return value.getAsBoolean();
    }

    private static int bound(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected numeric recipe bound");
        }

        return value.getAsBigDecimal().intValueExact();
    }

    private static Bounds bounds(@Nullable JsonElement value, int lower, int defaultMaximum, int upper) {
        var minimum = lower;
        var maximum = defaultMaximum;

        if (value != null && value.isJsonObject()) {
            var object = value.getAsJsonObject();
            minimum = bound(Objects.requireNonNull(object.get("min")));
            maximum = bound(Objects.requireNonNull(object.get("max")));
        } else if (value != null) {
            minimum = bound(value);
            maximum = minimum;
        }

        if (minimum < lower || maximum > upper || maximum < minimum) {
            throw new IllegalArgumentException("Invalid recipe bounds");
        }

        return new Bounds(minimum, maximum);
    }

    private Ingredient ingredient(JsonObject object, String name) {
        return Objects.requireNonNull(this.parseIngredient(object.get(name)), "Missing or invalid ingredient: " + name);
    }

    @Nullable Ingredient parseIngredient(@Nullable JsonElement ingredientElement) {
        if (ingredientElement == null) {
            return null;
        }

        if (ingredientElement.isJsonPrimitive() && ingredientElement.getAsJsonPrimitive().isString()) {
            return this.parseIngredientString(ingredientElement.getAsString());
        } else if (ingredientElement.isJsonArray()) {
            var combinedMaterials = new LinkedHashSet<Material>();

            for (var child : ingredientElement.getAsJsonArray()) {
                if (!child.isJsonPrimitive() || !child.getAsJsonPrimitive().isString() || child.getAsString().startsWith("#")) {
                    return null;
                }

                var material = Material.fromKey(Key.key(child.getAsString()));

                if (material == null || material == Material.AIR || !combinedMaterials.add(material)) {
                    return null;
                }
            }

            if (!combinedMaterials.isEmpty()) {
                return Ingredient.ofTag(combinedMaterials);
            }
        }

        return null;
    }

    private @Nullable Ingredient parseIngredientString(String ingredientValue) {
        if (ingredientValue == null || ingredientValue.isEmpty()) {
            return null;
        }

        if (ingredientValue.charAt(0) == '#') {
            var tagKey = Key.key(ingredientValue.substring(1));
            return Ingredient.ofTag(this.tagManager.materials(tagKey));
        }

        var material = Material.fromKey(Key.key(ingredientValue));

        if (material == null) {
            LOGGER.warn("Unknown ingredient {}, skipping recipe entry.", ingredientValue);
            return null;
        }

        return Ingredient.ofMaterial(material);
    }

    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        return this.match(grid, null);
    }

    public @Nullable CraftingRecipeMatch match(CraftingGrid grid, @Nullable CraftingRecipe hint) {
        if (grid.nonEmptySlots().isEmpty()) {
            return null;
        }

        if (hint != null && this.book.id(hint) != null) {
            var match = hint.match(grid);

            if (match != null) {
                return match;
            }
        }

        for (var recipe : this.recipes) {
            var match = recipe.match(grid);

            if (match != null) {
                return match;
            }
        }

        return null;
    }

    public void registerPlayer(Player player) {
        var playerInventory = player.getInventory();
        var workspace = new CraftingWorkspace(this, player, playerInventory, 36, new int[] { 37, 38, 39, 40 }, 2, 2);

        if (this.workspaces.putIfAbsent(playerInventory, workspace) != null) {
            return;
        }

        player.eventNode().addListener(this.tickListener).addListener(this.deathListener);
        this.book.register(player);
        this.restorePending(player);
        this.discovery.inventory(player, Material.AIR, true);
        workspace.refresh();
    }

    public void inventoryChanged(Player player, Material changed) {
        this.discovery.inventory(player, changed, false);
    }

    public void unregisterPlayer(Player player) {
        player.eventNode().removeListener(this.tickListener).removeListener(this.deathListener);
        this.reset(player, true);

        if (this.workspaces.remove(player.getInventory()) != null) {
            this.book.unregister(player);
        }
    }

    void refreshWorkspaces() {
        var players = new ArrayList<Player>();

        synchronized (this.workspaces) {
            this.workspaces.values().forEach(workspace -> players.add(workspace.owner()));
        }

        players.forEach(player -> player.scheduleNextTick(ignored -> this.refresh(player)));
    }

    public void refresh(Player player) {
        var personal = this.workspace(player.getInventory());
        var table = this.workspace(player.getOpenInventory());

        if (personal != null) {
            personal.refresh();
        }

        if (table != null) {
            table.refresh();
        }
    }

    public void reset(Player player, boolean dropOnly) {
        var table = this.workspace(player.getOpenInventory());

        if (table != null) {
            table.clear(player, true, dropOnly);
            player.closeInventory();
        }

        var personal = this.workspace(player.getInventory());

        if (personal != null) {
            personal.clear(player, player.getOpenInventory() == null, dropOnly);
        }
    }

    private void tick(Player player) {
        this.discovery.tick(player);

        if (player.getOpenInventory() instanceof CraftingTableInventory table && table.getWorkspace(this) != null && !table.isValid(player)) {
            player.closeInventory();
        }

        this.restorePending(player);
    }

    public Inventory openCraftingTable(Player player) {
        return new CraftingTableInventory(this, player, null);
    }

    public boolean openCraftingTable(Player player, Point position) {
        if (!CraftingTableInventory.inRange(player, position, 1.0)) {
            return false;
        }

        var table = new CraftingTableInventory(this, player, position);
        return player.openInventory(table) && player.getOpenInventory() == table;
    }

    public void unregisterInventory(AbstractInventory inventory) {
        var workspace = this.workspace(inventory);

        if (workspace != null) {
            workspace.clear(workspace.owner(), true, false);
        }
    }

    public @Nullable CraftingWorkspace workspace(@Nullable AbstractInventory inventory) {
        if (inventory instanceof CraftingTableInventory table) {
            return table.getWorkspace(this);
        }

        return this.workspaces.get(inventory);
    }

    private record Bounds(int minimum, int maximum) {
    }
}
