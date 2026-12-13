package rocks.minestom.crafting.recipe;

import net.minestom.server.component.DataComponentMap;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

public record TransmuteCraftingRecipe(Ingredient input, Ingredient material, int minimum, int maximum,
                                      boolean addMaterialCount, RecipeResult result) implements CraftingRecipe {
    public TransmuteCraftingRecipe(Ingredient input, Ingredient material, Material output, int count, DataComponentMap patch) {
        this(input, material, 1, 1, false, new RecipeResult(output, count, patch));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        var slots = grid.nonEmptySlots();

        if (slots.size() < this.minimum + 1 || slots.size() > this.maximum + 1) {
            return null;
        }

        var source = ItemStack.AIR;

        for (var slot : slots) {
            if (this.input.matches(slot.item())) {
                if (!source.isAir()) {
                    return null;
                }

                source = slot.item();
            } else if (!this.material.matches(slot.item())) {
                return null;
            }
        }

        if (source.isAir()) {
            return null;
        }

        var output = this.result.apply(source, this.addMaterialCount ? slots.size() - 1 : 0);

        if (output.amount() == 1 && output.isSimilar(source)) {
            return null;
        }

        return CraftingRecipeMatch.create(this, output, grid);
    }
}
