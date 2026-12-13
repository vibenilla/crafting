package rocks.minestom.crafting;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.GameMode;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.inventory.click.Click;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.EffectComponent;
import net.minestom.server.statistic.PlayerStatistic;
import net.minestom.server.statistic.StatisticCategory;
import net.minestom.server.statistic.StatisticType;
import net.minestom.server.utils.inventory.PlayerInventoryUtils;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.recipe.BookRecipe;
import rocks.minestom.crafting.recipe.CraftingRecipe;
import rocks.minestom.crafting.recipe.CraftingRecipeMatch;

import java.util.Arrays;

public final class CraftingWorkspace {
    private final CraftingManager manager;
    private final AbstractInventory inventory;
    private final Player owner;
    private final int resultSlot;
    private final int[] gridSlots;
    private final IntSet gridSlotSet;
    private final int gridWidth;
    private final int gridHeight;

    private boolean updatingGrid;
    private boolean updatingResult;
    private @Nullable CraftingRecipeMatch currentMatch;

    CraftingWorkspace(CraftingManager manager, Player owner, AbstractInventory inventory, int resultSlot, int[] gridSlots, int gridWidth, int gridHeight) {
        this.manager = manager;
        this.owner = owner;
        this.inventory = inventory;
        this.resultSlot = resultSlot;
        this.gridSlots = gridSlots;
        this.gridWidth = gridWidth;
        this.gridHeight = gridHeight;

        var trackedSlots = new IntOpenHashSet();

        for (var slot : gridSlots) {
            trackedSlots.add(slot);
        }

        this.gridSlotSet = IntSets.unmodifiable(trackedSlots);
    }

    public Player owner() {
        return this.owner;
    }

    public int resultSlot() {
        return this.resultSlot;
    }

    public boolean isGridSlot(int slot) {
        return this.gridSlotSet.contains(slot);
    }

    public boolean canInteract(Player player) {
        return this.owner == player && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
            && !this.updatingGrid && !this.updatingResult
            && (this.inventory instanceof CraftingTableInventory table ? player.getOpenInventory() == table && table.isValid(player)
                : player.getOpenInventory() == null);
    }

    public void collect() {
        var playerInventory = this.owner.getInventory();
        var cursor = playerInventory.getCursorItem();
        var limit = CraftingTransfer.limit(cursor);

        if (!this.canInteract(this.owner) || cursor.isAir() || cursor.amount() >= limit) {
            return;
        }

        this.updatingGrid = true;

        try {
            for (var pass = 0; pass < 2; pass++) {
                var personal = this.inventory == playerInventory;
                var count = personal ? 46 : this.gridSlots.length + 37;

                for (var index = 1; index < count && cursor.amount() < limit; index++) {
                    var input = index <= this.gridSlots.length;
                    var inventory = input ? this.inventory : playerInventory;
                    var slot = personal ? PlayerInventoryUtils.convertWindow0SlotToMinestomSlot(index)
                        : input ? index : CraftingTransfer.INVENTORY[index - this.gridSlots.length - 1];
                    var stack = inventory.getItemStack(slot);

                    if (!stack.isSimilar(cursor) || pass == 0 && stack.amount() == limit) {
                        continue;
                    }

                    if (personal && index >= 5 && index < 9 && !this.canRemoveArmor(stack)) {
                        continue;
                    }

                    var amount = Math.min(stack.amount(), limit - cursor.amount());
                    inventory.setItemStack(slot, stack.consume(amount));
                    cursor = cursor.withAmount(cursor.amount() + amount);
                }
            }

            playerInventory.setCursorItem(cursor);
        } finally {
            this.updatingGrid = false;
            this.refresh();
        }
    }

    private boolean canRemoveArmor(ItemStack stack) {
        if (this.owner.getGameMode() == GameMode.CREATIVE) {
            return true;
        }

        for (var key : stack.get(DataComponents.ENCHANTMENTS, EnchantmentList.EMPTY).enchantments().keySet()) {
            var enchantment = MinecraftServer.getEnchantmentRegistry().get(key);

            if (enchantment != null && enchantment.effects().has(EffectComponent.PREVENT_ARMOR_CHANGE)) {
                return false;
            }
        }

        return true;
    }

    public boolean isUpdatingGrid() {
        return this.updatingGrid;
    }

    public boolean isUpdatingResult() {
        return this.updatingResult;
    }

    public @Nullable CraftingRecipeMatch currentMatch() {
        return this.currentMatch;
    }

    public void refresh() {
        this.refresh(null);
    }

    private void refresh(@Nullable CraftingRecipe hint) {
        if (this.updatingGrid || this.updatingResult) {
            return;
        }

        var grid = this.createGrid();
        var recipeMatch = this.manager.match(grid, hint);

        if (recipeMatch != null && !this.manager.getBook().allowed(this.owner, recipeMatch.recipe())) {
            recipeMatch = null;
        }

        this.currentMatch = recipeMatch;
        this.updateResult(recipeMatch == null ? ItemStack.AIR : recipeMatch.result());
    }

