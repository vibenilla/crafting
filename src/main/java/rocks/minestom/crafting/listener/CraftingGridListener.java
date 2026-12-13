package rocks.minestom.crafting.listener;

import net.minestom.server.event.EventListener;
import net.minestom.server.event.inventory.InventoryItemChangeEvent;
import net.minestom.server.inventory.PlayerInventory;
import org.jetbrains.annotations.NotNull;
import rocks.minestom.crafting.CraftingManager;

public final class CraftingGridListener implements EventListener<InventoryItemChangeEvent> {
    private final CraftingManager craftingManager;

    public CraftingGridListener(CraftingManager craftingManager) {
        this.craftingManager = craftingManager;
    }

    @Override
    public @NotNull Class<InventoryItemChangeEvent> eventType() {
        return InventoryItemChangeEvent.class;
    }

    @Override
    public @NotNull Result run(@NotNull InventoryItemChangeEvent event) {
        var workspace = this.craftingManager.workspace(event.getInventory());

        if (workspace == null) {
            return Result.SUCCESS;
        }

        var slotIndex = event.getSlot();

        if (workspace.isGridSlot(slotIndex) || slotIndex == workspace.resultSlot()) {
            workspace.refresh();
        } else if (event.getInventory() instanceof PlayerInventory) {
            this.craftingManager.inventoryChanged(workspace.owner(), event.getNewItem().material());
        }

        return Result.SUCCESS;
    }
}
