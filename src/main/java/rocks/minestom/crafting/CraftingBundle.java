package rocks.minestom.crafting;

import net.kyori.adventure.sound.Sound;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.MaterialTags;
import net.minestom.server.sound.SoundEvent;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

final class CraftingBundle {
    private static final BigInteger CAPACITY = capacity();

    private CraftingBundle() {
    }

    private static BigInteger capacity() {
        var capacity = BigInteger.ONE;

        for (var size = 2; size <= 99; size++) {
            var divisor = BigInteger.valueOf(size);
            capacity = capacity.divide(capacity.gcd(divisor)).multiply(divisor);
        }

        return capacity;
    }

    static boolean isBundle(ItemStack item) {
        return item.has(DataComponents.BUNDLE_CONTENTS) && MaterialTags.BUNDLES.contains(Material.staticRegistry(), item.material());
    }

    static boolean fits(ItemStack bundle, ItemStack item) {
        return !MaterialTags.SHULKER_BOXES.contains(Material.staticRegistry(), item.material())
            && contentsWeight(bundle).add(weight(item)).compareTo(CAPACITY) <= 0;
    }

    private static BigInteger contentsWeight(ItemStack bundle) {
        var weight = BigInteger.ZERO;

        for (var item : bundle.get(DataComponents.BUNDLE_CONTENTS, List.of())) {
            weight = weight.add(weight(item));
        }

        return weight;
    }

    private static BigInteger weight(ItemStack item) {
        var unit = CAPACITY;

        if (item.has(DataComponents.BUNDLE_CONTENTS)) {
            unit = contentsWeight(item).add(CAPACITY.shiftRight(4));
        } else if (item.get(DataComponents.BEES, List.of()).isEmpty()) {
            unit = CAPACITY.divide(BigInteger.valueOf(item.maxStackSize()));
        }

        return unit.multiply(BigInteger.valueOf(item.amount()));
    }

    static void insert(Player player, ItemStack bundle, ItemStack item) {
        var contents = new ArrayList<>(bundle.get(DataComponents.BUNDLE_CONTENTS, List.of()));

        for (var index = 0; index < contents.size(); index++) {
            if (item.maxStackSize() > 1 && item.isSimilar(contents.get(index))) {
                item = item.withAmount(item.amount() + contents.remove(index).amount());
                break;
            }
        }

        contents.addFirst(item);
        player.getInventory().setCursorItem(bundle.with(DataComponents.BUNDLE_CONTENTS, contents));
        player.playSound(Sound.sound(SoundEvent.ITEM_BUNDLE_INSERT, Sound.Source.PLAYER, 0.8F, 0.8F + ThreadLocalRandom.current().nextFloat() * 0.4F));
    }

    static void fail(Player player) {
        player.playSound(Sound.sound(SoundEvent.ITEM_BUNDLE_INSERT_FAIL, Sound.Source.PLAYER, 1.0F, 1.0F));
    }
}
