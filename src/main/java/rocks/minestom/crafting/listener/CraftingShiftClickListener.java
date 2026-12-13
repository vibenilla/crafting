package rocks.minestom.crafting.listener;

import net.minestom.server.event.EventListener;
import net.minestom.server.event.inventory.InventoryPreClickEvent;
import net.minestom.server.inventory.click.Click;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import rocks.minestom.crafting.CraftingManager;
import rocks.minestom.crafting.CraftingWorkspace;

public final class CraftingShiftClickListener implements EventListener<@NotNull InventoryPreClickEvent> {
    private final CraftingManager craftingManager;

    public CraftingShiftClickListener(CraftingManager craftingManager) {
        this.craftingManager = craftingManager;
    }

    @Override
    public @NotNull Class<InventoryPreClickEvent> eventType() {
        return InventoryPreClickEvent.class;
    }

    @Override
    public @NotNull Result run(@NotNull InventoryPreClickEvent event) {
        if (event.isCancelled()) {
            return Result.SUCCESS;
        }

        var player = event.getPlayer();
        var open = player.getOpenInventory();
        var active = open == null ? player.getInventory() : open;
        var workspace = this.craftingManager.workspace(active);

        if (workspace == null) {
            return Result.SUCCESS;
        }

        if (!workspace.canInteract(player)) {
            event.setCancelled(true);
            return Result.SUCCESS;
        }

        var click = event.getClick();
        var slot = event.getSlot();

        if (click instanceof Click.Drag drag && event.getInventory() == active && drag.slots().contains(workspace.resultSlot())) {
            var slots = drag.slots().stream().filter(target -> target != workspace.resultSlot()).distinct().toList();

            if (slots.isEmpty()) {
                event.setCancelled(true);
            } else {
                event.setClick(switch (drag) {
                    case Click.LeftDrag ignored -> new Click.LeftDrag(slots);
                    case Click.RightDrag ignored -> new Click.RightDrag(slots);
                    case Click.MiddleDrag ignored -> new Click.MiddleDrag(slots);
                });
            }

            return Result.SUCCESS;
        }

        if (event.getInventory() == active && slot == workspace.resultSlot()) {
            this.handleResultSlotClick(event, workspace, click);
            return Result.SUCCESS;
        }

        if (click instanceof Click.Double) {
            event.setCancelled(true);

            if (event.getClickedItem().isAir()) {
                workspace.collect();
            }

            return Result.SUCCESS;
        }

        if (click instanceof Click.LeftShift || click instanceof Click.RightShift) {
            this.handlePlayerInventoryShift(event, (Click) click);
        }

        return Result.SUCCESS;
    }

    private void handleResultSlotClick(InventoryPreClickEvent event, CraftingWorkspace workspace, Click click) {
        if (click instanceof Click.LeftShift || click instanceof Click.RightShift) {
            this.handleShiftCraft(event, workspace);
            return;
        }

        if (click instanceof Click.Left) {
            this.handleResultPickup(event, workspace, false);
            return;
        }

        if (click instanceof Click.Right) {
            this.handleResultPickup(event, workspace, true);
            return;
        }

        event.setCancelled(true);
    }

    private void handleShiftCraft(InventoryPreClickEvent event, CraftingWorkspace workspace) {
        event.setCancelled(true);

        while (true) {
            var recipeMatch = workspace.currentMatch();

            if (recipeMatch == null) {
                break;
            }

            var output = recipeMatch.recipe().finish(event.getPlayer(), recipeMatch.result());

            if (output.isAir() || !event.getPlayer().getInventory().addItemStack(output)) {
                break;
            }

            workspace.craft(event.getPlayer());
        }
    }

    private void handleResultPickup(InventoryPreClickEvent event, CraftingWorkspace workspace, boolean isRightClick) {
        event.setCancelled(true);
        var recipeMatch = workspace.currentMatch();

        if (recipeMatch == null) {
            return;
        }

        var resultStack = recipeMatch.result();

        if (resultStack.isAir()) {
            return;
        }

        var playerInventory = event.getPlayer().getInventory();
        var cursorItem = playerInventory.getCursorItem();
        int pickupAmount = isRightClick ? 1 : resultStack.amount();

        if (!this.canPickup(cursorItem, resultStack, pickupAmount)) {
            return;
        }

        resultStack = recipeMatch.recipe().finish(event.getPlayer(), resultStack);

        if (resultStack.isAir()) {
            return;
        }

        if (cursorItem.isAir()) {
            playerInventory.setCursorItem(resultStack.withAmount(pickupAmount));
        } else {
            playerInventory.setCursorItem(cursorItem.withAmount(cursorItem.amount() + pickupAmount));
        }

        workspace.craft(event.getPlayer());
    }

    private boolean canPickup(ItemStack cursorItem, ItemStack resultStack, int pickupAmount) {
        if (pickupAmount <= 0) {
            return false;
        }

        if (cursorItem.isAir()) {
            return true;
        }

        if (!cursorItem.isSimilar(resultStack)) {
            return false;
        }

        return cursorItem.amount() + pickupAmount <= cursorItem.maxStackSize();
    }

    private void handlePlayerInventoryShift(InventoryPreClickEvent event, Click click) {
        var openInventory = event.getPlayer().getOpenInventory();

        if (openInventory == null) {
            return;
        }

        var openWorkspace = this.craftingManager.workspace(openInventory);

        if (openWorkspace == null) {
            return;
        }

        if (event.getInventory() != event.getPlayer().getInventory()) {
            return;
        }

        event.setCancelled(true);
        var button = click instanceof Click.RightShift ? 1 : 0;
        event.getPlayer().getInventory().shiftClick(event.getPlayer(), event.getSlot(), button);
    }
}
