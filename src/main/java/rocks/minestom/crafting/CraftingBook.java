package rocks.minestom.crafting;

import com.google.gson.JsonObject;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.network.packet.client.play.ClientPlaceRecipePacket;
import net.minestom.server.network.packet.server.play.PlaceGhostRecipePacket;
import net.minestom.server.network.packet.server.play.RecipeBookAddPacket;
import net.minestom.server.network.packet.server.play.RecipeBookRemovePacket;
import net.minestom.server.recipe.RecipeBookCategory;
import net.minestom.server.recipe.display.RecipeDisplay;
import net.minestom.server.tag.Tag;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.recipe.BookRecipe;
import rocks.minestom.crafting.recipe.CraftingRecipe;
import rocks.minestom.crafting.recipe.CraftingRecipeMatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public final class CraftingBook {
    private static final Tag<Set<Key>> KNOWN = keys("vibenilla:crafting_recipes");
    private static final Tag<Set<Key>> DISCOVERED = keys("vibenilla:crafting_advancements");

    private final CraftingManager manager;
    private final Map<CraftingRecipe, Key> ids = new IdentityHashMap<>();
    private final Map<Key, BookRecipe> entries = new LinkedHashMap<>();
    private final Map<RecipeDisplay, BookRecipe> displays = new IdentityHashMap<>();
    private final Map<String, Integer> groups = new HashMap<>();
    private final EventListener<PlayerPacketEvent> placement = EventListener.of(PlayerPacketEvent.class, this::place);
    private volatile Predicate<Player> limited = player -> false;
    private int users;

    CraftingBook(CraftingManager manager) {
        this.manager = manager;
    }

    private static Tag<Set<Key>> keys(String name) {
        return Tag.String(name).list().<Set<Key>>map(names -> names.stream().map(Key::key).collect(Collectors.toUnmodifiableSet()),
            keys -> keys.stream().map(Key::asString).toList()).defaultValue(Set.of());
    }

    void add(Key id, CraftingRecipe recipe, JsonObject definition) {
        var category = switch (definition.has("category") ? definition.get("category").getAsString() : "misc") {
            case "building" -> RecipeBookCategory.CRAFTING_BUILDING_BLOCKS;
            case "equipment" -> RecipeBookCategory.CRAFTING_EQUIPMENT;
            case "redstone" -> RecipeBookCategory.CRAFTING_REDSTONE;
            case "misc" -> RecipeBookCategory.CRAFTING_MISC;
            default -> throw new IllegalArgumentException("Invalid recipe category");
        };
        var group = definition.has("group") ? definition.get("group").getAsString() : "";
        var notify = !definition.has("show_notification") || definition.get("show_notification").getAsBoolean();
        var entry = BookRecipe.create(id, recipe, category, group.isEmpty() ? null : group, notify);
        this.ids.put(recipe, id);

        if (entry != null) {
            this.entries.put(id, entry);
            entry.displays().forEach(display -> this.displays.put(display, entry));

            if (!group.isEmpty()) {
                this.groups.computeIfAbsent(group, ignored -> this.groups.size());
            }
        }
    }

    synchronized void register(Player player) {
        if (this.users++ == 0) {
            var recipes = MinecraftServer.getRecipeManager();

            for (var entry : this.entries.values()) {
                recipes.addRecipe(entry, viewer -> this.manager.workspace(viewer.getInventory()) != null && this.known(viewer).contains(entry.id()));
            }
        }

        player.eventNode().addListener(this.placement);
        this.send(player, this.known(player), false);
    }

    synchronized void unregister(Player player) {
        player.eventNode().removeListener(this.placement);

        if (--this.users == 0) {
            this.entries.values().forEach(MinecraftServer.getRecipeManager()::removeRecipe);
        }
    }

    private void place(PlayerPacketEvent event) {
        if (event.isCancelled() || !(event.getPacket() instanceof ClientPlaceRecipePacket packet)) {
            return;
        }

        var player = event.getPlayer();
        var display = MinecraftServer.getRecipeManager().getRecipeDisplay(packet.recipeDisplayId(), player);
        var entry = this.displays.get(display);

        if (entry == null) {
            return;
        }

        event.setCancelled(true);
        var open = player.getOpenInventory();
        var inventory = open == null ? player.getInventory() : open;
        var workspace = this.manager.workspace(inventory);

        if (workspace == null || inventory.getWindowId() != packet.windowId() || !workspace.canInteract(player)) {
            return;
        }

        if (workspace.place(entry, packet.makeAll())) {
            player.sendPacket(new PlaceGhostRecipePacket(packet.windowId(), display));
        }
    }

    public Set<Key> recipes() {
        return Collections.unmodifiableSet(this.entries.keySet());
    }

    public @Nullable Key id(CraftingRecipe recipe) {
        return this.ids.get(recipe);
    }

    public Set<Key> known(Player player) {
        return player.getTag(KNOWN);
    }

    Set<Key> discovered(Player player) {
        return player.getTag(DISCOVERED);
    }

    void discover(Player player, Set<Key> recipes) {
        if (!recipes.isEmpty() && !this.discovered(player).containsAll(recipes)) {
            var newRecipes = new HashSet<>(recipes);
            newRecipes.removeAll(this.discovered(player));
            this.unlock(player, newRecipes);
        }
    }

    public void setLimitedCrafting(Predicate<Player> limited) {
        this.limited = limited;
        this.manager.refreshWorkspaces();
    }

    public void unlock(Player player, Set<Key> recipes) {
        var known = new HashSet<>(this.known(player));
        var added = new HashSet<>(recipes);
        added.retainAll(this.entries.keySet());
        added.removeAll(known);

        if (added.isEmpty()) {
            return;
        }

        known.addAll(added);
        var discoveries = new HashSet<>(this.discovered(player));
        discoveries.addAll(added);
        player.setTag(DISCOVERED, Set.copyOf(discoveries));
        player.setTag(KNOWN, Set.copyOf(known));
        this.send(player, added, true);
        this.manager.refresh(player);
    }

    public void revoke(Player player, Set<Key> recipes) {
        var known = new HashSet<>(this.known(player));

        if (!known.removeAll(recipes)) {
            return;
        }

        var removed = new ArrayList<Integer>();

        for (var entry : MinecraftServer.getRecipeManager().createRecipeBookResetPacket(player).entries()) {
            var recipe = this.displays.get(entry.display());

            if (recipe != null && recipes.contains(recipe.id())) {
                removed.add(entry.displayId());
            }
        }

        player.setTag(KNOWN, Set.copyOf(known));
        player.sendPacket(new RecipeBookRemovePacket(removed));
        this.manager.refresh(player);
    }

    private void send(Player player, Set<Key> recipes, boolean highlight) {
        if (recipes.isEmpty()) {
            return;
        }

        var added = new ArrayList<RecipeBookAddPacket.Entry>();

        for (var entry : MinecraftServer.getRecipeManager().createRecipeBookResetPacket(player).entries()) {
            var recipe = this.displays.get(entry.display());

            if (recipe != null && recipes.contains(recipe.id())) {
                added.add(new RecipeBookAddPacket.Entry(entry.displayId(), entry.display(), this.groups.get(recipe.recipeBookGroup()),
                    entry.category(), entry.craftingRequirements(), highlight && recipe.notifyPlayer(), highlight));
            }
        }

        if (!added.isEmpty()) {
            player.sendPacket(new RecipeBookAddPacket(added, false));
        }
    }

    boolean allowed(Player player, CraftingRecipe recipe) {
        var id = this.ids.get(recipe);
        return !this.entries.containsKey(id) || !this.limited.test(player) || this.known(player).contains(id);
    }

    void crafted(Player player, CraftingRecipeMatch match) {
        var id = this.ids.get(match.recipe());
        EventDispatcher.call(new PlayerCraftEvent(player, id, match));

        if (this.entries.containsKey(id) && !this.known(player).contains(id)) {
            this.unlock(player, Set.of(id));
        }
    }
}
