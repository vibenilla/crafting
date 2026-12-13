package rocks.minestom.crafting.recipe;

import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.MaterialTags;
import net.minestom.server.item.component.MapPostProcessing;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.CraftingMaps;
import rocks.minestom.crafting.Ingredient;

import java.util.List;

public record MapExtendingCraftingRecipe(Ingredient map, Ingredient material, RecipeResult result, CraftingMaps maps) implements CraftingRecipe {
    public MapExtendingCraftingRecipe() {
        this(Ingredient.vanillaTag(MaterialTags.EXTENDABLE_MAPS), Ingredient.ofMaterial(Material.PAPER),
            RecipeResult.KEEP_INPUT, new CraftingMaps.Memory());
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid grid) {
        if (grid.width() != 3 || grid.height() != 3) {
            return null;
        }

        var source = ItemStack.AIR;

        for (var index = 0; index < grid.size(); index++) {
            var item = grid.slot(index % 3, index / 3).item();
            var ingredient = index == 4 ? this.map : this.material;

            if (!ingredient.matches(item)) {
                return null;
            }

            if (source.isAir() && item.has(DataComponents.MAP_ID)) {
                source = item;
            }
        }

        var id = source.get(DataComponents.MAP_ID);
        var data = id == null ? null : this.maps.get(id);

        if (data == null || data.scale() >= 4) {
            return null;
        }

        var output = this.result.apply(source).with(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.SCALE);
        return CraftingRecipeMatch.create(this, output, grid);
    }

    @Override
    public ItemStack finish(Player player, ItemStack preview) {
        var id = preview.get(DataComponents.MAP_ID);
        var source = id == null ? null : this.maps.get(id);

        if (source == null || source.scale() >= 4) {
            return ItemStack.AIR;
        }

        var scaled = source.scaled();
        var newId = this.maps.create(scaled);
        player.sendPacket(new MapDataPacket(newId, (byte) scaled.scale(), false, scaled.trackingPosition(), List.of(), null));
        return preview.without(DataComponents.MAP_POST_PROCESSING).with(DataComponents.MAP_ID, newId);
    }
}
