package rocks.minestom.crafting;

import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import rocks.minestom.crafting.recipe.CraftingRecipeMatch;

public record PlayerCraftEvent(Player player, Key recipeId, CraftingRecipeMatch match) implements PlayerInstanceEvent {
    @Override
    public Player getPlayer() {
        return this.player;
    }
}
