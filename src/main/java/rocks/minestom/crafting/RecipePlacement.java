package rocks.minestom.crafting;

import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.utils.inventory.PlayerInventoryUtils;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.recipe.BookRecipe;
import rocks.minestom.crafting.recipe.ShapedCraftingRecipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;

final class RecipePlacement {
    private final Player player;
    private final CraftingGrid grid;
    private final BookRecipe recipe;
    private final Map<Material, Integer> available = new LinkedHashMap<>();

    RecipePlacement(Player player, CraftingGrid grid, BookRecipe recipe) {
        this.player = player;
        this.grid = grid;
        this.recipe = recipe;

        for (var slot = 0; slot < 36; slot++) {
            this.account(player.getInventory().getItemStack(slot));
        }

        for (var slot : grid.nonEmptySlots()) {
            this.account(slot.item());
        }
    }

    private void account(ItemStack item) {
        if (this.usable(item)) {
            this.available.merge(item.material(), Math.min(item.amount(), CraftingTransfer.limit(item)), Integer::sum);
        }
    }

    private boolean usable(ItemStack item) {
        var damaged = item.has(DataComponents.MAX_DAMAGE) && !item.has(DataComponents.UNBREAKABLE) && item.get(DataComponents.DAMAGE, 0) > 0;
        return !item.isAir() && !damaged && !item.has(DataComponents.CUSTOM_NAME)
            && item.get(DataComponents.ENCHANTMENTS, EnchantmentList.EMPTY).enchantments().isEmpty();
    }

    private boolean canClear() {
        var storage = this.player.getInventory();
        var free = 0;

        for (var slot = 0; slot < 36; slot++) {
            if (storage.getItemStack(slot).isAir()) {
                free++;
            }
        }

        var reserved = new ArrayList<ItemStack>();

        for (var slot : this.grid.nonEmptySlots()) {
            var item = slot.item();
            var room = this.canMerge(storage.getItemStack(PlayerInventoryUtils.OFFHAND_SLOT), item);

            for (var index = 0; !room && index < 36; index++) {
                room = this.canMerge(storage.getItemStack(index), item);
            }

            if (room) {
                continue;
            }

            for (var index = 0; index < reserved.size(); index++) {
                var other = reserved.get(index);

                if (other.material() == item.material() && other.amount() + item.amount() <= CraftingTransfer.limit(other)) {
                    reserved.set(index, other.withAmount(other.amount() + item.amount()));
                    room = true;
                    break;
                }
            }

            if (!room) {
                if (reserved.size() >= free) {
                    return false;
                }

                reserved.add(item);
            }
        }

        return true;
    }

    private boolean canMerge(ItemStack current, ItemStack item) {
        return current.isSimilar(item) && current.amount() < CraftingTransfer.limit(current);
    }

    boolean place(CraftingManager manager, AbstractInventory inventory, boolean makeAll) {
        var targets = this.targets();

        if (targets.length == 0 || this.player.getGameMode() != GameMode.CREATIVE && !this.canClear()) {
            return false;
        }

        var maximum = this.maximum();

        if (maximum == 0) {
            this.clear(manager, inventory);
            return true;
        }

        var amount = 1;

        if (this.recipe.recipe().match(this.grid) != null) {
            amount = Integer.MAX_VALUE;

            for (var slot : this.grid.nonEmptySlots()) {
                var item = slot.item();

                if (Math.min(maximum, CraftingTransfer.limit(item)) < item.amount() + 1) {
                    return false;
                }

                amount = Math.min(amount, item.amount() + 1);
            }
        }

        if (makeAll) {
            amount = maximum;
        }

        var choices = this.pick(amount);

        if (choices == null) {
            return false;
        }

        var adjusted = amount;

        for (var material : choices) {
            adjusted = Math.min(adjusted, material.prototype().get(DataComponents.MAX_STACK_SIZE, 1));
        }

        if (adjusted != amount) {
            choices = this.pick(adjusted);

            if (choices == null) {
                return false;
            }
        }

        this.clear(manager, inventory);

        for (var index = 0; index < targets.length; index++) {
            var slot = this.grid.slot(targets[index] % this.grid.width(), targets[index] / this.grid.width());
            this.move(inventory, slot.slotIndex(), choices[index], adjusted);
        }

        return false;
    }

    private void clear(CraftingManager manager, AbstractInventory inventory) {
        for (var slot : this.grid.nonEmptySlots()) {
            inventory.setItemStack(slot.slotIndex(), ItemStack.AIR);
            manager.returnItem(this.player, slot.item(), false);
        }
    }

    private void move(AbstractInventory inventory, int target, Material material, int amount) {
        var storage = this.player.getInventory();
        var placed = ItemStack.AIR;

        for (var slot = 0; slot < 36 && placed.amount() < amount; slot++) {
            var item = storage.getItemStack(slot);

            if (item.material() != material || !this.usable(item) || !placed.isAir() && !item.isSimilar(placed)) {
                continue;
            }

            var count = Math.min(item.amount(), Math.min(amount, CraftingTransfer.limit(item)) - placed.amount());
            storage.setItemStack(slot, item.consume(count));
            placed = item.withAmount(placed.amount() + count);
        }

        inventory.setItemStack(target, placed);
    }

    private int[] targets() {
        var size = this.recipe.materials().size();

        if (size > this.grid.size()) {
            return new int[0];
        }

        if (!(this.recipe.recipe() instanceof ShapedCraftingRecipe shaped)) {
            return IntStream.range(0, size).toArray();
        }

        if (shaped.width() > this.grid.width() || shaped.height() > this.grid.height()) {
            return new int[0];
        }

        var left = (this.grid.width() - shaped.width()) / 2;
        var top = (this.grid.height() - shaped.height()) / 2;
        var pattern = shaped.pattern();
        return IntStream.range(0, pattern.length).filter(index -> pattern[index] != null)
            .map(index -> left + index % shaped.width() + (top + index / shaped.width()) * this.grid.width()).toArray();
    }

    private int maximum() {
        var lower = 0;
        var upper = this.available.values().stream().mapToInt(Integer::intValue).max().orElse(0);

        while (lower < upper) {
            var middle = (lower + upper + 1) / 2;

            if (this.pick(middle) == null) {
                upper = middle - 1;
            } else {
                lower = middle;
            }
        }

        return lower;
    }

    private Material @Nullable [] pick(int amount) {
        var count = this.recipe.materials().size();
        var candidates = new ArrayList<Material>();

        for (var entry : this.available.entrySet()) {
            var copies = Math.min(count, entry.getValue() / amount);

            for (var copy = 0; copy < copies; copy++) {
                candidates.add(entry.getKey());
            }
        }

        var assignments = new int[candidates.size()];
        Arrays.fill(assignments, -1);
        var selected = new Material[count];

        for (var index = 0; index < count; index++) {
            if (!this.assign(index, candidates, assignments, new boolean[assignments.length])) {
                return null;
            }
        }

        for (var index = 0; index < assignments.length; index++) {
            if (assignments[index] >= 0) {
                selected[assignments[index]] = candidates.get(index);
            }
        }

        return selected;
    }

    private boolean assign(int ingredient, ArrayList<Material> candidates, int[] assignments, boolean[] visited) {
        var choices = this.recipe.materials().get(ingredient);

        for (var index = 0; index < assignments.length; index++) {
            if (visited[index] || !choices.contains(candidates.get(index))) {
                continue;
            }

            visited[index] = true;

            if (assignments[index] == -1 || this.assign(assignments[index], candidates, assignments, visited)) {
                assignments[index] = ingredient;
                return true;
            }
        }

        return false;
    }
}