    private CraftingGrid createGrid() {
        var slots = new CraftingGrid.CraftingGridSlot[this.gridSlots.length];

        for (var rowIndex = 0; rowIndex < this.gridHeight; rowIndex++) {
            for (var columnIndex = 0; columnIndex < this.gridWidth; columnIndex++) {
                var slotIndex = this.gridSlots[columnIndex + rowIndex * this.gridWidth];
                slots[columnIndex + rowIndex * this.gridWidth] = new CraftingGrid.CraftingGridSlot(slotIndex, this.inventory.getItemStack(slotIndex));
            }
        }

        return new CraftingGrid(this.gridWidth, this.gridHeight, slots);
    }

    boolean place(BookRecipe recipe, boolean makeAll) {
        this.updatingGrid = true;

        try {
            return new RecipePlacement(this.owner, this.createGrid(), recipe).place(this.manager, this.inventory, makeAll);
        } finally {
            this.updatingGrid = false;
            this.refresh(this.inventory instanceof CraftingTableInventory ? recipe.recipe() : null);
        }
    }

    public void shift(AbstractInventory source, int slot) {
        var storage = this.owner.getInventory();
        var stack = source.getItemStack(slot);

        if (stack.isAir() || !this.canInteract(this.owner)) {
            return;
        }

        this.updatingGrid = true;

        try {
            if (source == this.inventory && this.isGridSlot(slot)) {
                stack = CraftingTransfer.insert(storage, CraftingTransfer.INVENTORY, stack);
            } else if (source == storage && this.inventory != storage && slot >= 0 && slot < 36) {
                stack = CraftingTransfer.insert(this.inventory, this.gridSlots, stack);

                if (!stack.isAir()) {
                    stack = CraftingTransfer.insert(storage, slot < 9 ? CraftingTransfer.MAIN : CraftingTransfer.HOTBAR, stack);
                }
            }

            source.setItemStack(slot, stack);
        } finally {
            this.updatingGrid = false;
            this.refresh();
        }
    }

    public void craft(Player player) {
        if (this.canInteract(player)) {
            this.take(new Click.Left(this.resultSlot));
        }
    }

    public void take(Click click) {
        if (!this.canInteract(this.owner) || click.slot() != this.resultSlot || this.currentMatch == null) {
            return;
        }

        var first = this.currentMatch.result().material();
        var repeat = click instanceof Click.LeftShift || click instanceof Click.RightShift || click instanceof Click.DropSlot drop && drop.all();

        while (true) {
            var match = this.currentMatch;

            if (match == null || match.result().material() != first || !this.canInteract(this.owner)
                || !this.manager.getBook().allowed(this.owner, match.recipe())
                || !this.inventory.getItemStack(this.resultSlot).equals(match.result())
                || !Arrays.equals(this.createGrid().slots(), match.grid().slots())) {
                this.refresh();
                return;
            }

            this.updatingGrid = true;

            try {
                if (!this.deliver(click, match)) {
                    return;
                }

                this.currentMatch = null;
                this.consumeInputs(match);
                this.handleRemainders(this.owner, match);
            } finally {
                this.updatingGrid = false;
            }

            this.refresh();
            this.manager.getBook().crafted(this.owner, match);

            if (!repeat || this.currentMatch == null || Arrays.equals(this.currentMatch.grid().slots(), match.grid().slots())) {
                return;
            }
        }
    }

