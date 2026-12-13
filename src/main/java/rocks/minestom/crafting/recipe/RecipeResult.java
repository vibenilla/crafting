package rocks.minestom.crafting.recipe;

import com.google.gson.JsonElement;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponentMap;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.registry.RegistryTranscoder;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingBundle;

import java.util.List;
import java.util.Objects;

public record RecipeResult(@Nullable Material material, int count, DataComponentMap components) {
    public static final RecipeResult KEEP_INPUT = new RecipeResult(null, 1, DataComponentMap.EMPTY);

    public RecipeResult {
        if (count < 1 || count > 99 || material == Material.AIR) {
            throw new IllegalArgumentException("Invalid crafting result");
        }
    }

    public RecipeResult(Material material) {
        this(material, 1, DataComponentMap.EMPTY);
    }

    public static RecipeResult read(JsonElement element, boolean allowInheritedMaterial) {
        if (element.isJsonPrimitive()) {
            return new RecipeResult(Objects.requireNonNull(Material.fromKey(Key.key(element.getAsString()))));
        }

        var object = element.getAsJsonObject();
        var material = object.has("id") ? Objects.requireNonNull(Material.fromKey(Key.key(object.get("id").getAsString()))) : null;

        if (material == null && !allowInheritedMaterial) {
            throw new IllegalArgumentException("Missing result item");
        }

        if (object.has("count") && !object.getAsJsonPrimitive("count").isNumber()) {
            throw new IllegalArgumentException("Invalid result count");
        }

        var count = object.has("count") ? object.get("count").getAsBigDecimal().intValueExact() : 1;
        var components = DataComponentMap.EMPTY;

        if (object.has("components")) {
            var transcoder = new RegistryTranscoder<>(Transcoder.JSON, MinecraftServer.process());
            components = DataComponent.PATCH_CODEC.decode(transcoder, object.get("components")).orElseThrow();
        }

        return new RecipeResult(material, count, components);
    }

    public static boolean isValid(ItemStack stack) {
        var maximum = stack.get(DataComponents.MAX_STACK_SIZE, 1);

        if (stack.isAir() || maximum > 99 || stack.amount() > maximum) {
            return false;
        }

        var durability = stack.get(DataComponents.MAX_DAMAGE);

        if (durability != null && (durability < 1 || maximum > 1 || !stack.has(DataComponents.UNBREAKABLE) && stack.get(DataComponents.DAMAGE, 0) >= durability)) {
            return false;
        }

        for (var component : List.of(DataComponents.CONTAINER, DataComponents.BUNDLE_CONTENTS, DataComponents.CHARGED_PROJECTILES)) {
            for (var item : stack.get(component, List.of())) {
                if (item.amount() > item.get(DataComponents.MAX_STACK_SIZE, 1)) {
                    return false;
                }
            }
        }

        return !stack.has(DataComponents.BUNDLE_CONTENTS) || CraftingBundle.validWeight(stack);
    }

    public ItemStack create() {
        return this.apply(ItemStack.AIR, 0);
    }

    public ItemStack apply(ItemStack original) {
        return this.apply(original, 0);
    }

    public ItemStack apply(ItemStack original, int extraCount) {
        var material = this.material == null ? original.material() : this.material;
        var result = ItemStack.of(material, this.count + extraCount, original.componentPatch());

        for (var entry : this.components.entrySet()) {
            @SuppressWarnings("unchecked")
            var component = (DataComponent<Object>) entry.component();
            result = entry.value() == null ? result.without(component) : result.with(component, entry.value());
        }

        return isValid(result) ? result : ItemStack.AIR;
    }
}
