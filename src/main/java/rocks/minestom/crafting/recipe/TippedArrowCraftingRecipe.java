package rocks.minestom.crafting.recipe;

import net.minestom.server.component.DataComponentMap;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.Material;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

public record TippedArrowCraftingRecipe(Ingredient source, Ingredient material, RecipeResult result) implements CraftingRecipe {
    public TippedArrowCraftingRecipe() {
        this(Ingredient.ofMaterial(Material.LINGERING_POTION), Ingredient.ofMaterial(Material.ARROW),
            new RecipeResult(Material.TIPPED_ARROW, 8, DataComponentMap.EMPTY));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        if (grid.width() != 3 || grid.height() != 3) {
            return null;
        }

        for (var index = 0; index < grid.size(); index++) {
            var ingredient = index == 4 ? this.source : this.material;

            if (!ingredient.matches(grid.slot(index % 3, index / 3).item())) {
                return null;
            }
        }

        var contents = grid.slot(1, 1).item().get(DataComponents.POTION_CONTENTS);
        var output = this.result.create();
        output = contents == null ? output.without(DataComponents.POTION_CONTENTS) : output.with(DataComponents.POTION_CONTENTS, contents);
        return CraftingRecipeMatch.create(this, output, grid);
    }
}
