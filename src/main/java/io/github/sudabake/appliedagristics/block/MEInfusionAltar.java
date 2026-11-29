package io.github.sudabake.appliedagristics.block;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;

import io.github.sudabake.appliedagristics.registry.StackTags;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.blakebr0.mysticalagriculture.init.ModRecipeTypes;
import com.blakebr0.mysticalagriculture.tileentity.InfusionPedestalTileEntity;
import io.github.sudabake.appliedagristics.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import java.util.*;

/** Replacement center for the ordinary MA infusion altar: eight real external pedestals. */
public final class MEInfusionAltar extends AEProcessingMachine {
    // The public MA altar layout: cardinal distance 3; diagonals distance 2.
    private static final int[][] OFFSETS={{3,0},{0,3},{-3,0},{0,-3},{2,2},{2,-2},{-2,2},{-2,-2}};
    private int progress;
    private Identifier recipeId;
    private List<ItemStack> workInput=List.of();
    private com.blakebr0.mysticalagriculture.tileentity.InfusionAltarTileEntity visualView;

    public MEInfusionAltar(BlockPos pos,BlockState state) { super(Agristics.INFUSION_BE.get(),pos,state,6,1,2); }
    @Override protected boolean valid(int slot,ItemStack stack) { return slot==0 || slot>=2 && stack.is(appeng.core.definitions.AEItems.SPEED_CARD.asItem()); }
    @Override protected int slotLimit(int slot) { return slot==0 || slot>=2 ? 1 : 64; }
    @Override protected void inventoryChanged(int slot) {
        if (slot==0) reset();
        if (slot==1 && items.getStackInSlot(1).isEmpty()) craftingDelivery=false;
        if (slot<2 && level!=null && !level.isClientSide()) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    public com.blakebr0.mysticalagriculture.tileentity.InfusionAltarTileEntity visualView() {
        if (visualView==null) visualView=new com.blakebr0.mysticalagriculture.tileentity.InfusionAltarTileEntity(worldPosition,com.blakebr0.mysticalagriculture.init.ModBlocks.INFUSION_ALTAR.get().defaultBlockState());
        visualView.setLevel(level);
        visualView.getInventory().getStacks().set(0,items.getStackInSlot(0));
        visualView.getInventory().getStacks().set(1,items.getStackInSlot(1));
        return visualView;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag(); tag.put("center",StackTags.saveOptional(items.getStackInSlot(0), registries)); tag.put("result",StackTags.saveOptional(items.getStackInSlot(1), registries)); return tag;
    }
    @Override public void handleUpdateTag(ValueInput input) {
        items.setStackInSlot(0, input.read("center", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
        items.setStackInSlot(1, input.read("result", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() { return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this); }
    private void reset() { progress=0; recipeId=null; workInput=List.of(); }
    public List<BlockPos> pedestalPositions() { return Arrays.stream(OFFSETS).map(o -> worldPosition.offset(o[0],0,o[1])).toList(); }
    @Override public void step() {
        deliverOutput();
        if (!items.getStackInSlot(1).isEmpty()) { status="output_full"; return; }
        if (!getMainNode().isActive()) { status="offline"; return; }
        if (items.getStackInSlot(0).isEmpty()) { reset(); status="missing_inputs"; return; }
        var pedestals=new ArrayList<InfusionPedestalTileEntity>();
        var inputItems=new ArrayList<ItemStack>(); inputItems.add(items.getStackInSlot(0).copy());
        for (var pos:pedestalPositions()) {
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof InfusionPedestalTileEntity pedestal)) {
                reset(); status="missing_infusion_pedestals"; return;
            }
            pedestals.add(pedestal); inputItems.add(pedestal.getInventory().getStacks().get(0).copy());
        }
        var positioned=CraftingInput.ofPositioned(3,3,inputItems);var input=positioned.input();
        var holder=((net.minecraft.server.level.ServerLevel) level).getServer().getRecipeManager().getRecipeFor(ModRecipeTypes.INFUSION.get(),input,level).orElse(null);
        if (holder==null) { reset(); status="missing_inputs"; return; }
        boolean same=holder.id().identifier().equals(recipeId) && workInput.size()==inputItems.size();
        if (same) for (int i=0;i<inputItems.size();i++) if (!ItemStack.matches(inputItems.get(i),workInput.get(i))) { same=false; break; }
        if (!same) { progress=0; recipeId=holder.id().identifier(); workInput=inputItems.stream().map(ItemStack::copy).toList(); }
        status="infusing"; progress=Math.min(Balance.ALTAR_TICKS.get(),progress+speed()); setChanged();
        if (progress<Balance.ALTAR_TICKS.get()) {
            for (var pedestal:pedestals) InfusionEffects.converge((net.minecraft.server.level.ServerLevel)level,worldPosition,pedestal.getBlockPos(),pedestal.getInventory().getStacks().get(0));
            return;
        }
        // Calculate every result before mutating the real pedestal inventories.
        var recipe=holder.value(); var output=recipe.assemble(input); var compactRemaining=recipe.getRemainingItems(input);
        if (output.isEmpty() || compactRemaining.size()!=input.size()) { reset(); status="missing_inputs"; return; }
        // CraftingInput trims empty rows/columns. Map remainders back to the nine
        // physical slots so short recipes do not fail or move returned containers.
        var remaining=NonNullList.withSize(9,ItemStack.EMPTY);
        for(int i=0;i<compactRemaining.size();i++)
            remaining.set((i/input.width()+positioned.top())*3+i%input.width()+positioned.left(),compactRemaining.get(i));
        if (output.getCount()>output.getMaxStackSize()) { status="output_full"; return; }
        if (remaining.getFirst().getCount()>1) { status="output_full"; return; }
        for (int i=0;i<8;i++) {
            var rest=remaining.get(i+1);
            if (rest.getCount()>pedestals.get(i).getInventory().getSlotLimit(0)) { status="output_full"; return; }
        }
        for (int i=0;i<8;i++) {
            setPedestalStack(pedestals.get(i), remaining.get(i + 1));
            InfusionEffects.finishPedestal((net.minecraft.server.level.ServerLevel)level,pedestals.get(i).getBlockPos());
        }
        items.setStackInSlot(0,remaining.getFirst().copy()); items.setStackInSlot(1,output.copy()); reset(); setChanged();
        InfusionEffects.finishCenter((net.minecraft.server.level.ServerLevel)level,worldPosition);
    }
    @Override public boolean acceptsPlans() {
        if (level==null || !getMainNode().isActive() || !items.getStackInSlot(0).isEmpty() || !items.getStackInSlot(1).isEmpty()) return false;
        for (var pos:pedestalPositions()) if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof InfusionPedestalTileEntity pedestal) || !pedestal.getInventory().getStacks().get(0).isEmpty()) return false;
        return true;
    }
    @Override public boolean pushPattern(appeng.api.crafting.IPatternDetails pattern,appeng.api.stacks.KeyCounter[] inputs,Direction side) {
        if (!acceptsPlans() || pattern==null || pattern.getOutputs().size()!=1) return false;
        var pool=new LinkedHashMap<AEItemKey,Long>(); long total=0;
        for (var counter:inputs) for (var entry:counter) {
            if (!(entry.getKey() instanceof AEItemKey key) || entry.getLongValue()<=0 || entry.getLongValue()>9) return false;
            total+=entry.getLongValue(); if (total>9) return false; pool.merge(key,entry.getLongValue(),Long::sum);
        }
        for (var holder:((net.minecraft.server.level.ServerLevel) level).getServer().getRecipeManager().recipeMap().byType(ModRecipeTypes.INFUSION.get())) {
            var recipe=holder.value(); var requested=pattern.getPrimaryOutput();
            if (!(requested.what() instanceof AEItemKey key) || recipe.getPedestalIngredients().size()>8) continue;
            for (var center:List.copyOf(pool.keySet())) {
                if (!recipe.getAltarIngredient().test(center.toStack(1))) continue;
                var remaining=new LinkedHashMap<>(pool); remaining.put(center,remaining.get(center)-1);
                var arranged=new ArrayList<ItemStack>(Collections.nCopies(8,ItemStack.EMPTY));
                if (!arrange(recipe.getPedestalIngredients(),0,remaining,arranged) || remaining.values().stream().anyMatch(n->n!=0)) continue;
                var all=new ArrayList<ItemStack>(); all.add(center.toStack(1)); all.addAll(arranged);
                if (!recipe.matches(CraftingInput.of(3,3,all),level)) continue;
                var actual=recipe.assemble(CraftingInput.of(3,3,all));
                if (!key.matches(actual) || actual.getCount()!=requested.amount()) continue;
                // Publish all nine physical slots only after a complete recipe match. Failed pushes mutate nothing.
                for (int i=0;i<8;i++) setPedestalStack((InfusionPedestalTileEntity) level.getBlockEntity(pedestalPositions().get(i)), arranged.get(i));
                items.setStackInSlot(0,center.toStack(1)); craftingDelivery=true; setChanged(); return true;
            }
        }
        return false;
    }
    private static boolean arrange(List<net.minecraft.world.item.crafting.Ingredient> ingredients,int index,Map<AEItemKey,Long> pool,List<ItemStack> result) {
        if (index==ingredients.size()) return true;
        var ingredient=ingredients.get(index);
        if (ingredient.isEmpty()) { result.set(index,ItemStack.EMPTY); return arrange(ingredients,index+1,pool,result); }
        for (var key:pool.keySet()) if (pool.get(key)>0 && ingredient.test(key.toStack(1))) {
            pool.put(key,pool.get(key)-1); result.set(index,key.toStack(1));
            if (arrange(ingredients,index+1,pool,result)) return true;
            pool.put(key,pool.get(key)+1);
        }
        result.set(index,ItemStack.EMPTY); return false;
    }
    private static void setPedestalStack(InfusionPedestalTileEntity pedestal, ItemStack stack) {
        pedestal.getInventory().set(0, net.neoforged.neoforge.transfer.item.ItemResource.of(stack), stack.getCount());
    }

    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var registries = level.registryAccess(); output.putInt("progress",progress);
        if (recipeId!=null) output.putString("recipe",recipeId.toString());
        var saved=new net.minecraft.nbt.ListTag(); for (var stack:workInput) saved.add(StackTags.saveOptional(stack, registries)); StackTags.storeList(output, "workInput", saved);
    }
    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        var registries = input.lookup(); progress=Math.max(0,input.getIntOr("progress", 0)); recipeId=Identifier.tryParse(input.getStringOr("recipe", ""));
        var saved=new ArrayList<ItemStack>(); for (var raw:StackTags.readList(input, "workInput")) saved.add(StackTags.read(registries,(CompoundTag)raw)); workInput=List.copyOf(saved);
    }
    @Override public CompoundTag snapshot(int page,String search) {
        var tag=super.snapshot(page,search); tag.putInt("progress",progress); tag.putInt("duration",Balance.ALTAR_TICKS.get());
        return tag;
    }
}
