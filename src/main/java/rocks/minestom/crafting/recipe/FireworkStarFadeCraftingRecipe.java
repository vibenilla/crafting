package rocks.minestom.crafting.recipe;

import net.kyori.adventure.util.RGBLike;
import net.minestom.server.color.DyeColor;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.MaterialTags;
import net.minestom.server.item.component.FireworkExplosion;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

import java.util.ArrayList;
import java.util.List;

public record FireworkStarFadeCraftingRecipe(Ingredient target, Ingredient dye, RecipeResult result) implements CraftingRecipe {
    private static final FireworkExplosion DEFAULT = new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL, List.of(), List.of(), false, false);

    public FireworkStarFadeCraftingRecipe() {
        this(Ingredient.ofMaterial(Material.FIREWORK_STAR), Ingredient.vanillaTag(MaterialTags.DYES), new RecipeResult(Material.FIREWORK_STAR));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        var source = ItemStack.AIR;
        var colors = new ArrayList<RGBLike>();

        for (var slot : grid.nonEmptySlots()) {
            var item = slot.item();

            if (this.dye.matches(item) && item.has(DataComponents.DYE)) {
                colors.add(item.get(DataComponents.DYE, DyeColor.WHITE).fireworkColor());
            } else if (source.isAir() && this.target.matches(item) && !this.dye.matches(item)) {
                source = item;
            } else {
                return null;
            }
        }

        if (source.isAir() || colors.isEmpty()) {
            return null;
        }

        var output = this.result.apply(source);
        var original = output.get(DataComponents.FIREWORK_EXPLOSION, DEFAULT);
        var explosion = new FireworkExplosion(original.shape(), original.colors(), colors, original.hasTrail(), original.hasTwinkle());
        return CraftingRecipeMatch.create(this, output.with(DataComponents.FIREWORK_EXPLOSION, explosion), grid);
    }
}
