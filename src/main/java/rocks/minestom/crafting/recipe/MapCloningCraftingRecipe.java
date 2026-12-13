package rocks.minestom.crafting.recipe;

import net.minestom.server.item.Material;
import net.minestom.server.item.MaterialTags;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

public final class MapCloningCraftingRecipe implements CraftingRecipe {
    private final TransmuteCraftingRecipe recipe;

    public MapCloningCraftingRecipe() {
        this.recipe = new TransmuteCraftingRecipe(Ingredient.vanillaTag(MaterialTags.CLONABLE_MAPS),
            Ingredient.ofMaterial(Material.MAP), 1, 8, true, RecipeResult.KEEP_INPUT);
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        var match = this.recipe.match(grid);
        return match == null ? null : new CraftingRecipeMatch(this, match.result(), match.usage(), grid);
    }
}
