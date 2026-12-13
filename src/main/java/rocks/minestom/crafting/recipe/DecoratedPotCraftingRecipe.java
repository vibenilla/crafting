package rocks.minestom.crafting.recipe;

import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.PotDecorations;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;
import rocks.minestom.crafting.ItemTagManager;

public record DecoratedPotCraftingRecipe(Ingredient back, Ingredient left, Ingredient right, Ingredient front,
                                         RecipeResult result) implements CraftingRecipe {
    public DecoratedPotCraftingRecipe(ItemTagManager tagManager) {
        this(Ingredient.ofTag(tagManager.materials(Key.key("minecraft:decorated_pot_ingredients"))));
    }

    private DecoratedPotCraftingRecipe(Ingredient ingredient) {
        this(ingredient, ingredient, ingredient, ingredient, new RecipeResult(Material.DECORATED_POT));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid craftingGrid) {
        if (craftingGrid.width() != 3 || craftingGrid.height() != 3) {
            return null;
        }

        if (craftingGrid.nonEmptySlots().size() != 4) {
            return null;
        }

        var backShardSlot = craftingGrid.slot(1, 0);
        var leftShardSlot = craftingGrid.slot(0, 1);
        var rightShardSlot = craftingGrid.slot(2, 1);
        var frontShardSlot = craftingGrid.slot(1, 2);

        if (this.back == null || !this.back.matches(backShardSlot.item()) || !this.left.matches(leftShardSlot.item())
            || !this.right.matches(rightShardSlot.item()) || !this.front.matches(frontShardSlot.item())) {
            return null;
        }

        var decorations = new PotDecorations(
                backShardSlot.item().withAmount(1),
                leftShardSlot.item().withAmount(1),
                rightShardSlot.item().withAmount(1),
                frontShardSlot.item().withAmount(1));

        var output = ItemStack.of(this.result.material()).with(DataComponents.POT_DECORATIONS, decorations);
        return CraftingRecipeMatch.create(this, this.result.apply(output), craftingGrid);
    }
}
