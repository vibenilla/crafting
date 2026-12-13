package rocks.minestom.crafting;

import net.kyori.adventure.text.Component;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.inventory.InventoryType;
import org.jspecify.annotations.Nullable;

final class CraftingTableInventory extends Inventory {
    private final CraftingManager manager;
    private final CraftingWorkspace workspace;
    private final Instance instance;
    private final @Nullable Point position;

    CraftingTableInventory(CraftingManager manager, Player player, @Nullable Point position) {
        super(InventoryType.CRAFTING, Component.translatable("container.crafting"));
        this.manager = manager;
        this.instance = player.getInstance();
        this.position = position;
        this.workspace = new CraftingWorkspace(manager, player, this, 0, new int[] { 1, 2, 3, 4, 5, 6, 7, 8, 9 }, 3, 3);
    }

    static boolean inRange(Player player, Point block, double buffer) {
        var eye = player.getPosition().add(0.0, player.getEyeHeight(), 0.0);
        var range = player.getAttributeValue(Attribute.BLOCK_INTERACTION_RANGE) + buffer;
        var x = eye.x() - Math.clamp(eye.x(), block.blockX(), block.blockX() + 1.0);
        var y = eye.y() - Math.clamp(eye.y(), block.blockY(), block.blockY() + 1.0);
        var z = eye.z() - Math.clamp(eye.z(), block.blockZ(), block.blockZ() + 1.0);
        return x * x + y * y + z * z < range * range;
    }

    @Override
    public boolean addViewer(Player player) {
        if (player != this.workspace.owner()) {
            return false;
        }

        this.workspace.refresh();
        return super.addViewer(player);
    }

    @Override
    public boolean removeViewer(Player player) {
        if (this.getViewers().contains(player)) {
            this.workspace.clear(player, true, false);
        }

        return super.removeViewer(player);
    }

    boolean isValid(Player player) {
        return player == this.workspace.owner() && (this.position == null || this.instance == player.getInstance()
            && inRange(player, this.position, 4.0) && this.instance.isChunkLoaded(this.position)
            && this.instance.getBlock(this.position).compare(Block.CRAFTING_TABLE));
    }

    @Nullable CraftingWorkspace getWorkspace(CraftingManager manager) {
        return this.manager == manager ? this.workspace : null;
    }
}
