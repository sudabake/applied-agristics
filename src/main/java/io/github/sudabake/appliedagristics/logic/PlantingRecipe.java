package io.github.sudabake.appliedagristics.logic;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.sudabake.appliedagristics.Agristics;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.resources.Identifier;
import java.util.List;
import java.util.Optional;

/** Pack-controlled cultivation data, separate from machine crafting costs. Outputs are net harvest. */
public record PlantingRecipe(Ingredient seed,Optional<Ingredient> soil,List<ItemStackTemplate> outputTemplates,BlockState displayState,
        boolean useLoot,int ticks,boolean reproduces,Optional<Identifier> lootTable) implements Recipe<SingleRecipeInput> {
    public PlantingRecipe(Ingredient seed,Ingredient soil,List<ItemStack> outputs,BlockState displayState,
                          boolean useLoot,int ticks,boolean reproduces) {
        this(seed,Optional.ofNullable(soil),outputs.stream().map(ItemStackTemplate::fromNonEmptyStack).toList(),displayState,useLoot,ticks,reproduces,Optional.empty());
    }
    public static final MapCodec<PlantingRecipe> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        Ingredient.CODEC.fieldOf("seed").forGetter(PlantingRecipe::seed),
        Ingredient.CODEC.optionalFieldOf("soil").forGetter(PlantingRecipe::soil),
        ItemStackTemplate.CODEC.listOf().fieldOf("outputs").forGetter(PlantingRecipe::outputTemplates),
        BlockState.CODEC.optionalFieldOf("display",Blocks.WHEAT.defaultBlockState()).forGetter(PlantingRecipe::displayState),
        Codec.BOOL.optionalFieldOf("use_loot",false).forGetter(PlantingRecipe::useLoot),
        Codec.intRange(20,1200000).optionalFieldOf("ticks",200).forGetter(PlantingRecipe::ticks),
        Codec.BOOL.optionalFieldOf("reproduces",false).forGetter(PlantingRecipe::reproduces),
        Identifier.CODEC.optionalFieldOf("loot_table").forGetter(PlantingRecipe::lootTable)
    ).apply(i,PlantingRecipe::new));
    public List<ItemStack> outputs() { return outputTemplates.stream().map(ItemStackTemplate::create).toList(); }
    @Override public boolean matches(SingleRecipeInput input,Level level) { return seed.test(input.item()); }
    @Override public ItemStack assemble(SingleRecipeInput input) { return outputTemplates.isEmpty() ? ItemStack.EMPTY : outputTemplates.getFirst().create(); }
    @Override public String group() { return ""; }
    @Override public boolean showNotification() { return false; }
    @Override public PlacementInfo placementInfo() { return PlacementInfo.NOT_PLACEABLE; }
    @Override public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.CRAFTING_MISC; }
    @Override public boolean isSpecial() { return true; }
    @Override public RecipeSerializer<PlantingRecipe> getSerializer() { return Agristics.PLANTING_SERIALIZER.get(); }
    @Override public RecipeType<PlantingRecipe> getType() { return Agristics.PLANTING_TYPE.get(); }
    public static final RecipeSerializer<PlantingRecipe> SERIALIZER =
            new RecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec()));
}
