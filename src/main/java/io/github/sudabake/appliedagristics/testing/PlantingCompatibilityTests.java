package io.github.sudabake.appliedagristics.testing;

import appeng.api.stacks.AEItemKey;
import io.github.sudabake.appliedagristics.Agristics;
import io.github.sudabake.appliedagristics.Balance;
import io.github.sudabake.appliedagristics.Cultivations;
import io.github.sudabake.appliedagristics.biology.BioData;
import io.github.sudabake.appliedagristics.biology.BioLootCatalog;
import io.github.sudabake.appliedagristics.block.EarlyPlanter;
import io.github.sudabake.appliedagristics.block.SeedStorage;
import io.github.sudabake.appliedagristics.network.Messages;
import appeng.api.config.Actionable;
import io.github.sudabake.appliedagristics.logic.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public final class PlantingCompatibilityTests {
    static final ResourceLocation SAPLING_WITHOUT_GROWER=ResourceLocation.fromNamespaceAndPath(Agristics.ID,"test_sapling_without_grower");
    static final ResourceLocation BAD_AGE=ResourceLocation.fromNamespaceAndPath(Agristics.ID,"test_bad_age");
    static final ResourceLocation FAILING_CROP=ResourceLocation.fromNamespaceAndPath(Agristics.ID,"test_failing_harvest");

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void nativeTreeLookupSkipsSaplingsWithoutGrowers(GameTestHelper h) {
        var seed=new ItemStack(BuiltInRegistries.ITEM.get(SAPLING_WITHOUT_GROWER));
        h.assertTrue(!seed.isEmpty(),"The unsupported sapling is present in the item registry");
        h.assertTrue(NativeTrees.find(h.getLevel(),seed)==null,
                "A sapling with custom growth can fall back to another planting provider");
        h.assertTrue(!Harvests.seed(seed, h.getLevel()), "An unsupported sapling cannot be collected as a seed");
        var broken = new ItemStack(BuiltInRegistries.ITEM.get(BAD_AGE));
        h.assertTrue(!broken.isEmpty() && !Harvests.seed(broken) && !Harvests.seed(broken, h.getLevel()),
                "Broken maturity callback does not abort menu recognition or catalog construction");
        var catalog = PlantingCatalog.serialize(h.getLevel());
        h.assertTrue(!catalog.isEmpty() && catalog.stream().map(CompoundTag.class::cast).noneMatch(tag ->
                        ItemStack.parseOptional(h.getLevel().registryAccess(), tag.getCompound("seed")).is(seed.getItem())),
                "An unsupported sapling cannot hide other crops or show up as a seed-only recipe");
        h.succeed();
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void invalidDeclaredCropFallsBackWithoutBlockingCatalog(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        var old = new ArrayList<>(manager.getRecipes());
        var recipes = new ArrayList<RecipeHolder<?>>(old);
        var seed = new ItemStack(Items.COOKIE);
        var wheat = Blocks.WHEAT.defaultBlockState()
                .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7);
        var output = List.of(new ItemStack(Items.WHEAT));
        recipes.add(new RecipeHolder<>(ResourceLocation.parse("appliedagristics:test/a_non_block_soil"),
                new PlantingRecipe(Ingredient.of(Items.COOKIE), Ingredient.of(Items.STICK), output, wheat, true, 20, false)));
        recipes.add(new RecipeHolder<>(ResourceLocation.parse("appliedagristics:test/b_missing_table"),
                new PlantingRecipe(Ingredient.of(Items.COOKIE), Ingredient.EMPTY, output, wheat, false, 20, false,
                        Optional.of(ResourceLocation.parse("appliedagristics:test/nonexistent_loot_table")))));
        recipes.add(new RecipeHolder<>(ResourceLocation.parse("appliedagristics:test/c_valid_soil"),
                new PlantingRecipe(Ingredient.of(Items.COOKIE, Items.WHEAT_SEEDS), Ingredient.of(Items.STICK, Blocks.FARMLAND.asItem()),
                        output, wheat, true, 20, false)));
        try {
            manager.replaceRecipes(recipes);
            CropSources.invalidate();
            var source = CropSources.find(level, seed);
            h.assertTrue(source != null && source.provider().endsWith("/c_valid_soil")
                    && source.networkSoil().is(Blocks.FARMLAND.asItem()), "Invalid rules must not shadow valid soil");
            var override = CropSources.find(level, new ItemStack(Items.WHEAT_SEEDS));
            h.assertTrue(override != null && override.provider().equals(source.provider()),
                    "An explicit planting recipe still overrides a working native crop");
            h.assertTrue(source.harvestNetwork(level, h.absolutePos(BlockPos.ZERO)).stream().anyMatch(drop -> drop.is(Items.WHEAT)),
                    "The selected rule can run real drops in the ME array");
            var cow = ResourceLocation.parse("minecraft:cow");
            var catalog = PlantingCatalog.serialize(level, List.of(cow)).stream()
                    .map(raw -> PlantingCatalog.decode(level.registryAccess(), (CompoundTag)raw))
                    .filter(Objects::nonNull).toList();
            var cookie = catalog.stream().filter(row -> row.seed().is(Items.COOKIE)).findFirst().orElseThrow();
            h.assertTrue(cookie.source().equals("planting") && cookie.ruleId().equals(source.provider())
                    && cookie.ticks()==20 && cookie.primary().is(Items.WHEAT) && cookie.page(0).hasRecipe(),
                    "JEI receives the exact selected recipe, primary product and base cycle");
            h.assertTrue(catalog.stream().anyMatch(row -> cow.equals(BioData.identity(row.seed()))
                    && cow.equals(BioData.identity(row.primary())) && row.source().equals("biological")
                    && !row.hasRecipe() && row.ticks()==Balance.LATE_TICKS.get()),
                    "Biological previews retain species without inventing a crafting recipe");
        } finally {
            manager.replaceRecipes(old);
            CropSources.invalidate();
        }
        h.succeed();
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID, timeoutTicks=240)
    public static void harvestFailureOnlyPausesAffectedCrop(GameTestHelper h) {
        var level = h.getLevel();
        var fixture = PlanterFixture.install(level, h.absolutePos(new BlockPos(2,1,1)), true);
        h.runAtTickTime(100, () -> {
            var manager = level.getRecipeManager();
            var old = new ArrayList<>(manager.getRecipes());
            var recipes = new ArrayList<RecipeHolder<?>>(old);
            var badSeed = new ItemStack(Items.COOKIE);
            var recipe = new PlantingRecipe(Ingredient.of(Items.COOKIE), Ingredient.of(Blocks.FARMLAND),
                    List.of(new ItemStack(Items.DIAMOND)), BuiltInRegistries.BLOCK.get(FAILING_CROP).defaultBlockState(),
                    true, 20, false);
            recipes.add(new RecipeHolder<>(ResourceLocation.parse("appliedagristics:test/failing_harvest"), recipe));
            try {
                manager.replaceRecipes(recipes);
                CropSources.invalidate();
                var planter = fixture.controller();
                var badKey = AEItemKey.of(badSeed);
                fixture.seeds().add(badKey, 1);
                fixture.seeds().add(AEItemKey.of(new ItemStack(Items.WHEAT_SEEDS)), 1);
                var badId = Cultivations.id(badSeed,level);
                var goodId = Cultivations.id(new ItemStack(Items.WHEAT_SEEDS),level);
                planter.configure(badId, true, -1);
                planter.configure(goodId, true, -1);
                var bad = planter.tasks.get(badId);
                bad.progress = 20;
                planter.tasks.get(goodId).progress = Balance.LATE_TICKS.get();
                planter.step();
                h.assertTrue(bad.status.equals("crop_error") && bad.progress >= 20 && fixture.seeds().used(badKey) == 0,
                        "Failed output retains paid progress and releases occupied seeds");
                h.assertTrue(fixture.producedCount(AEItemKey.of(new ItemStack(Items.WHEAT))) > 0
                                && fixture.producedCount(AEItemKey.of(new ItemStack(Items.DIAMOND))) == 0,
                        "The healthy task produces while the failed rule produces nothing");
                double savedWork = bad.progress;
                planter.step();
                h.assertTrue(bad.progress == savedWork && fixture.seeds().extractFree(badKey, 1, Actionable.MODULATE) == 1,
                        "Paused work is not charged repeatedly and the seed remains withdrawable");
                var early = new EarlyPlanter(h.absolutePos(new BlockPos(1,1,4)), Agristics.EARLY.get().defaultBlockState());
                early.setLevel(level);
                early.items.setStackInSlot(0, badSeed);
                early.items.setStackInSlot(1, new ItemStack(Blocks.FARMLAND));
                early.step();
                h.assertTrue(early.status.equals("crop_error") && early.items.getStackInSlot(2).isEmpty(),
                        "The same faulty loot callback pauses the basic planter");

                var repaired = new ArrayList<RecipeHolder<?>>(old);
                repaired.add(new RecipeHolder<>(ResourceLocation.parse("appliedagristics:test/fixed_harvest"),
                        new PlantingRecipe(Ingredient.of(Items.COOKIE), Ingredient.EMPTY, List.of(new ItemStack(Items.DIAMOND)),
                                Blocks.WHEAT.defaultBlockState(), false, 20, false)));
                manager.replaceRecipes(repaired);
                CropSources.reload(new net.neoforged.neoforge.event.OnDatapackSyncEvent(level.getServer().getPlayerList(), null));
                fixture.seeds().add(badKey, 1);
                planter.step();
                h.assertTrue(fixture.producedCount(AEItemKey.of(new ItemStack(Items.DIAMOND))) == 1 && bad.status.equals("growing"),
                        "Reloading a repaired rule resumes with the retained paid work");
            } finally {
                manager.replaceRecipes(old);
                CropSources.invalidate();
            }
            h.succeed();
        });
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void playerLoginKeepsResolvedCropData(GameTestHelper h) {
        var level = h.getLevel();
        var seed = new ItemStack(Items.OAK_SAPLING);
        var before = CropSources.find(level, seed);
        long generation = CropSources.generation();
        var clientManager = new RecipeManager(level.registryAccess());
        CropSources.invalidateClient(clientManager);
        h.assertTrue(before == CropSources.find(level,seed) && generation == CropSources.generation(),
                "A client recipe refresh must never invalidate the integrated server's crop generation");
        var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "CropCacheTest"),
                net.minecraft.server.level.ClientInformation.createDefault());
        CropSources.reload(new net.neoforged.neoforge.event.OnDatapackSyncEvent(level.getServer().getPlayerList(), player));
        h.assertTrue(before != null && before == CropSources.find(level, seed) && generation == CropSources.generation(),
                "Joining as a single player reuses the resolved data");
        CropSources.reload(new net.neoforged.neoforge.event.OnDatapackSyncEvent(level.getServer().getPlayerList(), null));
        h.assertTrue(before != CropSources.find(level, seed) && generation != CropSources.generation(),
                "Reloading all datapacks invalidates the resolved data");
        h.succeed();
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void seedVaultKeepsLegacyOverflowAndSpecies(GameTestHelper h) {
        var pos = new BlockPos(1,1,1);
        h.setBlock(pos, Agristics.SEEDS.get());
        SeedStorage vault = h.getBlockEntity(pos);
        var registries = h.getLevel().registryAccess();
        var cow = AEItemKey.of(BioData.withIdentity(Agristics.BIO_SEED.get(), ResourceLocation.parse("minecraft:cow")));
        var pig = AEItemKey.of(BioData.withIdentity(Agristics.BIO_SEED.get(), ResourceLocation.parse("minecraft:pig")));
        var legacy = vault.saveWithFullMetadata(registries);
        var seeds = new ListTag();
        for (var seed : Map.of(cow, 800L, pig, 32L).entrySet()) {
            var entry = new CompoundTag();
            entry.put("key", seed.getKey().toTag(registries));
            entry.putLong("count", seed.getValue());
            seeds.add(entry);
        }
        legacy.put("seeds", seeds);
        legacy.putBoolean("autoCollect", true);
        long previous = Balance.ME_SEEDS_PER_TYPE.get();
        try {
            Balance.ME_SEEDS_PER_TYPE.set(256L);
            vault.loadWithComponents(legacy, registries);
            h.assertTrue(vault.count(cow) == 800 && vault.count(pig) == 32 && vault.add(cow, 1) == 0,
                    "Legacy quantities and variant keys survive; only new insertion is capped");
            h.assertTrue(vault.extractFree(cow, 550, Actionable.MODULATE) == 550 && vault.add(cow, 10) == 6,
                    "Removing old stock reopens only the remaining capacity");
            vault.loadWithComponents(vault.saveWithFullMetadata(registries), registries);
            h.assertTrue(vault.count(cow) == 256 && vault.count(pig) == 32,
                    "Each biological species round-trips independently");
        } finally {
            Balance.ME_SEEDS_PER_TYPE.set(previous);
        }
        h.succeed();
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void largeCatalogUsesDecodablePages(GameTestHelper h) {
        var planting = new ListTag();
        for (int i = 0; i < 1500; i++) {
            var row = new CompoundTag();
            row.putInt("order", i);
            row.putString("representative_item_data", "data".repeat(256));
            planting.add(row);
        }
        h.assertTrue(planting.sizeInBytes() > 2 * 1024 * 1024, "Fixture exceeds the single-packet NBT budget");
        var pages = BioLootCatalog.splitCatalog(new ListTag(), planting);
        h.assertTrue(pages.size() > 1, "Pages are bounded by decoded size");
        int index = 0;
        for (int i = 0; i < pages.size(); i++) {
            var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
            try {
                Messages.BiologicalCatalog.CODEC.encode(buffer, new Messages.BiologicalCatalog(pages.get(i)));
                var page = Messages.BiologicalCatalog.CODEC.decode(buffer).data();
                h.assertTrue(page.getInt("page") == i && page.getBoolean("last") == (i == pages.size()-1),
                        "Pages preserve their sequence and completion marker");
                for (var raw : page.getList("planting", Tag.TAG_COMPOUND))
                    h.assertTrue(((CompoundTag) raw).getInt("order") == index++, "Rows remain ordered");
            } finally { buffer.release(); }
        }
        h.assertTrue(index == planting.size(), "Every catalog row survives the network codec");
        h.succeed();
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void nativeAndModdedSaplingsUseTheirActualTreeDefinitions(GameTestHelper h) {
        var names=new LinkedHashSet<>(List.of("minecraft:oak_sapling","occultism:otherworld_sapling",
                "ars_nouveau:green_archwood_sapling","ars_nouveau:blue_archwood_sapling",
                "ars_nouveau:red_archwood_sapling","ars_nouveau:purple_archwood_sapling"));
        for(var item:BuiltInRegistries.ITEM)
            if(item instanceof BlockItem block && block.getBlock() instanceof SaplingBlock sapling
                    && ((io.github.sudabake.appliedagristics.mixin.SaplingAccessor)sapling).agristicsTreeGrower()!=null)
                names.add(BuiltInRegistries.ITEM.getKey(item).toString());
        var tested=new ArrayList<String>();
        var pos=h.absolutePos(new BlockPos(1,1,1));
        var before=h.getLevel().getBlockState(pos);
        for(var name:names) {
            var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name)).orElse(null);
            if(item==null) continue;
            var seed=new ItemStack(item);
            var source=CropSources.find(h.getLevel(),seed);
            h.assertTrue(source!=null && source.ticks()==2400 && source.maximumBatch()==64,
                    "Native tree definitions resolve without requiring another growing-machine mod: "+name);
            if(name.equals("occultism:otherworld_sapling_natural"))
                h.assertTrue(source.product().is(Items.OAK_LOG),"Uncovered-state loot rules replace the disguised natural trunk item");
            h.assertTrue(Harvests.seed(seed,h.getLevel()) && source.canGrow(h.getLevel(),pos,Harvests.networkSoil()),
                    "The seed bank and basic planter accept the same identified tree: "+name);
            long logs=0;
            for(int sample=0;sample<64;sample++)
                for(var drop:source.harvestNetwork(h.getLevel(),pos))
                    if(drop.is(source.product().getItem())) logs+=drop.getCount();
            h.assertTrue(logs>=64 && logs<=256 && h.getLevel().getBlockState(pos)==before,
                    "Tree harvests provide one to four actual logs without placing blocks: "+name);
            tested.add(name+" -> "+BuiltInRegistries.ITEM.getKey(source.product().getItem()));
        }
        h.assertTrue(NativeTrees.find(h.getLevel(),new ItemStack(Items.OAK_SAPLING))!=null,
                "The generic tree reader handles the vanilla TreeGrower format too");
        com.mojang.logging.LogUtils.getLogger().info("TREE_COMPATIBILITY_PASSED {}",tested);
        h.succeed();
    }

    @GameTest(template="empty", templateNamespace=Agristics.ID)
    public static void allLoadedExternalPlantingInputsReachSharedCatalogAndSeedRecognition(GameTestHelper h) {
        var seeds=ImportedPlanting.seeds(h.getLevel());
        var allInputs=new ArrayList<>(seeds);
        var ops=h.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        for(var holder:h.getLevel().getRecipeManager().getRecipes()) {
            var type=BuiltInRegistries.RECIPE_SERIALIZER.getKey(holder.value().getSerializer()).toString();
            if(!type.equals("immersiveengineering:cloche") && !type.equals("mekmm:planting")) continue;
            var json=net.minecraft.world.item.crafting.Recipe.CODEC.encodeStart(ops,holder.value()).getOrThrow().getAsJsonObject();
            var input=net.minecraft.world.item.crafting.Ingredient.CODEC_NONEMPTY.parse(ops,
                    json.get(type.equals("mekmm:planting")?"item_input":"input")).getOrThrow();
            allInputs.addAll(Arrays.asList(input.getItems()));
        }
        var catalog=PlantingCatalog.serialize(h.getLevel());
        var listed=new HashSet<AEItemKey>();
        for(var raw:catalog) listed.add(AEItemKey.of(ItemStack.parseOptional(h.getLevel().registryAccess(),
                ((net.minecraft.nbt.CompoundTag)raw).getCompound("seed"))));
        for(var seed:allInputs) {
            h.assertTrue(Harvests.seed(seed,h.getLevel()),"Every loaded external recipe input is accepted: "+seed);
            h.assertTrue(listed.contains(AEItemKey.of(seed)),"JEI lists every recognized external recipe input: "+seed);
        }
        if(net.neoforged.fml.ModList.get().isLoaded("farmersdelight")) {
            var tomatoSeed = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("farmersdelight:tomato_seeds")));
            var tomato = BuiltInRegistries.ITEM.get(ResourceLocation.parse("farmersdelight:tomato"));
            var rotten = BuiltInRegistries.ITEM.get(ResourceLocation.parse("farmersdelight:rotten_tomato"));
            for (var crop : List.of("tomato_seeds", "cabbage_seeds", "onion")) {
                var seed = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("farmersdelight:" + crop)));
                var selected = CropSources.find(h.getLevel(), seed);
                h.assertTrue(selected == null && !Cultivations.nativeProduct(seed, h.getLevel()).isEmpty(),
                        "Imported recipes must not replace Farmer's Delight native loot for " + crop
                                + " (selected " + CropSources.provider(h.getLevel(), seed) + ")");
            }
            var product = Cultivations.seed(tomatoSeed,h.getLevel(),BlockPos.ZERO);
            h.assertTrue(product != null && product.essenceStack().is(tomato),
                    "Stock targets must track tomatoes, not the rare rotten tomato byproduct");
            var preview = catalog.stream().map(raw -> PlantingCatalog.decode(h.getLevel().registryAccess(), (CompoundTag)raw))
                    .filter(row -> row != null && row.seed().is(tomatoSeed.getItem())).findFirst().orElseThrow();
            h.assertTrue(preview.primary().is(tomato) && preview.outputs().stream().anyMatch(stack -> stack.is(rotten)),
                    "JEI keeps rotten tomatoes as a possible drop without selecting them as the primary product");
        }
        if(net.neoforged.fml.ModList.get().isLoaded("immersiveengineering")) {
            var hemp=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:seed")));
            var imported=ImportedPlanting.find(h.getLevel(),hemp);
            h.assertTrue(imported!=null && imported.ticks()==800
                    && BuiltInRegistries.ITEM.getKey(imported.product().getItem()).toString().equals("immersiveengineering:hemp_fiber"),
                    "The live cloche recipe retains its actual input, output and processing time");
        }
        if(net.neoforged.fml.ModList.get().isLoaded("mekmm")) {
            var imported=ImportedPlanting.find(h.getLevel(),new ItemStack(Items.OAK_SAPLING));
            h.assertTrue(imported!=null && imported.product().is(Items.OAK_LOG)
                    && CropSources.find(h.getLevel(),new ItemStack(Items.OAK_SAPLING)).ticks()==2400,
                    "MekMM recipes are read while built-in tree balance keeps priority");
        }
        com.mojang.logging.LogUtils.getLogger().info("EXTERNAL_PLANTING_COMPATIBILITY_PASSED recipeInputs={} distinctSeeds={} catalog={}",
                seeds.size(),seeds.stream().map(AEItemKey::of).distinct().count(),catalog.size());
        h.succeed();
    }
}
