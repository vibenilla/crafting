package rocks.minestom.crafting.recipe;

import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.recipe.Ingredient;
import net.minestom.server.recipe.Recipe;
import net.minestom.server.recipe.RecipeBookCategory;
import net.minestom.server.recipe.display.RecipeDisplay;
import net.minestom.server.recipe.display.SlotDisplay;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public record BookRecipe(Key id, CraftingRecipe recipe, RecipeBookCategory recipeBookCategory, @Nullable String recipeBookGroup,
                         boolean notifyPlayer, List<RecipeDisplay> displays, List<Set<Material>> materials) implements Recipe {
    private static final SlotDisplay STATION = new SlotDisplay.Item(Material.CRAFTING_TABLE);

    public static @Nullable BookRecipe create(Key id, CraftingRecipe recipe, RecipeBookCategory category, @Nullable String group, boolean notifyPlayer) {
        var displays = new ArrayList<RecipeDisplay>();
        var materials = new ArrayList<Set<Material>>();

        switch (recipe) {
            case ShapedCraftingRecipe shaped -> {
                var slots = new ArrayList<SlotDisplay>();

                for (var ingredient : shaped.pattern()) {
                    if (ingredient == null) {
                        slots.add(SlotDisplay.Empty.INSTANCE);
                    } else {
                        materials.add(ingredient.getMaterials());
                        slots.add(display(ingredient.getMaterials()));
                    }
                }

                displays.add(new RecipeDisplay.CraftingShaped(shaped.width(), shaped.height(), slots, new SlotDisplay.ItemStack(shaped.result()), STATION));
            }
            case ShapelessCraftingRecipe shapeless -> {
                shapeless.ingredients().forEach(ingredient -> materials.add(ingredient.getMaterials()));
                displays.add(new RecipeDisplay.CraftingShapeless(materials.stream().map(BookRecipe::display).toList(),
                    new SlotDisplay.ItemStack(shapeless.result()), STATION));
            }
            case ArmorDyeCraftingRecipe dye -> {
                materials.add(dye.target().getMaterials());
                materials.add(dye.dye().getMaterials());
                var target = display(materials.getFirst());
                var color = new SlotDisplay.OnlyWithComponent(display(materials.getLast()), DataComponents.DYE);
                displays.add(new RecipeDisplay.CraftingShapeless(List.of(target, color), new SlotDisplay.Dyed(color, target), STATION));
            }
            case TippedArrowCraftingRecipe imbue -> {
                materials.addAll(Collections.nCopies(9, imbue.material().getMaterials()));
                materials.set(4, imbue.source().getMaterials());
                var slots = new ArrayList<>(Collections.nCopies(9, display(materials.getFirst())));
                slots.set(4, new SlotDisplay.WithAnyPotion(display(materials.get(4))));
                displays.add(new RecipeDisplay.CraftingShaped(3, 3, slots, new SlotDisplay.WithAnyPotion(new SlotDisplay.ItemStack(imbue.result().create())), STATION));
            }
            case TransmuteCraftingRecipe transmute -> {
                materials.add(transmute.input().getMaterials());
                materials.addAll(Collections.nCopies(transmute.maximum(), transmute.material().getMaterials()));
                var slots = new ArrayList<SlotDisplay>();
                slots.add(display(materials.getFirst()));
                var catalyst = display(materials.getLast());

                for (var count = transmute.minimum(); count <= transmute.maximum(); count++) {
                    slots.add(catalyst);
                    var template = transmute.result();
                    var amount = template.count() + (transmute.addMaterialCount() ? count : 0);
                    var targets = template.material() == null ? materials.getFirst() : Set.of(template.material());
                    var outputs = targets.stream().<SlotDisplay>map(material -> new SlotDisplay.ItemStack(ItemStack.of(material, amount, template.components()))).toList();
                    var output = template.material() == null ? new SlotDisplay.Composite(outputs) : outputs.getFirst();
                    displays.add(new RecipeDisplay.CraftingShapeless(List.copyOf(slots), output, STATION));
                }
            }
            default -> {
                return null;
            }
        }

        return new BookRecipe(id, recipe, category, group, notifyPlayer, List.copyOf(displays), List.copyOf(materials));
    }

    @Override
    public List<RecipeDisplay> createRecipeDisplays() {
        return this.displays;
    }

    @Override
    public List<Ingredient> craftingRequirements() {
        return this.materials.stream().map(items -> new Ingredient(List.copyOf(items))).toList();
    }

    private static SlotDisplay display(Set<Material> materials) {
        var slots = materials.stream().<SlotDisplay>map(SlotDisplay.Item::new).toList();
        return slots.size() == 1 ? slots.getFirst() : new SlotDisplay.Composite(slots);
    }
}
