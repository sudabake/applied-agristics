package io.github.sudabake.appliedagristics.logic;

import appeng.api.stacks.AEItemKey;
import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.biology.BioData;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import java.util.*;
import java.util.function.Supplier;

/** Explicit pack recipe, biological/MA, optional Botany Pots, built-in data, native loot. */
@EventBusSubscriber(modid=Agristics.ID)
public final class CropSources {
    private static final int CACHE_LIMIT = 4096;
    private static final Map<RecipeManager,Lookup> CACHE = new WeakHashMap<>();
    private static final Set<String> WARNED = new HashSet<>();
    private static volatile long generation;

    private static final class Lookup {
        final List<net.minecraft.world.item.crafting.RecipeHolder<PlantingRecipe>> declared;
        final LinkedHashMap<AEItemKey,Optional<CropSource>> resolved = new LinkedHashMap<>(16, .75f, true);

        Lookup(RecipeManager manager) {
            declared = manager.recipeMap().byType(Agristics.PLANTING_TYPE.get()).stream()
                    .sorted(Comparator.comparing(holder -> holder.id().identifier().toString())).toList();
        }
    }

    public static long generation() { return generation; }

    public static void invalidate() {
        PlantingCatalog.invalidate();
        ImportedPlanting.invalidate();
        synchronized (CACHE) { CACHE.clear(); }
        synchronized (WARNED) { WARNED.clear(); }
        NativeSeedYield.invalidate();
        Cultivations.invalidate();
        generation++;
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGH) public static void reload(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            invalidate();
            HarvestEstimateCache.invalidate();
        }
    }
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) { invalidate(); }
    public static CropSource find(Level level,ItemStack seed) {
        if (!(level instanceof ServerLevel serverLevel) || seed.isEmpty()) return null;
        synchronized (CACHE) {
            var lookup = CACHE.computeIfAbsent(serverLevel.recipeAccess(), Lookup::new);
            var resolved = lookup.resolved.computeIfAbsent(AEItemKey.of(seed), key ->
                    Optional.ofNullable(resolve(level, seed.copyWithCount(1), lookup)));
            if (lookup.resolved.size() > CACHE_LIMIT) lookup.resolved.pollFirstEntry();
            return resolved.orElse(null);
        }
    }

    public static <T> T probe(String stage, String provider, ItemStack seed, Supplier<T> lookup) {
        try {
            return lookup.get();
        } catch (RuntimeException | LinkageError error) {
            reportFailure(stage, provider, seed, error);
            return null;
        }
    }

    public static void reportFailure(String stage, String provider, ItemStack seed, Throwable error) {
        var item = seed.isEmpty() ? "-" : BuiltInRegistries.ITEM.getKey(seed.getItem()).toString();
        synchronized (WARNED) {
            if (WARNED.size() >= 128 || !WARNED.add(stage + "/" + provider + "/" + item)) return;
        }
        LogUtils.getLogger().warn("Applied Agristics could not {} crop {} via {}", stage, item, provider, error);
    }

    private static CropSource resolve(Level level, ItemStack seed, Lookup lookup) {
        Declared nativeDefault=null;
        for (var holder : lookup.declared) {
            var recipe=holder.value();
            var declared = probe("resolve", holder.id().identifier().toString(), seed, () -> {
                if (!recipe.seed().test(seed)) return null;
                var source = new Declared(holder.id().identifier(), recipe, seed);
                if (recipe.outputs().isEmpty() || recipe.outputs().stream().anyMatch(ItemStack::isEmpty))
                    throw new IllegalArgumentException("No valid declared output");
                if (recipe.useLoot() && recipe.lootTable().isEmpty() && source.networkSoil().isEmpty())
                    throw new IllegalArgumentException("use_loot requires a block in its soil ingredient");
                if (level instanceof ServerLevel server && recipe.lootTable().isPresent()) {
                    var table = source.cachedLootTable();
                    if (server.getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE).get(table).isEmpty())
                        throw new IllegalArgumentException("Missing loot table " + table.identifier());
                }
                return source;
            });
            if (declared == null) continue;
            if (holder.id().identifier().getNamespace().equals(Agristics.ID) && holder.id().identifier().getPath().startsWith("native/"))
                nativeDefault=declared;
            else return declared;
        }
        if (BioData.seed(seed) || Crops.seed(seed)!=null) return null;
        // Built-in tree tables define the shared tree balance even when a broad provider is present.
        if (nativeDefault!=null && nativeDefault.recipe().lootTable().isPresent()) return nativeDefault;
        var tree=probe("resolve", "native tree", seed, () -> NativeTrees.find(level,seed));
        if(tree!=null) return tree;
        if(nativeDefault!=null) return nativeDefault;
        // Standard native crops keep their real block loot. Other machine recipes fill missing plants.
        if (BuiltInRegistries.ITEM.getKey(seed.getItem()).getNamespace().equals("minecraft")) {
            if (level instanceof ServerLevel server) {
                if (!Cultivations.nativeProduct(seed, server).isEmpty()) return null;
            } else if (probe("resolve", "native crop", seed, () -> Harvests.mature(seed)) != null) {
                return null;
            }
        }
        return probe("resolve", "imported planting", seed, () -> ImportedPlanting.find(level,seed));
    }
    public static BlockState display(Level level,ItemStack seed) {
        var source=find(level,seed);
        if(source!=null) return source.display();
        if(seed.getItem() instanceof BlockItem item && item.getBlock() instanceof SaplingBlock) return item.getBlock().defaultBlockState();
        return probe("display", "native crop", seed, () -> Harvests.mature(seed));
    }
    public static String provider(Level level, ItemStack seed) {
        var source = find(level, seed);
        return source == null ? "native crop" : source.provider();
    }
    public static boolean soil(Level level,ItemStack seed,ItemStack soil) { var source=find(level,seed); return source==null ? Crops.farmland(soil) : source.acceptsSoil(soil); }
    public static int ticks(Level level,ItemStack seed,int fallback) { var source=find(level,seed); return source==null ? fallback : source.ticks(); }
    public static int ticks(Level level,BlockPos pos,ItemStack seed,ItemStack soil,int fallback) { var source=find(level,seed); return source==null ? fallback : source.ticks(level,pos,soil); }
    private record Declared(Identifier id, PlantingRecipe recipe, ItemStack seed) implements CropSource {
        @Override public String provider() { return id.toString(); }
        @Override public ItemStack product() { return recipe.outputs().getFirst().copy(); }
        @Override public List<ItemStack> previewOutputs(ServerLevel level) {
            if (recipe.lootTable().isPresent())
                return io.github.sudabake.appliedagristics.biology.BioLootCatalog.possibleTableItems(level,recipe.lootTable().get())
                        .stream().map(ItemStack::new).toList();
            if (recipe.useLoot())
                return io.github.sudabake.appliedagristics.biology.BioLootCatalog.possibleTableItems(level,display().getBlock().getLootTable().orElseThrow().identifier())
                        .stream().map(ItemStack::new).toList();
            return recipe.outputs().stream().map(ItemStack::copy).toList();
        }
        @Override public BlockState display() { return recipe.displayState(); }
        @Override public int ticks() { return recipe.ticks(); }
        @Override public ItemStack networkSoil() {
            if (recipe.soil().isEmpty()) return Harvests.networkSoil();
            return recipe.soil().get().items().map(ItemStack::new).filter(stack -> !stack.isEmpty())
                    .filter(stack -> !recipe.useLoot() || recipe.lootTable().isPresent() || stack.getItem() instanceof BlockItem)
                    .findFirst().map(stack -> stack.copyWithCount(1)).orElse(ItemStack.EMPTY);
        }
        @Override public boolean acceptsSoil(ItemStack soil) { return recipe.soil().isEmpty() ? Crops.farmland(soil) : recipe.soil().get().test(soil); }
        @Override public boolean canGrow(ServerLevel level,BlockPos pos,ItemStack soil) {
            return acceptsSoil(soil) && (recipe.lootTable().isPresent() || !recipe.useLoot() || soil.getItem() instanceof BlockItem && Harvests.inField(level,pos,display(),soil,()->display().canSurvive(level,pos.above())));
        }
        @Override public boolean reproduces() { return recipe.reproduces() || !recipe.useLoot() && recipe.outputs().stream().anyMatch(s->ItemStack.isSameItemSameComponents(s,seed)); }
        @Override public List<ItemStack> harvest(ServerLevel level,BlockPos pos,ItemStack soil) {
            if (recipe.lootTable().isPresent()) {
                var table=level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.LOOT_TABLE,recipe.lootTable().get()));
                var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,pos.getCenter())
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_STATE,display())
                        .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL,ItemStack.EMPTY)
                        .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.BLOCK);
                return table.getRandomItems(params);
            }
            if (!recipe.useLoot()) return recipe.outputs().stream().map(ItemStack::copy).toList();
            var drops=Harvests.inField(level,pos,display(),soil,()->new ArrayList<>(Block.getDrops(display(),level,pos.above(),null)));
            Harvests.reserveSeed(drops,seed); return drops;
        }
        @Override public int maximumBatch() { return fixedOutputs() ? Integer.MAX_VALUE : 64; }
        @Override public boolean fixedOutputs() { return !recipe.useLoot() && recipe.lootTable().isEmpty(); }
        @Override public net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> cachedLootTable() {
            if (recipe.lootTable().isPresent()) return net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.LOOT_TABLE, recipe.lootTable().get());
            return recipe.useLoot() ? display().getBlock().getLootTable().orElse(null) : null;
        }
    }
    private CropSources() {}
}
