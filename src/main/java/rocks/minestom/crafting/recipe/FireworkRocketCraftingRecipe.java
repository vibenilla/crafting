package rocks.minestom.crafting.recipe;

import net.minestom.server.component.DataComponentMap;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.FireworkExplosion;
import net.minestom.server.item.component.FireworkList;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

import java.util.ArrayList;

public record FireworkRocketCraftingRecipe(Ingredient shell, Ingredient fuel, Ingredient star, RecipeResult result) implements CraftingRecipe {
    public FireworkRocketCraftingRecipe() {
        this(Ingredient.ofMaterial(Material.PAPER), Ingredient.ofMaterial(Material.GUNPOWDER), Ingredient.ofMaterial(Material.FIREWORK_STAR),
            new RecipeResult(Material.FIREWORK_ROCKET, 3, DataComponentMap.EMPTY));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        var shells = 0;
        var fuels = 0;

        for (var slot : grid.nonEmptySlots()) {
            if (this.shell.matches(slot.item())) {
                shells++;
            } else if (this.fuel.matches(slot.item())) {
                fuels++;
            } else if (!this.star.matches(slot.item())) {
                return null;
            }
        }

        if (shells != 1 || fuels < 1 || fuels > 3) {
            return null;
        }

        var explosions = new ArrayList<FireworkExplosion>();
        var duration = 0;

        for (var slot : grid.nonEmptySlots()) {
            var item = slot.item();

            if (this.fuel.matches(item)) {
                duration++;
            } else if (this.star.matches(item) && item.has(DataComponents.FIREWORK_EXPLOSION)) {
                explosions.add(item.get(DataComponents.FIREWORK_EXPLOSION));
            }
        }

        var output = ItemStack.of(this.result.material()).with(DataComponents.FIREWORKS, new FireworkList(duration, explosions));
        return CraftingRecipeMatch.create(this, this.result.apply(output), grid);
    }
}
