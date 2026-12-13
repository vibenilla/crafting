package rocks.minestom.crafting.recipe;

import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.WrittenBookContent;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;
import rocks.minestom.crafting.ItemTagManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record BookCloningCraftingRecipe(Ingredient source, Ingredient material, int minimum, int maximum,
                                       RecipeResult result) implements CraftingRecipe {
    public BookCloningCraftingRecipe(ItemTagManager tagManager) {
        this(Ingredient.ofMaterial(Material.WRITTEN_BOOK), Ingredient.ofTag(tagManager.materials(Key.key("minecraft:book_cloning_target"))),
            0, 1, new RecipeResult(Material.WRITTEN_BOOK));
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid craftingGrid) {
        var nonEmptySlots = craftingGrid.nonEmptySlots();

        if (nonEmptySlots.size() < 2) {
            return null;
        }

        var writtenBook = ItemStack.AIR;
        var blankBookCount = 0;

        for (var gridSlot : nonEmptySlots) {
            var item = gridSlot.item();

            if (this.source.matches(item)) {
                if (!writtenBook.isAir()) {
                    return null;
                }

                writtenBook = item;
            } else if (this.material != null && this.material.matches(item)) {
                blankBookCount++;
            } else {
                return null;
            }
        }

        var content = writtenBook.get(DataComponents.WRITTEN_BOOK_CONTENT);

        if (content == null || content.generation() < this.minimum || content.generation() > this.maximum) {
            return null;
        }

        var newContent = new WrittenBookContent(
                content.title(),
                content.author(),
                content.generation() + 1,
                content.pages(),
                content.resolved()
        );

        var output = this.result.apply(writtenBook, blankBookCount - 1).with(DataComponents.WRITTEN_BOOK_CONTENT, newContent);
        return CraftingRecipeMatch.create(this, output, craftingGrid);
    }

    @Override
    public List<ItemStack> getRemainingItems(CraftingGrid craftingGrid) {
        var remainders = new ArrayList<>(Collections.nCopies(craftingGrid.size(), ItemStack.AIR));

        var slots = craftingGrid.slots();

        for (var index = 0; index < slots.length; index++) {
            var slotItem = slots[index].item();
            var remainder = CraftingRecipe.remainder(slotItem.material());

            if (!remainder.isAir()) {
                remainders.set(index, remainder);
            } else if (slotItem.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
                remainders.set(index, slotItem.withAmount(1));
                break;
            }
        }

        return remainders;
    }
}
