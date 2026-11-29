package io.github.sudabake.appliedagristics.logic;

import io.github.sudabake.appliedagristics.registry.StackTags;

import appeng.api.stacks.AEItemKey;
import io.github.sudabake.appliedagristics.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;

/** Read-only possible-output catalog. Identifies outputs without placing plants in the world. */
public final class PlantingCatalog {
  public record Entry(ItemStack seed, List<ItemStack> outputs) {}

  private static final Map<net.minecraft.world.item.crafting.RecipeManager, ListTag> SERVER =
      new WeakHashMap<>();
  private static ListTag client = new ListTag();
  private static Set<AEItemKey> clientSeeds = Set.of();
  private static int clientVersion;

  private PlantingCatalog() {}

  public static void invalidate() {
    SERVER.clear();
  }

  public static ListTag serialize(ServerLevel level) {
    return SERVER.computeIfAbsent(level.recipeAccess(), ignored -> build(level)).copy();
  }

  public static int clientVersion() {
    return clientVersion;
  }

  public static ListTag clientTag() {
    return client.copy();
  }

  public static void loadClient(ListTag tag) {
    client = tag.copy();
    clientSeeds = Set.of();
    clientVersion++;
  }

  public static void indexClient(HolderLookup.Provider registries) {
    var seeds = new HashSet<AEItemKey>();
    for (var raw : client) {
      var seed = StackTags.read(registries, ((CompoundTag) raw).getCompoundOrEmpty("seed"));
      if (!seed.isEmpty()) seeds.add(AEItemKey.of(seed));
    }
    clientSeeds = Set.copyOf(seeds);
  }

  public static boolean isListed(ItemStack stack) {
    return !stack.isEmpty() && clientSeeds.contains(AEItemKey.of(stack));
  }

  public static List<Entry> clientEntries(HolderLookup.Provider registries) {
    var entries = new ArrayList<Entry>();
    for (var raw : client) {
      var entry = (CompoundTag) raw;
      var seed = StackTags.read(registries, entry.getCompoundOrEmpty("seed"));
      if (seed.isEmpty()) continue;
      var outputs = new ArrayList<ItemStack>();
      for (var output : entry.getListOrEmpty("outputs")) {
        var stack = StackTags.read(registries, (CompoundTag) output);
        if (!stack.isEmpty()) outputs.add(stack.copyWithCount(1));
      }
      entries.add(new Entry(seed, List.copyOf(outputs)));
    }
    return entries;
  }

  private static ListTag build(ServerLevel level) {
    var candidates = new LinkedHashMap<AEItemKey, ItemStack>();
    for (var item : BuiltInRegistries.ITEM) {
      if (item == Agristics.BIO_SEED.get()) continue;
      var stack = new ItemStack(item);
      if (Boolean.TRUE.equals(CropSources.probe("enumerate", "native crop", stack, () -> Harvests.seed(stack)))
          || Crops.seed(stack) != null)
        candidates.put(AEItemKey.of(stack), stack);
    }
    for (var holder : level.recipeAccess().recipeMap().byType(Agristics.PLANTING_TYPE.get())) {
      var inputs = CropSources.probe("enumerate", holder.id().identifier().toString(), ItemStack.EMPTY,
          () -> holder.value().seed().items().map(ItemStack::new).toList());
      if (inputs != null) for (var stack : inputs) add(candidates, stack);
    }
    var imported = CropSources.probe("enumerate", "imported planting", ItemStack.EMPTY,
        () -> ImportedPlanting.seeds(level));
    if (imported != null) for (var stack : imported) add(candidates, stack);
    var entries = new ListTag();
    for (var seed : candidates.values()) {
      var entry = CropSources.probe("preview", "planting catalog", seed, () -> entry(level, seed));
      if (entry != null) entries.add(entry);
    }
    return entries;
  }

  private static CompoundTag entry(ServerLevel level, ItemStack seed) {
    if (!Harvests.seed(seed, level)) return null;
    var source = CropSources.find(level, seed);
    var outputs = new LinkedHashMap<AEItemKey, ItemStack>();
    add(outputs, seed);
    if (source != null) {
      add(outputs, source.product());
      var preview = CropSources.probe("preview", source.provider(), seed, () -> source.previewOutputs(level));
      if (preview != null) for (var stack : preview) add(outputs, stack);
    } else {
      var crop = Crops.seed(seed);
      if (crop != null) {
        add(outputs, new ItemStack(crop.getEssenceItem()));
        if (crop != com.blakebr0.mysticalagriculture.lib.ModCrops.INFERIUM
            && com.blakebr0.mysticalagriculture.config.ModConfigs.FERTILIZED_ESSENCE_DROP_CHANCE.get() > 0)
          add(outputs, new ItemStack(com.blakebr0.mysticalagriculture.init.ModItems.FERTILIZED_ESSENCE.get()));
      } else {
        for (var item : Harvests.nativeProducts(level, seed)) add(outputs, new ItemStack(item));
      }
    }
    var entry = new CompoundTag();
    entry.put("seed", StackTags.save(seed, level.registryAccess()));
    var list = new ListTag();
    for (var stack : outputs.values()) list.add(StackTags.save(stack, level.registryAccess()));
    entry.put("outputs", list);
    return entry;
  }

  private static void add(Map<AEItemKey, ItemStack> outputs, ItemStack stack) {
    if (!stack.isEmpty()) outputs.put(AEItemKey.of(stack), stack.copyWithCount(1));
  }
}
