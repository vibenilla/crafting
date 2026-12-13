package rocks.minestom.crafting.listener;

import net.minestom.server.event.EventListener;
import net.minestom.server.event.inventory.InventoryPreClickEvent;
import net.minestom.server.inventory.click.Click;
import rocks.minestom.crafting.CraftingManager;

public final class CraftingShiftClickListener implements EventListener<InventoryPreClickEvent> {
    private final CraftingManager craftingManager;

    public CraftingShiftClickListener(CraftingManager craftingManager) {
        this.craftingManager = craftingManager;
    }

    @Override
    public Class<InventoryPreClickEvent> eventType() {
        return InventoryPreClickEvent.class;
    }

    @Override
    public Result run(InventoryPreClickEvent event) {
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
        } else if (click instanceof Click.Double) {
            event.setCancelled(true);

            if (event.getClickedItem().isAir()) {
                workspace.collect();
            }
        } else if (event.getInventory() == active && slot == workspace.resultSlot()) {
            event.setCancelled(true);
            workspace.take(click);
        } else if ((click instanceof Click.LeftShift || click instanceof Click.RightShift) && (open != null || workspace.isGridSlot(slot))) {
            event.setCancelled(true);
            workspace.shift(event.getInventory(), slot);
        }

        return Result.SUCCESS;
    }
}
