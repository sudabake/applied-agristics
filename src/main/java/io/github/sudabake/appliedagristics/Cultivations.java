package io.github.sudabake.appliedagristics;
import io.github.sudabake.appliedagristics.logic.Harvests;
import io.github.sudabake.appliedagristics.logic.CropSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import java.util.*;
/** Common crop identity used by seed storage and stock targets. */
public final class Cultivations {
    public static boolean essenceCrop(ItemStack seed) {
        return io.github.sudabake.appliedagristics.biology.BioData.seed(seed) || Crops.seed(seed)!=null;
    }
    public record Entry(ResourceLocation getId, Item getSeedsItem, Item getEssenceItem, Component getDisplayName, ResourceLocation biology,ItemStack seedTemplate,ItemStack outputTemplate) {
        public Entry(ResourceLocation id, Item seed, Item essence, Component name) { this(id, seed, essence, name,null,null,null); }
        public Entry(ResourceLocation id, Item seed, Item essence, Component name,ResourceLocation biology) { this(id, seed, essence, name,biology,null,null); }
        public ItemStack seedStack() { return seedTemplate!=null ? seedTemplate.copyWithCount(1) : biology == null ? new ItemStack(getSeedsItem) : io.github.sudabake.appliedagristics.biology.BioData.withIdentity(getSeedsItem, biology); }
        public ItemStack essenceStack() { return outputTemplate!=null ? outputTemplate.copyWithCount(1) : biology == null ? new ItemStack(getEssenceItem) : io.github.sudabake.appliedagristics.biology.BioData.withIdentity(getEssenceItem, biology); }
    }
    private static final Map<ServerLevel, Map<Item, Optional<Item>>> ORDINARY = new WeakHashMap<>();
    private static final LinkedHashMap<appeng.api.stacks.AEItemKey,ResourceLocation> VARIANTS = new LinkedHashMap<>(16, .75f, true);
    public static void invalidate() { synchronized(ORDINARY) { ORDINARY.clear(); } synchronized(VARIANTS) { VARIANTS.clear(); } }
    public static Entry seed(ItemStack stack, ServerLevel level, BlockPos pos) {
        return CropSources.probe("resolve product", "cultivation", stack, () -> resolve(stack, level));
    }
    private static Entry resolve(ItemStack stack, ServerLevel level) {
        var source=io.github.sudabake.appliedagristics.logic.CropSources.find(level,stack);
        if (source!=null) { var product=source.product(); return new Entry(id(stack,level),stack.getItem(),product.getItem(),stack.getHoverName(),null,stack.copyWithCount(1),product.copyWithCount(1)); }
        if (io.github.sudabake.appliedagristics.biology.BioData.seed(stack)) {
            var id = io.github.sudabake.appliedagristics.biology.BioData.identity(stack);
            return new Entry(io.github.sudabake.appliedagristics.biology.BioData.cropId(id), Agristics.BIO_SEED.get(), Agristics.BIO_ESSENCE.get(), BuiltInRegistries.ENTITY_TYPE.get(id).getDescription(), id);
        }
        var mystical = Crops.seed(stack);
        if (mystical != null) return new Entry(id(stack,level), mystical.getSeedsItem(), mystical.getEssenceItem(), mystical.getDisplayName(),null,stack.copyWithCount(1),new ItemStack(mystical.getEssenceItem()));
        var product = nativeProduct(stack, level);
        return product.isEmpty() ? null : new Entry(id(stack,level), stack.getItem(), product.getItem(),
                stack.getHoverName(), null, stack.copyWithCount(1), product);
    }

