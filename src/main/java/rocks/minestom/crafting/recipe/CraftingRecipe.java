package rocks.minestom.crafting.recipe;

import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import rocks.minestom.crafting.CraftingGrid;

import java.util.ArrayList;
import java.util.List;

public interface CraftingRecipe {
    static ItemStack remainder(Material material) {
        if (material == Material.WATER_BUCKET || material == Material.LAVA_BUCKET || material == Material.MILK_BUCKET) {
            return ItemStack.of(Material.BUCKET);
        }

        if (material == Material.HONEY_BOTTLE || material == Material.DRAGON_BREATH) {
            return ItemStack.of(Material.GLASS_BOTTLE);
        }

        return ItemStack.AIR;
    }

    CraftingRecipeMatch match(CraftingGrid craftingGrid);

    default List<ItemStack> getRemainingItems(CraftingGrid craftingGrid) {
        var remainders = new ArrayList<ItemStack>(craftingGrid.size());

        for (var gridSlot : craftingGrid.slots()) {
            remainders.add(remainder(gridSlot.item().material()));
        }

        return remainders;
    }
}
