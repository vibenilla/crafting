package rocks.minestom.crafting.recipe;

import net.kyori.adventure.util.RGBLike;
import net.minestom.server.color.DyeColor;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.MaterialTags;
import net.minestom.server.item.component.FireworkExplosion;
import net.minestom.server.item.component.FireworkExplosion.Shape;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record FireworkStarCraftingRecipe(Ingredient fuel, Ingredient dye, Ingredient trail, Ingredient twinkle,
                                        Map<Shape, Ingredient> shapes, RecipeResult result) implements CraftingRecipe {
    public FireworkStarCraftingRecipe {
        shapes = Collections.unmodifiableMap(new LinkedHashMap<>(shapes));
    }

    public FireworkStarCraftingRecipe() {
        this(Ingredient.ofMaterial(Material.GUNPOWDER), Ingredient.vanillaTag(MaterialTags.DYES),
            Ingredient.ofMaterial(Material.DIAMOND), Ingredient.ofMaterial(Material.GLOWSTONE_DUST),
            Map.of(Shape.LARGE_BALL, Ingredient.ofMaterial(Material.FIRE_CHARGE), Shape.BURST, Ingredient.ofMaterial(Material.FEATHER),
                Shape.STAR, Ingredient.ofMaterial(Material.GOLD_NUGGET), Shape.CREEPER, Ingredient.vanillaTag(MaterialTags.SKULLS)),
            new RecipeResult(Material.FIREWORK_STAR));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        var fuelCount = 0;
        var dyes = 0;
        var trails = 0;
        var twinkles = 0;
        var shapeCount = 0;

        for (var slot : grid.nonEmptySlots()) {
            var item = slot.item();

            if (this.twinkle.matches(item)) {
                twinkles++;
            } else if (this.trail.matches(item)) {
                trails++;
            } else if (this.fuel.matches(item)) {
                fuelCount++;
            } else if (this.dye.matches(item) && item.has(DataComponents.DYE)) {
                dyes++;
            } else if (this.findShape(item) != null) {
                shapeCount++;
            } else {
                return null;
            }
        }

        if (fuelCount != 1 || dyes == 0 || trails > 1 || twinkles > 1 || shapeCount > 1) {
            return null;
        }

        var shape = Shape.SMALL_BALL;
        var colors = new ArrayList<RGBLike>();
        var hasTrail = false;
        var hasTwinkle = false;

        for (var slot : grid.nonEmptySlots()) {
            var item = slot.item();
            var selected = this.findShape(item);

            if (selected != null) {
                shape = selected;
            } else if (this.twinkle.matches(item)) {
                hasTwinkle = true;
            } else if (this.trail.matches(item)) {
                hasTrail = true;
            } else if (this.dye.matches(item)) {
                colors.add(item.get(DataComponents.DYE, DyeColor.WHITE).fireworkColor());
            }
        }

        var explosion = new FireworkExplosion(shape, colors, List.of(), hasTrail, hasTwinkle);
        return CraftingRecipeMatch.create(this, this.result.create().with(DataComponents.FIREWORK_EXPLOSION, explosion), grid);
    }

    private @Nullable Shape findShape(ItemStack item) {
        for (var entry : this.shapes.entrySet()) {
            if (entry.getValue().matches(item)) {
                return entry.getKey();
            }
        }

        return null;
    }
}
