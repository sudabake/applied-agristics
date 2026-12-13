package io.github.sudabake.appliedagristics.block;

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
    // The water payment belongs to the rolled batch, not to the next seed or
    // the next world's config. It stays in the tank until the output commits.
    private int pendingWater;
    private final GrowthClock clock = new GrowthClock();
    public final FluidTank water = new FluidTank(16000, stack -> stack.getFluid() == Fluids.WATER) {
        @Override protected void onContentsChanged() { setChanged(); }
        @Override public net.neoforged.neoforge.fluids.FluidStack drain(int amount, FluidAction action) {
            int available = getFluidAmount() - Math.max(0, pendingWater);
            return available <= 0 || amount <= 0 ? net.neoforged.neoforge.fluids.FluidStack.EMPTY
                    : super.drain(Math.min(amount, available), action);
        }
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
        if (slot<2 && level!=null && !level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag(); var seed=items.getStackInSlot(0);
        if (!seed.isEmpty()) tag.put("displaySeed",seed.copyWithCount(1).save(registries));
        var soil=items.getStackInSlot(1); if (!soil.isEmpty()) tag.put("displaySoil",soil.copyWithCount(1).save(registries)); return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries) { items.setStackInSlot(0,ItemStack.parseOptional(registries,tag.getCompound("displaySeed"))); items.setStackInSlot(1,ItemStack.parseOptional(registries,tag.getCompound("displaySoil"))); }
    @Override public java.util.List<ItemStack> breakContents() { var drops=super.breakContents(); if (pending!=null) pending.forEach(s->drops.add(s.copy())); return drops; }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() { return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries) { handleUpdateTag(packet.getTag(),registries); }
    public IItemHandler automation(Direction side) {
        return new RangedWrapper(items, side == Direction.DOWN ? 2 : 0, side == Direction.DOWN ? 11 : 2);
    }
    @Override public void step() {
        if (pending != null) {
            if (pendingWater < 0) restoreLegacyReservation();
            flushPending();
            return;
        }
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
            pending = CropSources.probe("harvest", provider, seed, () -> Harvests.harvest(server, worldPosition, seed, soil));
            if (pending == null) { pauseFailedCrop(); return; }
            pendingWater = boosted ? Balance.WATER_COST.get() : 0;
            clock.reset();
            flushPending();
        }
        setChanged();
    }

    private void restoreLegacyReservation() {
        // Older saves only persisted the clocks. Never block a completed
        // harvest on an absent seed, missing provider or already drained tank.
        pendingWater = 0;
        var seed = items.getStackInSlot(0);
        var soil = items.getStackInSlot(1);
        int cost = Balance.WATER_COST.get();
        if (!seed.isEmpty() && !soil.isEmpty() && water.getFluidAmount() >= cost) {
            var cycle = cycle(seed, soil, "legacy batch");
            if (cycle != null && clock.wetReady(cycle.wet(), true) && !clock.dryReady(cycle.dry()))
                pendingWater = cost;
        }
        clock.reset();
        setChanged();
    }

    private void flushPending() {
        var trial = new ItemStackHandler(9);
        for (int i = 0; i < 9; i++) trial.setStackInSlot(i, items.getStackInSlot(i + 2).copy());
        for (var drop : pending) {
            var rest = drop.copy();
            for (int i = 0; i < 9 && !rest.isEmpty(); i++) rest = trial.insertItem(i, rest, false);
            if (!rest.isEmpty()) { status = "output_full"; return; }
        }
        int cost = pendingWater;
        pendingWater = 0;
        if (cost > 0) water.drain(cost, FluidAction.EXECUTE);
        for (int i = 0; i < 9; i++) items.setStackInSlot(i + 2, trial.getStackInSlot(i));
        pending = null;
        lastHarvestTick = level.getGameTime();
        status = cost > 0 ? "watered" : "growing";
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
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (pending != null) { var list = new net.minecraft.nbt.ListTag(); for (var stack : pending) list.add(stack.save(registries)); tag.put("pending", list); tag.putInt("pendingWater", pendingWater); } tag.put("water", water.writeToNBT(registries, new CompoundTag())); tag.putInt("dry", clock.dry()); tag.putInt("wet", clock.wet());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); water.readFromNBT(registries, tag.getCompound("water")); clock.restore(tag.getInt("dry"), tag.getInt("wet"));
        pendingWater = !tag.contains("pending") ? 0 : !tag.contains("pendingWater") ? -1
                : Math.clamp(tag.getInt("pendingWater"), -1, water.getFluidAmount());
        pending = tag.contains("pending") ? new java.util.ArrayList<>() : null; if (pending != null) for (var value : tag.getList("pending", 10)) pending.add(ItemStack.parseOptional(registries, (CompoundTag)value));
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
        var crop = Crops.seed(seed);
        if (crop != null) CropSources.probe("preview", "mysticalagriculture", seed, () -> {
            var crux = crop.getCruxBlock();
            if (crux != null) tag.putString("crux", crux.getName().getString());
            var soil = items.getStackInSlot(1);
            if (soil.getItem() instanceof net.minecraft.world.item.BlockItem ground
                    && level instanceof net.minecraft.server.level.ServerLevel server) {
                double bonus = crop.getSecondaryChance(ground.getBlock()) * 100;
                double chance = io.github.sudabake.appliedagristics.logic.NativeSeedYield.reproduces(server, seed, soil)
                        ? bonus : Balance.FALLBACK_SEED_CHANCE.get() * 100;
                double fertilizer = crop == com.blakebr0.mysticalagriculture.lib.ModCrops.INFERIUM ? 0
                        : com.blakebr0.mysticalagriculture.config.ModConfigs.FERTILIZED_ESSENCE_DROP_CHANCE.get() * 100;
                tag.putBoolean("mystical", true);
                tag.putDouble("bonusChance", bonus);
                tag.putDouble("seedChance", chance);
                tag.putDouble("fertilizerChance", fertilizer);
            }
            return true;
        });
        boolean completed=harvestFlash();
        tag.putBoolean("harvestFlash",completed);
        tag.putInt("progress", completed || pending!=null ? 1000 : (int) Math.min(1000, progress));
        tag.putInt("duration", 1000); return tag;
    }
}
