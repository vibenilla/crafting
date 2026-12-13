package rocks.minestom.crafting.recipe;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minestom.server.item.ItemStack;
import org.jspecify.annotations.Nullable;
import rocks.minestom.crafting.CraftingGrid;
import rocks.minestom.crafting.Ingredient;

import java.util.List;

public final class ShapelessCraftingRecipe implements CraftingRecipe {
    private final List<Ingredient> requiredIngredients;
    private final ItemStack resultStack;

    public ShapelessCraftingRecipe(List<Ingredient> ingredients, ItemStack resultStack) {
        this.requiredIngredients = List.copyOf(ingredients);
        this.resultStack = resultStack;
    }

    @Override
    public @Nullable CraftingRecipeMatch match(CraftingGrid craftingGrid) {
        var nonEmptySlots = craftingGrid.nonEmptySlots();

        if (nonEmptySlots.isEmpty() || nonEmptySlots.size() != this.requiredIngredients.size()) {
            return null;
        }

        var assignments = new ItemStack[this.requiredIngredients.size()];
        var usage = new Int2IntOpenHashMap();
        usage.defaultReturnValue(0);

        for (var gridSlot : nonEmptySlots) {
            if (!this.assign(gridSlot.item(), assignments, new boolean[assignments.length])) {
                return null;
            }

            usage.addTo(gridSlot.slotIndex(), 1);
        }

        return new CraftingRecipeMatch(this, this.resultStack, usage, craftingGrid);
    }

    private boolean assign(ItemStack item, ItemStack[] assignments, boolean[] visited) {
        for (var index = 0; index < assignments.length; index++) {
            if (visited[index] || !this.requiredIngredients.get(index).matches(item)) {
                continue;
            }

            visited[index] = true;

            if (assignments[index] == null || this.assign(assignments[index], assignments, visited)) {
                assignments[index] = item;
                return true;
            }
        }

        return false;
    }

    public List<Ingredient> ingredients() {
        return this.requiredIngredients;
    }

    public ItemStack result() {
        return this.resultStack;
    }
}