    public static ItemStack nativeProduct(ItemStack stack, ServerLevel level) {
        if (!(stack.getItem() instanceof BlockItem item)) return ItemStack.EMPTY;
        Optional<Item> product;
        synchronized (ORDINARY) {
            product = ORDINARY.computeIfAbsent(level, ignored -> new IdentityHashMap<>()).computeIfAbsent(item,
                    key -> Optional.ofNullable(CropSources.probe("identify primary output", "native crop", stack, () -> {
                        var outputs = Harvests.nativeProducts(level, new ItemStack(item));
                        // The standard melon table also lists the Silk Touch block.
                        if (item == Items.MELON_SEEDS && outputs.contains(Items.MELON_SLICE))
                            return Items.MELON_SLICE;
                        if (outputs.contains(item) && new ItemStack(item).has(net.minecraft.core.component.DataComponents.FOOD))
                            return item;
                        // The preview is sorted by registry ID, not by drop probability. Prefer the
                        // matching crop if the loaded loot actually contains it (e.g. tomato, not rotten_tomato).
                        var seedId = BuiltInRegistries.ITEM.getKey(item);
                        String path = seedId.getPath();
                        int suffix = path.endsWith("_seeds") ? 6 : path.endsWith("_seed") ? 5 : 0;
                        if (suffix != 0 && path.length() > suffix) {
                            String cropPath = path.substring(0, path.length() - suffix);
                            for (var output : outputs) {
                                var id = BuiltInRegistries.ITEM.getKey(output);
                                if (seedId.getNamespace().equals(id.getNamespace()) && cropPath.equals(id.getPath()))
                                    return output;
                            }
                        }
                        return outputs.stream().filter(output -> output != item).findFirst()
                                .orElse(outputs.isEmpty() ? null : outputs.getFirst());
                    })));
        }
        return product.map(ItemStack::new).orElse(ItemStack.EMPTY);
    }
    public static Entry byId(ResourceLocation id, ServerLevel level, BlockPos pos) {
        var entity = io.github.sudabake.appliedagristics.biology.BioData.entityId(id);
        if (entity != null) return seed(io.github.sudabake.appliedagristics.biology.BioData.withIdentity(Agristics.BIO_SEED.get(), entity), level, pos);
        var mystical = com.blakebr0.mysticalagriculture.registry.CropRegistry.getInstance().getCropById(id);
        return seed(new ItemStack(mystical != null ? mystical.getSeedsItem() : BuiltInRegistries.ITEM.get(id)), level, pos);
    }
    public static ResourceLocation id(ItemStack stack) {
        if (io.github.sudabake.appliedagristics.biology.BioData.seed(stack)) return io.github.sudabake.appliedagristics.biology.BioData.cropId(io.github.sudabake.appliedagristics.biology.BioData.identity(stack));
        var mystical = Crops.seed(stack);
        var cropId = mystical == null ? null : CropSources.probe("identify", "mysticalagriculture", stack, mystical::getId);
        return cropId != null ? cropId : BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
    public static ResourceLocation id(ItemStack stack,net.minecraft.world.level.Level level) {
        var base=id(stack);
        if (stack.getComponentsPatch().isEmpty() || io.github.sudabake.appliedagristics.biology.BioData.seed(stack) || level==null) return base;
        synchronized(VARIANTS) {
            var variant = VARIANTS.computeIfAbsent(appeng.api.stacks.AEItemKey.of(stack),key->{
                var json=ItemStack.CODEC.encodeStart(level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),stack.copyWithCount(1)).getOrThrow();
                try {
                    var digest=java.security.MessageDigest.getInstance("SHA-256").digest(canonical(json).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    return ResourceLocation.fromNamespaceAndPath(Agristics.ID,"variant/"+base.getNamespace()+"/"+base.getPath()+"/"+java.util.HexFormat.of().formatHex(digest));
                } catch (java.security.NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
            });
            if (VARIANTS.size() > 4096) VARIANTS.pollFirstEntry();
            return variant;
        }
    }
    private static com.google.gson.JsonElement canonical(com.google.gson.JsonElement value) {
        if (value.isJsonObject()) { var result=new com.google.gson.JsonObject(); new java.util.TreeMap<>(value.getAsJsonObject().asMap()).forEach((k,v)->result.add(k,canonical(v))); return result; }
        if (value.isJsonArray()) { var result=new com.google.gson.JsonArray(); value.getAsJsonArray().forEach(v->result.add(canonical(v))); return result; }
        return value;
    }
    private Cultivations() {}
}
