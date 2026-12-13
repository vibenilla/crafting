package rocks.minestom.crafting.listener;

import net.minestom.server.event.EventListener;
import net.minestom.server.event.inventory.InventoryCloseEvent;
import org.jetbrains.annotations.NotNull;
import rocks.minestom.crafting.CraftingManager;

public final class CraftingCloseListener implements EventListener<@NotNull InventoryCloseEvent> {
    private final CraftingManager craftingManager;

    public CraftingCloseListener(CraftingManager craftingManager) {
        this.craftingManager = craftingManager;
    }

    @Override
    public @NotNull Class<InventoryCloseEvent> eventType() {
        return InventoryCloseEvent.class;
    }

    @Override
    public @NotNull Result run(@NotNull InventoryCloseEvent event) {
        this.craftingManager.unregisterInventory(event.getInventory());
        return Result.SUCCESS;
    }
}
