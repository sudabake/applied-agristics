package io.github.sudabake.appliedagristics.testing;

import java.lang.reflect.Field;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

final class TestSupport {
    private TestSupport() {}

    static ValueInput input(CompoundTag tag, HolderLookup.Provider registries) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
    }

    static ResourceKey<Recipe<?>> recipeKey(Identifier id) { return ResourceKey.create(Registries.RECIPE, id); }

    static void replaceRecipes(RecipeManager manager, Iterable<RecipeHolder<?>> recipes) {
        try {
            Field field = RecipeManager.class.getDeclaredField("recipes");
            field.setAccessible(true);
            field.set(manager, RecipeMap.create(recipes));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to replace isolated test recipes", exception);
        }
    }

    static ItemStack stack(ResourceHandler<ItemResource> handler, int slot) {
        return handler.getResource(slot).toStack(handler.getAmountAsInt(slot));
    }

    static ItemStack extract(ResourceHandler<ItemResource> handler, int slot, int amount, boolean simulate) {
        var resource = handler.getResource(slot);
        if (resource.isEmpty()) return ItemStack.EMPTY;
        try (var transaction = Transaction.openRoot()) {
            int extracted = handler.extract(slot, resource, amount, transaction);
            if (!simulate) transaction.commit();
            return resource.toStack(extracted);
        }
    }

    static ItemStack insert(ResourceHandler<ItemResource> handler, int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        try (var transaction = Transaction.openRoot()) {
            int inserted = handler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);
            if (!simulate) transaction.commit();
            return stack.copyWithCount(stack.getCount() - inserted);
        }
    }

    static <T extends net.minecraft.world.level.saveddata.SavedData> net.minecraft.world.level.saveddata.SavedDataType<T> savedType(Class<T> owner) {
        try {
            var type = owner.getDeclaredField("TYPE");
            type.setAccessible(true);
            return (net.minecraft.world.level.saveddata.SavedDataType<T>) type.get(null);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Missing test data codec", exception);
        }
    }

    static <T extends net.minecraft.world.level.saveddata.SavedData> CompoundTag encode(Class<T> owner, net.minecraft.server.level.ServerLevel level, T data) {
        return (CompoundTag) savedType(owner).codecFactory().create(level)
                .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, data).getOrThrow();
    }

    static <T extends net.minecraft.world.level.saveddata.SavedData> T decode(Class<T> owner, net.minecraft.server.level.ServerLevel level, CompoundTag data) {
        return savedType(owner).codecFactory().create(level).parse(net.minecraft.nbt.NbtOps.INSTANCE, data).getOrThrow();
    }

    static void setPedestal(com.blakebr0.cucumber.inventory.CItemStacksHandler inventory, int slot, ItemStack stack) {
        inventory.set(slot, ItemResource.of(stack), stack.getCount());
    }

    static ItemStack infusionResult(com.blakebr0.mysticalagriculture.api.crafting.IInfusionRecipe recipe) {
        var stacks = new java.util.ArrayList<ItemStack>();
        stacks.add(recipe.getAltarIngredient().items().findFirst().map(ItemStack::new).orElseThrow());
        for (var ingredient : recipe.getPedestalIngredients())
            stacks.add(ingredient.items().findFirst().map(ItemStack::new).orElse(ItemStack.EMPTY));
        while (stacks.size() < 9) stacks.add(ItemStack.EMPTY);
        return recipe.assemble(net.minecraft.world.item.crafting.CraftingInput.of(3, 3, stacks));
    }

    static java.util.List<java.util.Optional<net.minecraft.world.item.crafting.Ingredient>> ingredients(net.minecraft.world.item.crafting.CraftingRecipe recipe) {
        if (recipe instanceof io.github.sudabake.appliedagristics.logic.EmptyMachineRecipe upgrade) recipe = upgrade.shape();
        if (recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped) return shaped.pattern.ingredients();
        return recipe.placementInfo().ingredients().stream().map(java.util.Optional::of).toList();
    }

}
