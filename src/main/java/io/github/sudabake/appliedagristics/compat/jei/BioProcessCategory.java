package io.github.sudabake.appliedagristics.compat.jei;

import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.biology.BioData;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;

/** Native JEI slots, fluid renderer and arrow; no duplicate crafting interface. */
final class BioProcessCategory implements IRecipeCategory<AgristicsJei.Process> {
    private final RecipeType<AgristicsJei.Process> type;
    private final IDrawable icon, arrow;
    BioProcessCategory(IGuiHelper gui, RecipeType<AgristicsJei.Process> type) {
        this.type = type;
        icon = gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(type == AgristicsJei.SAMPLING ? Agristics.SAMPLER.get() : Agristics.ME_BIO.get().asItem()));
        arrow = gui.createAnimatedRecipeArrow(80);
    }
    @Override public RecipeType<AgristicsJei.Process> getRecipeType() { return type; }
    @Override public Component getTitle() { return Component.translatable("jei.appliedagristics." + type.getUid().getPath()); }
    @Override public int getWidth() { return 166; }
    @Override public int getHeight() { return 94; }
    @Override public IDrawable getIcon() { return icon; }
    @Override public void setRecipe(IRecipeLayoutBuilder builder, AgristicsJei.Process recipe, IFocusGroup focuses) {
        var id = recipe.entity();
        if (type == AgristicsJei.SAMPLING) {
            builder.addSlot(RecipeIngredientRole.INPUT, 10, 25).setStandardSlotBackground().addItemStack(new ItemStack(Agristics.SAMPLER.get()));
            var egg = SpawnEggItem.byId(BuiltInRegistries.ENTITY_TYPE.getValue(id));
            if (egg.isPresent()) builder.addSlot(RecipeIngredientRole.INPUT, 40, 25).setStandardSlotBackground().addItemStack(new ItemStack(egg.orElseThrow()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.appliedagristics.mob_reference")));
            builder.addSlot(RecipeIngredientRole.OUTPUT, 128, 25).setStandardSlotBackground().addItemStack(BioData.withIdentity(Agristics.SAMPLER.get(), id));
        } else if (type == AgristicsJei.CULTURE) {
            builder.addSlot(RecipeIngredientRole.INPUT, 4, 25).setStandardSlotBackground().addItemStack(BioData.withIdentity(Agristics.SAMPLER.get(), id));
            builder.addSlot(RecipeIngredientRole.INPUT, 25, 25).setStandardSlotBackground().addItemStack(new ItemStack(Agristics.NUTRIENT.get()));
            builder.addSlot(RecipeIngredientRole.INPUT, 46, 25).setStandardSlotBackground().addItemStack(new ItemStack(Agristics.EMPTY_BIO_SEED.get()));
            builder.addSlot(RecipeIngredientRole.OUTPUT, 128, 25).setStandardSlotBackground().addItemStack(BioData.withIdentity(Agristics.BIO_SEED.get(), id));
        } else {
            builder.addSlot(RecipeIngredientRole.INPUT, 32, 25).setStandardSlotBackground().addItemStack(BioData.withIdentity(Agristics.BIO_SEED.get(), id));
            builder.addSlot(RecipeIngredientRole.OUTPUT, 128, 25).setStandardSlotBackground().addItemStack(BioData.withIdentity(Agristics.BIO_ESSENCE.get(), id));
        }
    }
    @Override public void draw(AgristicsJei.Process recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.text(font, font.plainSubstrByWidth(BuiltInRegistries.ENTITY_TYPE.getValue(recipe.entity()).getDescription().getString(), 164), 1, 3, 0xFF404040, false);
        arrow.draw(graphics,94,25);
        if (type == AgristicsJei.CULTURE) {
            int ticks = Balance.ME_BIO_TICKS.get();
            graphics.text(font, Component.translatable("jei.appliedagristics.culture_duration", String.format(java.util.Locale.ROOT,"%.1f",ticks / 20.0)), 1, 52, 0xFF404040, false);
            graphics.text(font, Component.translatable("jei.appliedagristics.single_use"), 1, 68, 0xFF404040, false);
        } else {
            graphics.text(font, Component.translatable("jei.appliedagristics." + ("sampling_help")), 1, 52, 0xFF404040, false);
        }
    }
}
