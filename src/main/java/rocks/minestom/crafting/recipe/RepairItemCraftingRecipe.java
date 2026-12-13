package rocks.minestom.crafting.recipe;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.EnchantmentTags;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;

public final class RepairItemCraftingRecipe implements CraftingRecipe {

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid craftingGrid) {
        var nonEmptySlots = craftingGrid.nonEmptySlots();

        if (nonEmptySlots.size() != 2) {
            return null;
        }

        var firstSlot = nonEmptySlots.get(0);
        var secondSlot = nonEmptySlots.get(1);
        var firstItem = firstSlot.item();
        var secondItem = secondSlot.item();

        if (!this.canCombine(firstItem, secondItem)) {
            return null;
        }

        var usage = new Int2IntOpenHashMap();
        usage.defaultReturnValue(0);
        usage.addTo(firstSlot.slotIndex(), 1);
        usage.addTo(secondSlot.slotIndex(), 1);

        var maxDamage = Math.max(
                firstItem.get(DataComponents.MAX_DAMAGE),
                secondItem.get(DataComponents.MAX_DAMAGE)
        );

        var firstDurability = this.remainingDurability(firstItem);
        var secondDurability = this.remainingDurability(secondItem);

        var combinedDurability = firstDurability + secondDurability + maxDamage * 5 / 100;
        var newDamage = Math.clamp(maxDamage - combinedDurability, 0, maxDamage);

        var result = ItemStack.of(firstItem.material())
                .with(DataComponents.MAX_DAMAGE, maxDamage)
                .with(DataComponents.DAMAGE, newDamage);

        var component = firstItem.material() == Material.ENCHANTED_BOOK ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        var firstEnchantments = firstItem.get(component, EnchantmentList.EMPTY);
        var secondEnchantments = secondItem.get(component, EnchantmentList.EMPTY);
        var enchantments = result.get(component);
        var curses = MinecraftServer.getEnchantmentRegistry().getTag(EnchantmentTags.CURSE);

        if (enchantments != null && curses != null) {
            for (var curse : curses) {
                var level = Math.max(firstEnchantments.level(curse), secondEnchantments.level(curse));

                if (level > 0) {
                    enchantments = enchantments.with(curse, level);
                }
            }

            result = result.with(component, enchantments);
        }

        return new CraftingRecipeMatch(this, result, usage, craftingGrid);
    }

    private int remainingDurability(ItemStack item) {
        var maximum = item.get(DataComponents.MAX_DAMAGE);
        return maximum - Math.clamp(item.get(DataComponents.DAMAGE), 0, maximum);
    }

    private boolean canCombine(ItemStack first, ItemStack second) {
        if (first.material() != second.material()) {
            return false;
        }

        if (first.amount() != 1 || second.amount() != 1) {
            return false;
        }

        if (!first.has(DataComponents.MAX_DAMAGE) || !second.has(DataComponents.MAX_DAMAGE)) {
            return false;
        }

        if (!first.has(DataComponents.DAMAGE) || !second.has(DataComponents.DAMAGE)) {
            return false;
        }

        return true;
    }
}
