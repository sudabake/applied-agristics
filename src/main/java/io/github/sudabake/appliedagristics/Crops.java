package io.github.sudabake.appliedagristics;

import com.blakebr0.mysticalagriculture.api.crop.Crop;
import io.github.sudabake.appliedagristics.logic.CropSources;
import com.blakebr0.mysticalagriculture.registry.CropRegistry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.FarmBlock;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;

public final class Crops {
    private Crops() {}
    private record Index(int size, Map<Item, Crop> seeds, Set<Item> essences) {}
    private static volatile Index currentIndex = new Index(-1, Map.of(), Set.of());
    public static void invalidate() { currentIndex = new Index(-1, Map.of(), Set.of()); }
    private static Index index() {
        var crops = CropRegistry.getInstance().getCrops();
        var existing = currentIndex; if (existing.size == crops.size()) return existing;
        var seeds = new IdentityHashMap<Item, Crop>();
        Set<Item> essences = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        int slot=0;
        for (var crop : crops) {
            String provider = "mysticalagriculture/" + slot++;
            try {
                // Resolve both halves before publishing either one. Broken optional crops stay isolated.
                var seed = crop.getSeedsItem();
                var essence = crop.getEssenceItem();
                if (seed == null || essence == null || seed == net.minecraft.world.item.Items.AIR
                        || essence == net.minecraft.world.item.Items.AIR || crop.getId() == null) continue;
                seeds.put(seed, crop);
                essences.add(essence);
            } catch (RuntimeException | LinkageError error) {
                CropSources.reportFailure("index", provider, ItemStack.EMPTY, error);
            }
        }
        // Publish a complete immutable snapshot; integrated client and server can initialize concurrently.
        var next = new Index(crops.size(), java.util.Collections.unmodifiableMap(seeds), java.util.Collections.unmodifiableSet(essences));
        currentIndex = next; return next;
    }
    public static List<Crop> all() { return CropRegistry.getInstance().getCrops().stream()
            .filter(crop -> Boolean.TRUE.equals(CropSources.probe("enumerate", "mysticalagriculture", ItemStack.EMPTY,
                    () -> crop.isEnabled() && index().seeds.get(crop.getSeedsItem()) == crop))).toList(); }
    public static Crop seed(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var crop = index().seeds.get(stack.getItem()); if (crop == null) return null;
        try { return crop.isEnabled() ? crop : null; }
        catch (RuntimeException | LinkageError error) {
            CropSources.reportFailure("check availability", "mysticalagriculture", stack, error);
            return null;
        }
    }
    public static boolean essence(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(Agristics.BIO_ESSENCE.get()) && io.github.sudabake.appliedagristics.biology.BioData.identified(stack)) return true;
        if (index().essences.contains(stack.getItem())) return true;
        // Tier and awakening essences need storage too, not just harvested resource essences.
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("mysticalagriculture") && id.getPath().endsWith("_essence");
    }
    public static boolean farmland(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FarmBlock;
    }
}
