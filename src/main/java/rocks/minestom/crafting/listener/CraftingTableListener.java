package rocks.minestom.crafting.listener;

import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.GameMode;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.statistic.PlayerStatistic;
import net.minestom.server.statistic.StatisticType;
import org.jetbrains.annotations.NotNull;
import rocks.minestom.crafting.CraftingManager;

public final class CraftingTableListener implements EventListener<@NotNull PlayerBlockInteractEvent> {
    private final CraftingManager craftingManager;

    public CraftingTableListener(CraftingManager craftingManager) {
        this.craftingManager = craftingManager;
    }

    @Override
    public @NotNull Class<PlayerBlockInteractEvent> eventType() {
        return PlayerBlockInteractEvent.class;
    }

    @Override
    public @NotNull Result run(@NotNull PlayerBlockInteractEvent event) {
        if (event.isCancelled() || event.getHand() != PlayerHand.MAIN || !event.getBlock().compare(Block.CRAFTING_TABLE)) {
            return Result.SUCCESS;
        }

        var player = event.getPlayer();
        var spectator = player.getGameMode() == GameMode.SPECTATOR;

        if (player.isDead() || !spectator && player.isSneaking() && (!player.getItemInMainHand().isAir() || !player.getItemInOffHand().isAir())) {
            return Result.SUCCESS;
        }

        event.setBlockingItemUse(true);

        if (this.craftingManager.openCraftingTable(player, event.getBlockPosition()) && !spectator) {
            player.getStatisticValueMap().merge(new PlayerStatistic(StatisticType.INTERACT_WITH_CRAFTING_TABLE), 1, Integer::sum);
        }

        return Result.SUCCESS;
    }
}
