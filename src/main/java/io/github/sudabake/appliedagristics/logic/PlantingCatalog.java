package io.github.sudabake.appliedagristics.logic;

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
  public record Entry(ItemStack seed, List<ItemStack> outputs, String source, String ruleId,
                      ItemStack primary, int ticks) {
    public Entry page(int start) {
      return new Entry(seed, outputs.subList(start, Math.min(start+12, outputs.size())), source, ruleId, primary, ticks);
    }

    public boolean hasRecipe() {
      return switch (source) {
        case "planting", "cloche", "mekmm", "botany" -> true;
        default -> false;
      };
    }
  }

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
    return SERVER.computeIfAbsent(level.getRecipeManager(), ignored -> build(level)).copy();
  }

  /** Keep species-specific recipes in the same server-authoritative catalog as ordinary crops. */
  public static ListTag serialize(ServerLevel level, Collection<net.minecraft.resources.ResourceLocation> species) {
    var result = serialize(level);
    for (var id : species) {
      var seed = io.github.sudabake.appliedagristics.biology.BioData.withIdentity(Agristics.BIO_SEED.get(), id);
      var row = CropSources.probe("preview", "biological seed", seed, () -> entry(level, seed));
      if (row != null) result.add(row);
    }
    return result;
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
      var key = CropSources.probe("read seed", "planting catalog", ItemStack.EMPTY, () -> {
        var seed = ItemStack.parseOptional(registries, ((CompoundTag) raw).getCompound("seed"));
        return seed.isEmpty() ? null : AEItemKey.of(seed);
      });
      if (key != null) seeds.add(key);
    }
    clientSeeds = Set.copyOf(seeds);
  }

  public static boolean hasIndex() { return !clientSeeds.isEmpty(); }

  public static boolean isListed(ItemStack stack) {
    if (stack.isEmpty()) return false;
    if (clientSeeds.contains(AEItemKey.of(stack))) return true;
    // A renamed seed is still a valid native crop. Component-specific recipes only list matching variants.
    return !stack.getComponentsPatch().isEmpty() && clientSeeds.contains(AEItemKey.of(new ItemStack(stack.getItem())));
  }

  public static List<Entry> clientEntries(HolderLookup.Provider registries) {
    var entries = new ArrayList<Entry>();
    for (var raw : client) {
      var row = CropSources.probe("read preview", "planting catalog", ItemStack.EMPTY,
          () -> decode(registries, (CompoundTag) raw));
      if (row != null) entries.add(row);
    }
    return entries;
  }

  public static Entry decode(HolderLookup.Provider registries, CompoundTag entry) {
    var seed = ItemStack.parseOptional(registries, entry.getCompound("seed"));
    if (seed.isEmpty()) return null;
    var outputs = new ArrayList<ItemStack>();
    for (var output : entry.getList("outputs", Tag.TAG_COMPOUND)) {
      var stack = ItemStack.parseOptional(registries, (CompoundTag) output);
      if (stack.isEmpty()) return null;
      outputs.add(stack.copyWithCount(1));
    }
    int index = entry.getInt("primary");
    if (index < 0 || index >= outputs.size()) return null;
    return new Entry(seed, List.copyOf(outputs), entry.getString("source"), entry.getString("rule"),
        outputs.get(index), entry.getInt("ticks"));
  }

  private static ListTag build(ServerLevel level) {
    var candidates = new LinkedHashMap<AEItemKey, ItemStack>();
    for (var item : BuiltInRegistries.ITEM) {
      if (item == Agristics.BIO_SEED.get()) continue;
      try {
        var stack = new ItemStack(item);
        if (Harvests.seed(stack) || Crops.seed(stack) != null) add(candidates, stack);
      } catch (RuntimeException | LinkageError error) {
        CropSources.reportFailure("enumerate", String.valueOf(BuiltInRegistries.ITEM.getKey(item)), ItemStack.EMPTY, error);
      }
    }
    for (var holder : level.getRecipeManager().getAllRecipesFor(Agristics.PLANTING_TYPE.get())) {
      var inputs = CropSources.probe("enumerate", holder.id().toString(), ItemStack.EMPTY,
          () -> holder.value().seed().getItems());
      if (inputs != null) for (var stack : inputs) add(candidates, stack);
    }
    if (net.neoforged.fml.ModList.get().isLoaded("botanypots")) {
      var botany = CropSources.probe("enumerate", "botanypots", ItemStack.EMPTY,
          () -> io.github.sudabake.appliedagristics.compat.botany.BotanyCrops.seeds(level));
      if (botany != null) for (var stack : botany) add(candidates, stack);
    }
    var imported = CropSources.probe("enumerate", "imported planting", ItemStack.EMPTY,
        () -> ImportedPlanting.seeds(level));
    if (imported != null) for (var stack : imported) add(candidates, stack);
    var entries = new ListTag();
    for (var seed : candidates.values()) {
      if (seed.is(Agristics.BIO_SEED.get())) continue; // Synced once per registered biological identity.
      var entry = CropSources.probe("preview", "planting catalog", seed, () -> entry(level, seed));
      if (entry != null) entries.add(entry);
    }
    return entries;
  }

  private static CompoundTag entry(ServerLevel level, ItemStack seed) {
    if (!Harvests.seed(seed, level)) return null;
    var source = CropSources.find(level, seed);
    var crop = Cultivations.seed(seed, level, BlockPos.ZERO);
    if (crop == null) return null;
    var primary = crop.essenceStack();
    var outputs = new LinkedHashMap<AEItemKey, ItemStack>();
    if (primary.isEmpty()) return null;
    outputs.put(AEItemKey.of(seed), seed.copyWithCount(1));
    outputs.put(AEItemKey.of(primary), primary.copyWithCount(1));
    if (source != null) {
      var preview = CropSources.probe("preview", source.provider(), seed, () -> source.previewOutputs(level));
      if (preview != null) for (var stack : preview) add(outputs, stack);
    } else if (crop.biology() == null) {
      var mystical = Crops.seed(seed);
      if (mystical != null) {
        if (mystical != com.blakebr0.mysticalagriculture.lib.ModCrops.INFERIUM
            && com.blakebr0.mysticalagriculture.config.ModConfigs.FERTILIZED_ESSENCE_DROP_CHANCE.get() > 0)
          add(outputs, new ItemStack(com.blakebr0.mysticalagriculture.init.ModItems.FERTILIZED_ESSENCE.get()));
      } else {
        for (var item : Harvests.nativeProducts(level, seed)) add(outputs, new ItemStack(item));
      }
    }
    var entry = new CompoundTag();
    String origin = source != null ? source.kind() : crop.biology() != null ? "biological"
        : Crops.seed(seed) != null ? "mystical" : "native";
    entry.putString("source", origin);
    entry.putString("rule", source != null ? source.ruleId() : crop.getId().toString());
    entry.putInt("primary", AEItemKey.of(seed).equals(AEItemKey.of(primary)) ? 0 : 1);
    // The array's configured cycle before speed modules. World-dependent providers may adjust it locally.
    int ticks = source == null ? Balance.LATE_TICKS.get() : source.ticks();
    if ("botany".equals(origin)) {
      var duration = CropSources.probe("preview cycle", source.provider(), seed,
          () -> source.ticks(level, BlockPos.ZERO, source.networkSoil()));
      if (duration != null && duration > 0) ticks = duration;
    }
    entry.putInt("ticks", ticks);
    entry.put("seed", seed.save(level.registryAccess()));
    var list = new ListTag();
    for (var stack : outputs.values()) list.add(stack.save(level.registryAccess()));
    entry.put("outputs", list);
    return entry;
  }

  private static void add(Map<AEItemKey, ItemStack> outputs, ItemStack stack) {
    if (stack == null || stack.isEmpty()) return;
    try { outputs.put(AEItemKey.of(stack), stack.copyWithCount(1)); }
    catch (RuntimeException | LinkageError error) {
      CropSources.reportFailure("index item", "planting catalog", stack, error);
    }
  }
}
