package io.github.sudabake.appliedagristics.logic;

import io.github.sudabake.appliedagristics.Agristics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

/** Preserve the shaped recipe while preventing upgrades of machines with stored contents. */
public record EmptyMachineRecipe(ShapedRecipe shape) implements CraftingRecipe {
    public static final RecipeSerializer<EmptyMachineRecipe> SERIALIZER = new RecipeSerializer<>(
            ShapedRecipe.MAP_CODEC.xmap(EmptyMachineRecipe::new, EmptyMachineRecipe::shape),
            ShapedRecipe.STREAM_CODEC.map(EmptyMachineRecipe::new, EmptyMachineRecipe::shape));

    @Override public boolean matches(CraftingInput input, Level level) {
        if (!shape.matches(input, level)) return false;
        for (var stack : input.items()) {
            if (!stack.is(Agristics.EARLY.get().asItem()) && !stack.is(Agristics.INPUT_PORT.get().asItem())) continue;
            var data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
            if (data == null) continue;
            var tag = data.copyTagWithoutId();
            if (!tag.getCompoundOrEmpty("inventory").getListOrEmpty("Items").isEmpty()
                    || !tag.getListOrEmpty("pending").isEmpty()
                    || !tag.getCompoundOrEmpty("water").read("Fluid", FluidStack.OPTIONAL_CODEC).orElse(FluidStack.EMPTY).isEmpty())
                return false;
        }
        return true;
    }

    @Override public ItemStack assemble(CraftingInput input) { return shape.assemble(input); }
    @Override public boolean showNotification() { return shape.showNotification(); }
    @Override public String group() { return shape.group(); }
    @Override public CraftingBookCategory category() { return shape.category(); }
    @Override public PlacementInfo placementInfo() { return shape.placementInfo(); }
    @Override public java.util.List<net.minecraft.world.item.crafting.display.RecipeDisplay> display() { return shape.display(); }
    @Override public RecipeSerializer<EmptyMachineRecipe> getSerializer() { return Agristics.EMPTY_MACHINE_RECIPE.get(); }
}
