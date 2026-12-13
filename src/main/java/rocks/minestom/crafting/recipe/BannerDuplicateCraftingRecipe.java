package rocks.minestom.crafting.recipe;

import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public record BannerDuplicateCraftingRecipe(Ingredient banner, RecipeResult result) implements CraftingRecipe {
    private static final Set<Material> BANNER_MATERIALS = Set.of(
            Material.WHITE_BANNER, Material.ORANGE_BANNER, Material.MAGENTA_BANNER, Material.LIGHT_BLUE_BANNER,
            Material.YELLOW_BANNER, Material.LIME_BANNER, Material.PINK_BANNER, Material.GRAY_BANNER,
            Material.LIGHT_GRAY_BANNER, Material.CYAN_BANNER, Material.PURPLE_BANNER, Material.BLUE_BANNER,
            Material.BROWN_BANNER, Material.GREEN_BANNER, Material.RED_BANNER, Material.BLACK_BANNER
    );

    public BannerDuplicateCraftingRecipe() {
        this(Ingredient.ofTag(BANNER_MATERIALS), RecipeResult.KEEP_INPUT);
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid craftingGrid) {
        var nonEmptySlots = craftingGrid.nonEmptySlots();

        if (nonEmptySlots.size() != 2) {
            return null;
        }

        var bannerColor = nonEmptySlots.getFirst().item().material();
        var source = ItemStack.AIR;

        if (!BANNER_MATERIALS.contains(bannerColor)) {
            return null;
        }

        for (var gridSlot : nonEmptySlots) {
            var item = gridSlot.item();

            if (!this.banner.matches(item) || bannerColor != item.material()) {
                return null;
            }

            var patterns = item.get(DataComponents.BANNER_PATTERNS);
            var layerCount = patterns != null ? patterns.layers().size() : 0;

            if (layerCount > 6 || layerCount > 0 && !source.isAir()) {
                return null;
            }

            if (layerCount > 0) {
                source = item;
            }
        }

        return source.isAir() ? null : CraftingRecipeMatch.create(this, this.result.apply(source), craftingGrid);
    }

    @Override
    public List<ItemStack> getRemainingItems(CraftingGrid craftingGrid) {
        var remainders = new ArrayList<ItemStack>(craftingGrid.size());

        for (var gridSlot : craftingGrid.slots()) {
            var slotItem = gridSlot.item();

            if (!slotItem.isAir() && BANNER_MATERIALS.contains(slotItem.material())) {
                var patterns = slotItem.get(DataComponents.BANNER_PATTERNS);

                if (patterns != null && !patterns.layers().isEmpty()) {
                    remainders.add(slotItem.withAmount(1));
                    continue;
                }
            }

            remainders.add(CraftingRecipe.remainder(slotItem.material()));
        }

        return remainders;
    }
}
