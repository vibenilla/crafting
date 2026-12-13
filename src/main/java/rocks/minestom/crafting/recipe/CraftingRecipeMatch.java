package rocks.minestom.crafting.recipe;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minestom.server.item.ItemStack;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;

public record CraftingRecipeMatch(CraftingRecipe recipe, ItemStack result, Int2IntOpenHashMap usage, CraftingGrid grid) {
    public static @Nullable CraftingRecipeMatch create(CraftingRecipe recipe, ItemStack result, CraftingGrid grid) {
        if (!RecipeResult.isValid(result)) {
            return null;
        }

        var usage = new Int2IntOpenHashMap();

        for (var slot : grid.nonEmptySlots()) {
            usage.put(slot.slotIndex(), 1);
        }

        return usage.isEmpty() ? null : new CraftingRecipeMatch(recipe, result, usage, grid);
    }
}
