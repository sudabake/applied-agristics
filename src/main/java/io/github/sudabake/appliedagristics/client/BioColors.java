package io.github.sudabake.appliedagristics.client;

import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.biology.BioData;
import io.github.sudabake.appliedagristics.biology.BioCropEntity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = Agristics.ID, value = Dist.CLIENT)
public final class BioColors {
    @SubscribeEvent public static void items(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(Identifier.fromNamespaceAndPath(Agristics.ID, "biological"), BiologicalTint.CODEC);
    }

    private record BiologicalTint(int layer) implements ItemTintSource {
        static final MapCodec<BiologicalTint> CODEC = Codec.intRange(0, 2).fieldOf("layer")
                .xmap(BiologicalTint::new, BiologicalTint::layer);

        @Override public int calculate(ItemStack stack, ClientLevel level, LivingEntity owner) {
            return color(stack, layer);
        }

        @Override public MapCodec<BiologicalTint> type() { return CODEC; }
    }

    @SubscribeEvent public static void blocks(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(java.util.List.of(new BlockTintSource() {
            @Override public int color(BlockState state) { return 0xFF80A050; }

            @Override public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                return level.getBlockEntity(pos) instanceof BioCropEntity crop && crop.identity() != null
                        ? BioColors.color(BioData.withIdentity(Agristics.BIO_SEED.get(), crop.identity()), 0) : color(state);
            }
        }), Agristics.BIO_CROP.get());
    }

    // Vanilla used these two tint colors before spawn eggs switched to individual textures.
    private static final java.util.Map<Identifier, int[]> VANILLA_EGG_COLORS = java.util.Map.ofEntries(
        java.util.Map.entry(Identifier.withDefaultNamespace("allay"), new int[] {0x00DAFF, 0x00ADFF}),
        java.util.Map.entry(Identifier.withDefaultNamespace("armadillo"), new int[] {0xAD716D, 0x824848}),
        java.util.Map.entry(Identifier.withDefaultNamespace("axolotl"), new int[] {0xFBC1E3, 0xA62D74}),
        java.util.Map.entry(Identifier.withDefaultNamespace("bat"), new int[] {0x4C3E30, 0x0F0F0F}),
        java.util.Map.entry(Identifier.withDefaultNamespace("bee"), new int[] {0xEDC343, 0x43241B}),
        java.util.Map.entry(Identifier.withDefaultNamespace("blaze"), new int[] {0xF6B201, 0xFFF87E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("bogged"), new int[] {0x8A9C72, 0x314D1B}),
        java.util.Map.entry(Identifier.withDefaultNamespace("breeze"), new int[] {0xAF94DF, 0x9166DF}),
        java.util.Map.entry(Identifier.withDefaultNamespace("camel"), new int[] {0xFCC369, 0xCB9337}),
        java.util.Map.entry(Identifier.withDefaultNamespace("cat"), new int[] {0xEFC88E, 0x957256}),
        java.util.Map.entry(Identifier.withDefaultNamespace("cave_spider"), new int[] {0x0C424E, 0xA80E0E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("chicken"), new int[] {0xA1A1A1, 0xFF0000}),
        java.util.Map.entry(Identifier.withDefaultNamespace("cod"), new int[] {0xC1A76A, 0xE5C48B}),
        java.util.Map.entry(Identifier.withDefaultNamespace("cow"), new int[] {0x443626, 0xA1A1A1}),
        java.util.Map.entry(Identifier.withDefaultNamespace("creeper"), new int[] {0x0DA70B, 0x000000}),
        java.util.Map.entry(Identifier.withDefaultNamespace("dolphin"), new int[] {0x223B4D, 0xF9F9F9}),
        java.util.Map.entry(Identifier.withDefaultNamespace("donkey"), new int[] {0x534539, 0x867566}),
        java.util.Map.entry(Identifier.withDefaultNamespace("drowned"), new int[] {0x8FF1D7, 0x799C65}),
        java.util.Map.entry(Identifier.withDefaultNamespace("elder_guardian"), new int[] {0xCECCBA, 0x747693}),
        java.util.Map.entry(Identifier.withDefaultNamespace("enderman"), new int[] {0x161616, 0x000000}),
        java.util.Map.entry(Identifier.withDefaultNamespace("endermite"), new int[] {0x161616, 0x6E6E6E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("ender_dragon"), new int[] {0x1C1C1C, 0xE079FA}),
        java.util.Map.entry(Identifier.withDefaultNamespace("evoker"), new int[] {0x959B9B, 0x1E1C1A}),
        java.util.Map.entry(Identifier.withDefaultNamespace("fox"), new int[] {0xD5B69F, 0xCC6920}),
        java.util.Map.entry(Identifier.withDefaultNamespace("frog"), new int[] {0xD07444, 0xFFC77C}),
        java.util.Map.entry(Identifier.withDefaultNamespace("ghast"), new int[] {0xF9F9F9, 0xBCBCBC}),
        java.util.Map.entry(Identifier.withDefaultNamespace("glow_squid"), new int[] {0x095656, 0x85F1BC}),
        java.util.Map.entry(Identifier.withDefaultNamespace("goat"), new int[] {0xA5947C, 0x55493E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("guardian"), new int[] {0x5A8272, 0xF17D30}),
        java.util.Map.entry(Identifier.withDefaultNamespace("hoglin"), new int[] {0xC66E55, 0x5F6464}),
        java.util.Map.entry(Identifier.withDefaultNamespace("horse"), new int[] {0xC09E7D, 0xEEE500}),
        java.util.Map.entry(Identifier.withDefaultNamespace("husk"), new int[] {0x797061, 0xE6CC94}),
        java.util.Map.entry(Identifier.withDefaultNamespace("iron_golem"), new int[] {0xDBCDC2, 0x74A332}),
        java.util.Map.entry(Identifier.withDefaultNamespace("llama"), new int[] {0xC09E7D, 0x995F40}),
        java.util.Map.entry(Identifier.withDefaultNamespace("magma_cube"), new int[] {0x340000, 0xFCFC00}),
        java.util.Map.entry(Identifier.withDefaultNamespace("mooshroom"), new int[] {0xA00F10, 0xB7B7B7}),
        java.util.Map.entry(Identifier.withDefaultNamespace("mule"), new int[] {0x1B0200, 0x51331D}),
        java.util.Map.entry(Identifier.withDefaultNamespace("ocelot"), new int[] {0xEFDE7D, 0x564434}),
        java.util.Map.entry(Identifier.withDefaultNamespace("panda"), new int[] {0xE7E7E7, 0x1B1B22}),
        java.util.Map.entry(Identifier.withDefaultNamespace("parrot"), new int[] {0x0DA70B, 0xFF0000}),
        java.util.Map.entry(Identifier.withDefaultNamespace("phantom"), new int[] {0x43518A, 0x88FF00}),
        java.util.Map.entry(Identifier.withDefaultNamespace("pig"), new int[] {0xF0A5A2, 0xDB635F}),
        java.util.Map.entry(Identifier.withDefaultNamespace("piglin"), new int[] {0x995F40, 0xF9F3A4}),
        java.util.Map.entry(Identifier.withDefaultNamespace("piglin_brute"), new int[] {0x592A10, 0xF9F3A4}),
        java.util.Map.entry(Identifier.withDefaultNamespace("pillager"), new int[] {0x532F36, 0x959B9B}),
        java.util.Map.entry(Identifier.withDefaultNamespace("polar_bear"), new int[] {0xEEEEDE, 0xD5D6CD}),
        java.util.Map.entry(Identifier.withDefaultNamespace("pufferfish"), new int[] {0xF6B201, 0x37C3F2}),
        java.util.Map.entry(Identifier.withDefaultNamespace("rabbit"), new int[] {0x995F40, 0x734831}),
        java.util.Map.entry(Identifier.withDefaultNamespace("ravager"), new int[] {0x757470, 0x5B5049}),
        java.util.Map.entry(Identifier.withDefaultNamespace("salmon"), new int[] {0xA00F10, 0x0E8474}),
        java.util.Map.entry(Identifier.withDefaultNamespace("sheep"), new int[] {0xE7E7E7, 0xFFB5B5}),
        java.util.Map.entry(Identifier.withDefaultNamespace("shulker"), new int[] {0x946794, 0x4D3852}),
        java.util.Map.entry(Identifier.withDefaultNamespace("silverfish"), new int[] {0x6E6E6E, 0x303030}),
        java.util.Map.entry(Identifier.withDefaultNamespace("skeleton"), new int[] {0xC1C1C1, 0x494949}),
        java.util.Map.entry(Identifier.withDefaultNamespace("skeleton_horse"), new int[] {0x68684F, 0xE5E5D8}),
        java.util.Map.entry(Identifier.withDefaultNamespace("slime"), new int[] {0x51A03E, 0x7EBF6E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("sniffer"), new int[] {0x871E09, 0x25AB70}),
        java.util.Map.entry(Identifier.withDefaultNamespace("snow_golem"), new int[] {0xD9F2F2, 0x81A4A4}),
        java.util.Map.entry(Identifier.withDefaultNamespace("spider"), new int[] {0x342D27, 0xA80E0E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("squid"), new int[] {0x223B4D, 0x708899}),
        java.util.Map.entry(Identifier.withDefaultNamespace("stray"), new int[] {0x617677, 0xDDEAEA}),
        java.util.Map.entry(Identifier.withDefaultNamespace("strider"), new int[] {0x9C3436, 0x4D494D}),
        java.util.Map.entry(Identifier.withDefaultNamespace("tadpole"), new int[] {0x6D533D, 0x160A00}),
        java.util.Map.entry(Identifier.withDefaultNamespace("trader_llama"), new int[] {0xEAA430, 0x456296}),
        java.util.Map.entry(Identifier.withDefaultNamespace("tropical_fish"), new int[] {0xEF6915, 0xFFF9EF}),
        java.util.Map.entry(Identifier.withDefaultNamespace("turtle"), new int[] {0xE7E7E7, 0x00AFAF}),
        java.util.Map.entry(Identifier.withDefaultNamespace("vex"), new int[] {0x7A90A4, 0xE8EDF1}),
        java.util.Map.entry(Identifier.withDefaultNamespace("villager"), new int[] {0x563C33, 0xBD8B72}),
        java.util.Map.entry(Identifier.withDefaultNamespace("vindicator"), new int[] {0x959B9B, 0x275E61}),
        java.util.Map.entry(Identifier.withDefaultNamespace("wandering_trader"), new int[] {0x456296, 0xEAA430}),
        java.util.Map.entry(Identifier.withDefaultNamespace("warden"), new int[] {0x0F4649, 0x39D6E0}),
        java.util.Map.entry(Identifier.withDefaultNamespace("witch"), new int[] {0x340000, 0x51A03E}),
        java.util.Map.entry(Identifier.withDefaultNamespace("wither"), new int[] {0x141414, 0x4D72A0}),
        java.util.Map.entry(Identifier.withDefaultNamespace("wither_skeleton"), new int[] {0x141414, 0x474D4D}),
        java.util.Map.entry(Identifier.withDefaultNamespace("wolf"), new int[] {0xD7D3D3, 0xCEAF96}),
        java.util.Map.entry(Identifier.withDefaultNamespace("zoglin"), new int[] {0xC66E55, 0xE6E6E6}),
        java.util.Map.entry(Identifier.withDefaultNamespace("zombie"), new int[] {0x00AFAF, 0x799C65}),
        java.util.Map.entry(Identifier.withDefaultNamespace("zombie_horse"), new int[] {0x315234, 0x97C284}),
        java.util.Map.entry(Identifier.withDefaultNamespace("zombie_villager"), new int[] {0x563C33, 0x799C65}),
        java.util.Map.entry(Identifier.withDefaultNamespace("zombified_piglin"), new int[] {0xEA9393, 0x4C7129})
    );

    public static int color(ItemStack stack, int layer) {
        if (layer >= 2) return 0xFFFFFFFF;
        var id = BioData.identity(stack); if (id == null) return 0xFFB0B0B0;
        if (stack.is(Agristics.BIO_ESSENCE.get()) && (id.toString().equals("minecraft:wither") || id.toString().equals("minecraft:ender_dragon"))) return 0xFFFFFFFF;
        for (String setting : Balance.BIO_COLORS.get()) {
            var parts = setting.split("=", 2); if (parts.length != 2 || !parts[0].equals(id.toString())) continue;
            var values = parts[1].split(",");
            try { return 0xFF000000 | Integer.parseUnsignedInt(values[Math.min(layer, values.length - 1)].trim().replace("#", ""), 16) & 0xFFFFFFFF; }
            catch (NumberFormatException ignored) {}
        }
        var vanillaColors = VANILLA_EGG_COLORS.get(id);
        if (vanillaColors != null) return 0xFF000000 | vanillaColors[layer];
        if (id.toString().equals("minecraft:wither")) return layer == 0 ? 0xFF56545D : 0xFF92C9B6;
        if (id.toString().equals("minecraft:ender_dragon")) return layer == 0 ? 0xFF514466 : 0xFFD59BED;
        return 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(Math.floorMod(id.hashCode(), 360) / 360f, layer == 0 ? .45f : .7f, layer == 0 ? .8f : 1f);
    }
}
