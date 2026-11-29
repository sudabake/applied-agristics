package io.github.sudabake.appliedagristics.block;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import io.github.sudabake.appliedagristics.registry.StackTags;

import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.logic.CropSources;
import io.github.sudabake.appliedagristics.logic.GrowthClock;
import io.github.sudabake.appliedagristics.logic.Harvests;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.*;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

public final class EarlyPlanter extends MachineEntity {
    private long lastHarvestTick = Long.MIN_VALUE;
    private long failedGeneration = -1;

    public boolean harvestFlash() {
        return level!=null && lastHarvestTick!=Long.MIN_VALUE && level.getGameTime()-lastHarvestTick<6;
    }
    private java.util.List<ItemStack> pending;
    private final GrowthClock clock = new GrowthClock();
    public final FluidTank water = new FluidTank(16000, stack -> stack.getFluid() == Fluids.WATER) {
        @Override protected void onContentsChanged() { setChanged(); }
    };
    public EarlyPlanter(BlockPos pos, BlockState state) { super(Agristics.EARLY_BE.get(), pos, state, 11); }
    @Override protected boolean valid(int slot, ItemStack stack) {
        if (slot == 0) return Harvests.seed(stack, level);
        if (slot != 1) return false;
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem) return true;
        var seed = items.getStackInSlot(0);
        return Boolean.TRUE.equals(CropSources.probe("check soil", CropSources.provider(level, seed), seed,
                () -> CropSources.soil(level, seed, stack)));
    }
    @Override protected void inventoryChanged(int slot) {
        if (slot < 2) failedGeneration = -1;
        if (slot < 2 && clock != null && pending == null) { clock.reset(); lastHarvestTick=Long.MIN_VALUE; }
        if (slot<2 && level!=null && !level.isClientSide()) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag(); var seed=items.getStackInSlot(0);
        if (!seed.isEmpty()) tag.put("displaySeed",StackTags.save(seed.copyWithCount(1), registries));
        var soil=items.getStackInSlot(1); if (!soil.isEmpty()) tag.put("displaySoil",StackTags.save(soil.copyWithCount(1), registries)); return tag;
    }
    @Override public void handleUpdateTag(ValueInput input) {
        items.setStackInSlot(0, input.read("displaySeed", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
        items.setStackInSlot(1, input.read("displaySoil", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
    }
    @Override public java.util.List<ItemStack> breakContents() { var drops=super.breakContents(); if (pending!=null) pending.forEach(s->drops.add(s.copy())); return drops; }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() { return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this); }
    public ResourceHandler<ItemResource> automation(Direction side) {
        if (side == Direction.DOWN) return automationSlots(2, 9, (slot, stack) -> false, slot -> true);
        return automationSlots(0, 2, items::isItemValid, slot -> true);
    }

    public final ResourceHandler<FluidResource> waterPort = new ResourceHandler<>() {
        private final SnapshotJournal<FluidStack> journal = new SnapshotJournal<>() {
            @Override protected FluidStack createSnapshot() { return water.getFluid().copy(); }
            @Override protected void revertToSnapshot(FluidStack snapshot) { water.setFluid(snapshot); }
            @Override protected void onRootCommit(FluidStack previous) { setChanged(); }
        };

        @Override public int size() { return 1; }
        @Override public FluidResource getResource(int slot) { return FluidResource.of(water.getFluidInTank(slot)); }
        @Override public long getAmountAsLong(int slot) { return water.getFluidInTank(slot).getAmount(); }
        @Override public long getCapacityAsLong(int slot, FluidResource resource) { return water.getTankCapacity(slot); }
        @Override public boolean isValid(int slot, FluidResource resource) { return slot == 0 && resource.getFluid() == Fluids.WATER; }
        @Override public int insert(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (amount <= 0 || !isValid(slot, resource)) return 0;
            int added = water.fill(resource.toStack(amount), FluidAction.SIMULATE);
            if (added > 0) {
                journal.updateSnapshots(transaction);
                water.setFluid(resource.toStack(water.getFluidAmount() + added));
            }
            return added;
        }
        @Override public int extract(int slot, FluidResource resource, int amount, TransactionContext transaction) {
            if (slot != 0 || amount <= 0 || resource.isEmpty() || !resource.matches(water.getFluid())) return 0;
            int drained = Math.min(amount, water.getFluidAmount());
            if (drained > 0) {
                journal.updateSnapshots(transaction);
                water.setFluid(resource.toStack(water.getFluidAmount() - drained));
            }
            return drained;
        }
    };
    @Override public void step() {
        var seed = items.getStackInSlot(0); var soil = items.getStackInSlot(1);
        if (!Harvests.seed(seed,level) || soil.isEmpty()) { status = "missing_inputs"; clock.reset(); return; }
        if (failedGeneration == CropSources.generation()) { status = "crop_error"; return; }
        var server = (net.minecraft.server.level.ServerLevel) level;
        String provider = CropSources.provider(level, seed);
        var acceptsSoil = CropSources.probe("check soil", provider, seed, () -> CropSources.soil(level, seed, soil));
        if (acceptsSoil == null) { pauseFailedCrop(); return; }
        if (!acceptsSoil) { status = "wrong_farmland"; clock.reset(); return; }
        var canGrow = CropSources.probe("check growth", provider, seed, () -> Harvests.canGrow(server, worldPosition, seed, soil));
        if (canGrow == null) { pauseFailedCrop(); return; }
        if (!canGrow) { status = "wrong_farmland"; return; }
        var cycle = cycle(seed, soil, provider);
        if (cycle == null) { pauseFailedCrop(); return; }
        boolean wet = water.getFluidAmount() >= Balance.WATER_COST.get();
        int dryTicks = cycle.dry(), wetTicks = cycle.wet();
        clock.advance(20, wet);
        boolean boosted = clock.wetReady(wetTicks, wet) && !clock.dryReady(dryTicks);
        status = wet ? "watered" : "growing";
        if (boosted || clock.dryReady(dryTicks)) {
            if (pending == null) {
                pending = CropSources.probe("harvest", provider, seed, () -> Harvests.harvest(server, worldPosition, seed, soil));
                if (pending == null) { pauseFailedCrop(); return; }
            }
            var trial = new net.neoforged.neoforge.items.ItemStackHandler(9);
            for (int i = 0; i < 9; i++) trial.setStackInSlot(i, items.getStackInSlot(i + 2).copy());
            for (var drop : pending) {
                var rest = drop.copy();
                for (int i = 0; i < 9 && !rest.isEmpty(); i++) rest = trial.insertItem(i, rest, false);
                if (!rest.isEmpty()) { status = "output_full"; setChanged(); return; }
            }
            for (int i = 0; i < 9; i++) items.setStackInSlot(i + 2, trial.getStackInSlot(i));
            if (boosted) water.drain(Balance.WATER_COST.get(), FluidAction.EXECUTE);
            pending = null; clock.reset(); lastHarvestTick=level.getGameTime();
        }
        setChanged();
    }

    private void pauseFailedCrop() {
        failedGeneration = CropSources.generation();
        status = "crop_error";
        setChanged();
    }

    private record Cycle(int dry, int wet) {}

    private Cycle cycle(ItemStack seed, ItemStack soil, String provider) {
        return CropSources.probe("read cycle", provider, seed, () -> {
            int dryTicks = CropSources.ticks(level, worldPosition, seed, soil, Balance.EARLY_TICKS.get());
            if (dryTicks <= 0) throw new IllegalArgumentException("Invalid crop duration");
            int wetTicks = CropSources.find(level,seed) == null ? Balance.WATER_TICKS.get() : Math.max(1, dryTicks / 2);
            return new Cycle(dryTicks, wetTicks);
        });
    }
    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var registries = level.registryAccess();
        if (pending != null) { var list = new net.minecraft.nbt.ListTag(); for (var stack : pending) list.add(StackTags.save(stack, registries)); StackTags.storeList(output, "pending", list); } output.putChild("water", water); output.putInt("dry", clock.dry()); output.putInt("wet", clock.wet());
    }
    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        var registries = input.lookup(); input.readChild("water", water); clock.restore(input.getIntOr("dry", 0), input.getIntOr("wet", 0));
        pending = input.list("pending", CompoundTag.CODEC).isPresent() ? new java.util.ArrayList<>() : null; if (pending != null) for (var value : StackTags.readList(input, "pending")) pending.add(StackTags.read(registries, (CompoundTag)value));
    }
    @Override public CompoundTag snapshot(int page, String search) {
        var tag = super.snapshot(page, search); tag.putInt("water", water.getFluidAmount());
        var seed=items.getStackInSlot(0);
        var cycle = failedGeneration == CropSources.generation() ? null
                : cycle(seed, items.getStackInSlot(1), CropSources.provider(level, seed));
        int dryTicks = cycle == null ? Balance.EARLY_TICKS.get() : cycle.dry();
        int wetTicks = cycle == null ? Balance.WATER_TICKS.get() : cycle.wet();
        long progress = (long) clock.dry() * 1000 / dryTicks;
        if (water.getFluidAmount() >= Balance.WATER_COST.get()) progress = Math.max(progress, (long) clock.wet() * 1000 / wetTicks);
        tag.putInt("baseTicks", dryTicks); tag.putInt("waterTicks", wetTicks);
        var crop = Crops.seed(items.getStackInSlot(0));
        if (crop != null && crop.getCruxBlock() != null) tag.putString("crux", crop.getCruxBlock().getName().getString());
        if (crop != null && items.getStackInSlot(1).getItem() instanceof net.minecraft.world.item.BlockItem ground) {
            tag.putBoolean("mystical", true); tag.putDouble("bonusChance", crop.getSecondaryChance(ground.getBlock()) * 100);
            tag.putDouble("seedChance", io.github.sudabake.appliedagristics.logic.NativeSeedYield.reproduces((net.minecraft.server.level.ServerLevel)level,items.getStackInSlot(0),items.getStackInSlot(1)) ? crop.getSecondaryChance(ground.getBlock()) * 100 : 10);
            tag.putDouble("fertilizerChance", crop == com.blakebr0.mysticalagriculture.lib.ModCrops.INFERIUM ? 0 : com.blakebr0.mysticalagriculture.config.ModConfigs.FERTILIZED_ESSENCE_DROP_CHANCE.get() * 100);
        }
        boolean completed=harvestFlash();
        tag.putBoolean("harvestFlash",completed);
        tag.putInt("progress", completed || pending!=null ? 1000 : (int) Math.min(1000, progress));
        tag.putInt("duration", 1000); return tag;
    }
}
