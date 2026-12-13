package rocks.minestom.crafting.recipe;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.util.RGBLike;
import net.minestom.server.color.Color;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;
import rocks.minestom.crafting.ItemTagManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public record ArmorDyeCraftingRecipe(Ingredient target, Ingredient dye, RecipeResult result) implements CraftingRecipe {
    public ArmorDyeCraftingRecipe(ItemTagManager tags) {
        this(Ingredient.ofTag(Set.of(Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS,
                Material.LEATHER_BOOTS, Material.LEATHER_HORSE_ARMOR, Material.WOLF_ARMOR)),
            Ingredient.ofTag(tags.materials(Key.key("minecraft:dyes"))), RecipeResult.KEEP_INPUT);
    }

    private static Color mix(List<RGBLike> colors) {
        var red = 0;
        var green = 0;
        var blue = 0;
        var intensity = 0;

        for (var color : colors) {
            red += color.red();
            green += color.green();
            blue += color.blue();
            intensity += Math.max(color.red(), Math.max(color.green(), color.blue()));
        }

        red /= colors.size();
        green /= colors.size();
        blue /= colors.size();
        var average = (float) intensity / colors.size();
        var maximum = Math.max(red, Math.max(green, blue));
        return new Color((int) (red * average / maximum), (int) (green * average / maximum), (int) (blue * average / maximum));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        var source = ItemStack.AIR;
        var colors = new ArrayList<RGBLike>();

        for (var slot : grid.nonEmptySlots()) {
            var item = slot.item();

            if (this.target.matches(item)) {
                if (!source.isAir()) {
                    return null;
                }

                source = item;
            } else if (this.dye != null && this.dye.matches(item) && item.has(DataComponents.DYE)) {
                colors.add(item.get(DataComponents.DYE).color());
            } else {
                return null;
            }
        }

        if (source.isAir() || colors.isEmpty()) {
            return null;
        }

        var current = source.get(DataComponents.DYED_COLOR);

        if (current != null) {
            colors.add(current);
        }

        var output = this.result.apply(source).with(DataComponents.DYED_COLOR, mix(colors));
        return CraftingRecipeMatch.create(this, output, grid);
    }
}
