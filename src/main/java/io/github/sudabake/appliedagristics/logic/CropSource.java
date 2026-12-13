package io.github.sudabake.appliedagristics.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;

/** Only explicit recipes and optional providers implement this; native MA/loot remain in Harvests. */
public interface CropSource {
    /** Stable category for client diagnostics. provider() remains the resolved recipe identifier. */
    default String kind() { return "planting"; }
    default String ruleId() { return provider(); }
    default String provider() { return "native crop"; }
    ItemStack product();
    default List<ItemStack> previewOutputs(ServerLevel level) { return List.of(product()); }
    ItemStack networkSoil();
    BlockState display();
    int ticks();
    default int ticks(net.minecraft.world.level.Level level,BlockPos pos,ItemStack soil) { return ticks(); }
    boolean acceptsSoil(ItemStack soil);
    boolean canGrow(ServerLevel level,BlockPos pos,ItemStack soil);
    boolean reproduces();
    List<ItemStack> harvest(ServerLevel level,BlockPos pos,ItemStack soil);
    default List<ItemStack> harvestNetwork(ServerLevel level,BlockPos pos) { return harvest(level,pos,networkSoil()); }
    default int maximumBatch() { return 64; }
    default boolean fixedOutputs() { return false; }
    /** Explicit loot routes can share learned yields; custom providers retain their callbacks. */
    default net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> cachedLootTable() { return null; }
}