    private boolean deliver(Click click, CraftingRecipeMatch match) {
        var storage = this.owner.getInventory();
        var cursor = storage.getCursorItem();
        var preview = match.result();
        var destination = switch (click) {
            case Click.HotbarSwap swap -> swap.hotbarSlot();
            case Click.OffhandSwap ignored -> PlayerInventoryUtils.OFFHAND_SLOT;
            default -> -1;
        };
        var shift = click instanceof Click.LeftShift || click instanceof Click.RightShift;
        var insertBundle = click instanceof Click.Left && CraftingBundle.isBundle(cursor);

        if (click instanceof Click.Middle) {
            if (cursor.isAir() && this.owner.getGameMode() == GameMode.CREATIVE) {
                storage.setCursorItem(match.recipe().finish(this.owner, preview.withAmount(CraftingTransfer.limit(preview))));
            }

            return false;
        }

        if (shift) {
            if (!CraftingTransfer.hasSpace(storage, CraftingTransfer.OUTPUT, preview)) {
                return false;
            }
        } else if (destination >= 0) {
            if (!storage.getItemStack(destination).isAir()) {
                return false;
            }
        } else if (click instanceof Click.DropSlot) {
            if (!cursor.isAir()) {
                return false;
            }
        } else if (insertBundle) {
            if (!CraftingBundle.fits(cursor, preview)) {
                CraftingBundle.fail(this.owner);
                return false;
            }
        } else if (click instanceof Click.Left || click instanceof Click.Right) {
            if (CraftingBundle.isBundle(preview)) {
                if (click instanceof Click.Right && cursor.isAir()) {
                    return false;
                }

                if (click instanceof Click.Left && !cursor.isAir()) {
                    CraftingBundle.fail(this.owner);
                    return false;
                }
            }

            if (!cursor.isAir() && (!cursor.isSimilar(preview) || cursor.amount() + preview.amount() > CraftingTransfer.limit(cursor))) {
                return false;
            }
        } else {
            return false;
        }

        var output = match.recipe().finish(this.owner, preview);

        if (output.isAir()) {
            return false;
        }

        var crafted = output.amount();

        if (shift) {
            var overflow = CraftingTransfer.insert(storage, CraftingTransfer.OUTPUT, output);
            crafted -= overflow.amount();

            if (crafted == 0) {
                return false;
            }

            if (!overflow.isAir()) {
                this.manager.returnItem(this.owner, overflow, true);
            }
        } else if (destination >= 0) {
            storage.setItemStack(destination, output);
        } else if (click instanceof Click.DropSlot drop) {
            if (!this.manager.drop(this.owner, output)) {
                return false;
            }

            this.owner.getStatisticValueMap().merge(new PlayerStatistic(StatisticCategory.DROPPED, output.material().id()), crafted, Integer::sum);
            this.owner.getStatisticValueMap().merge(new PlayerStatistic(StatisticType.DROP), 1, Integer::sum);
            crafted = drop.all() ? crafted : 1;
        } else if (insertBundle) {
            CraftingBundle.insert(this.owner, cursor, output);
        } else {
            if (!cursor.isAir() && !cursor.isSimilar(output)) {
                return false;
            }

            storage.setCursorItem(output.withAmount(cursor.amount() + crafted));

            if (cursor.isAir() && click instanceof Click.Right) {
                crafted = (crafted + 1) / 2;
            }
        }

        this.owner.getStatisticValueMap().merge(new PlayerStatistic(StatisticCategory.CRAFTED, output.material().id()), crafted, Integer::sum);
        return true;
    }

    private void consumeInputs(CraftingRecipeMatch recipeMatch) {
        for (var usageEntry : recipeMatch.usage().int2IntEntrySet()) {
            var slotIndex = usageEntry.getIntKey();
            var usageAmount = usageEntry.getIntValue();

            if (usageAmount <= 0) {
                continue;
            }

            var slotItem = this.inventory.getItemStack(slotIndex);
            var remaining = slotItem.consume(usageAmount);
            this.inventory.setItemStack(slotIndex, remaining);
        }
    }

    private void handleRemainders(Player player, CraftingRecipeMatch recipeMatch) {
        var remainders = recipeMatch.recipe().getRemainingItems(recipeMatch.grid());
        var gridSlots = recipeMatch.grid().slots();

        for (var slotOffset = 0; slotOffset < gridSlots.length; slotOffset++) {
            var remainder = remainders.get(slotOffset);

            if (remainder == null || remainder.isAir()) {
                continue;
            }

            var slotIndex = gridSlots[slotOffset].slotIndex();
            var currentStack = this.inventory.getItemStack(slotIndex);

            if (currentStack.isAir()) {
                this.inventory.setItemStack(slotIndex, remainder);
            } else if (currentStack.isSimilar(remainder)) {
                this.inventory.setItemStack(slotIndex, currentStack.withAmount(currentStack.amount() + remainder.amount()));
            } else {
                var remaining = CraftingTransfer.store(player, remainder);

                if (!remaining.isAir() && player.getGameMode() != GameMode.CREATIVE) {
                    this.manager.returnItem(player, remaining, true);
                }
            }
        }
    }

    private void updateResult(ItemStack stack) {
        this.updatingResult = true;

        try {
            this.inventory.setItemStack(this.resultSlot, stack);
        } finally {
            this.updatingResult = false;
        }
    }

    public void returnGridItems(Player player) {
        this.clear(player, false, false);
    }

    void clear(Player player, boolean returnCursor, boolean dropOnly) {
        if (player != this.owner || this.updatingGrid) {
            return;
        }

        this.currentMatch = null;
        this.updatingGrid = true;

        try {
            this.updateResult(ItemStack.AIR);

            if (returnCursor) {
                var cursor = player.getInventory().getCursorItem();
                player.getInventory().setCursorItem(ItemStack.AIR);

                if (!cursor.isAir()) {
                    this.manager.returnItem(player, cursor, dropOnly);
                }
            }

            for (var slotIndex : this.gridSlots) {
                var gridItem = this.inventory.getItemStack(slotIndex);

                if (gridItem.isAir()) {
                    continue;
                }

                this.inventory.setItemStack(slotIndex, ItemStack.AIR);
                this.manager.returnItem(player, gridItem, dropOnly);
            }
        } finally {
            this.updatingGrid = false;
        }
    }
}
