package rocks.minestom.crafting;

import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.ItemEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.item.ItemStack;
import net.minestom.server.utils.inventory.PlayerInventoryUtils;
import net.minestom.server.utils.time.TimeUnit;

import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

final class CraftingTransfer {
    static final int[] MAIN = IntStream.range(9, 36).toArray();
    static final int[] HOTBAR = IntStream.range(0, 9).toArray();
    static final int[] INVENTORY = IntStream.range(0, 36).map(index -> (index + 9) % 36).toArray();
    static final int[] OUTPUT = IntStream.range(0, 36).map(index -> INVENTORY[35 - index]).toArray();
    private static final int[] STORAGE = IntStream.range(0, 36).toArray();

    private CraftingTransfer() {
    }

    static int limit(ItemStack item) {
        return Math.clamp(item.get(DataComponents.MAX_STACK_SIZE, 1), 1, 99);
    }

    static boolean hasSpace(AbstractInventory inventory, int[] slots, ItemStack item) {
        for (var slot : slots) {
            var current = inventory.getItemStack(slot);

            if (current.isAir() || current.isSimilar(item) && current.amount() < limit(current)) {
                return true;
            }
        }

        return false;
    }

    static ItemStack insert(AbstractInventory inventory, int[] slots, ItemStack item) {
        for (var slot : slots) {
            item = merge(inventory, slot, item);

            if (item.isAir()) {
                return item;
            }
        }

        for (var slot : slots) {
            if (inventory.getItemStack(slot).isAir()) {
                var amount = Math.min(item.amount(), limit(item));
                inventory.setItemStack(slot, item.withAmount(amount));
                item = item.consume(amount);

                if (item.isAir()) {
                    break;
                }
            }
        }

        return item;
    }

    static ItemStack store(Player player, ItemStack item) {
        var inventory = player.getInventory();
        item = merge(inventory, player.getHeldSlot(), item);
        item = merge(inventory, PlayerInventoryUtils.OFFHAND_SLOT, item);
        return item.isAir() ? item : insert(inventory, STORAGE, item);
    }

    static boolean spawn(Player player, ItemStack item) {
        var instance = player.getInstance();

        if (instance == null || item.isAir() || !instance.isChunkLoaded(player.getPosition())) {
            return false;
        }

        var random = ThreadLocalRandom.current();
        var position = player.getPosition().add(0.0, player.getEyeHeight() - 0.3F, 0.0);
        var angle = random.nextFloat() * (float) (Math.PI * 2.0);
        var spread = 0.02F * random.nextFloat();
        var vertical = 0.1F + (random.nextFloat() - random.nextFloat()) * 0.1F;
        var velocity = position.direction().mul(0.3F).add(new Vec(Math.cos(angle) * spread, vertical, Math.sin(angle) * spread));
        var entity = new ItemEntity(item);
        entity.setPickupDelay(40L, TimeUnit.SERVER_TICK);
        entity.setVelocity(velocity.mul(20.0));

        if (entity.setInstance(instance, position) == null) {
            return false;
        }

        player.swingMainHand();
        return true;
    }

    private static ItemStack merge(AbstractInventory inventory, int slot, ItemStack item) {
        var current = inventory.getItemStack(slot);

        if (item.isAir() || !current.isSimilar(item) || current.amount() >= limit(current)) {
            return item;
        }

        var amount = Math.min(item.amount(), limit(current) - current.amount());
        inventory.setItemStack(slot, current.withAmount(current.amount() + amount));
        return item.consume(amount);
    }
}
