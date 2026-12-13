package io.github.sudabake.appliedagristics.testing;

import io.github.sudabake.appliedagristics.Agristics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Development classpath only: this package is excluded from the distributed JAR. */
@EventBusSubscriber(modid=Agristics.ID,bus=EventBusSubscriber.Bus.MOD)
public final class TestingBootstrap {
    @SubscribeEvent
    public static void registerTestSapling(RegisterEvent event) {
        if (!Boolean.getBoolean("appliedagristics.tests")) return;
        var id=PlantingCompatibilityTests.SAPLING_WITHOUT_GROWER;
        event.register(Registries.BLOCK,id,() -> new SaplingBlock(null,BlockBehaviour.Properties.of()));
        event.register(Registries.ITEM,id,() -> new BlockItem(BuiltInRegistries.BLOCK.get(id),new Item.Properties()));
        var badAge = PlantingCompatibilityTests.BAD_AGE;
        event.register(Registries.BLOCK, badAge, () -> new net.minecraft.world.level.block.CropBlock(BlockBehaviour.Properties.of()) {
            @Override public BlockState getStateForAge(int age) {
                throw new IllegalStateException("Test fixture: invalid maturity callback");
            }
        });
        event.register(Registries.ITEM, badAge, () -> new BlockItem(BuiltInRegistries.BLOCK.get(badAge), new Item.Properties()));
        event.register(Registries.BLOCK, PlantingCompatibilityTests.FAILING_CROP, () -> new Block(BlockBehaviour.Properties.of()) {
            @Override public java.util.List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
                throw new IllegalStateException("Test fixture: harvest provider failed");
            }
        });
    }

    @SubscribeEvent public static void register(RegisterGameTestsEvent event) {
        if(!Boolean.getBoolean("appliedagristics.tests")) return;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TestingBootstrap::releaseTestStructures);
        if (Boolean.getBoolean("appliedagristics.storageRepro")) {
            event.register(OutputAndStorageTests.class);
            return;
        }
        if (System.getProperty("appliedagristics.benchmark") != null) {
            event.register(PlanterPerformanceTest.class);
            return;
        }
        event.register(AgristicsGameTests.class);event.register(BiologyGameTests.class);
        event.register(UniversalSeedGameTests.class);event.register(MultiblockGameTests.class);
        event.register(RemainingWorkGameTests.class);event.register(RevisionGameTests.class);
        event.register(AuditRegressionTests.class);event.register(DeepReviewTests.class);
        event.register(Alpha18Tests.class);event.register(Alpha19Tests.class);event.register(Alpha20Tests.class);
        event.register(ReviewRegressionTests.class);
        event.register(WordUpdateTests.class);
        event.register(InteractionRevisionTests.class);
        event.register(VideoDemoTests.class);
        event.register(CropStorageTests.class);
        event.register(NextPhaseTests.class);
        event.register(ReferenceAdoptionTests.class);
        event.register(MEBiologyTests.class);
        event.register(UIUnificationTests.class);
        event.register(JdteBatchTests.class);
        event.register(CultivationRevisionTests.class);
        event.register(HarvestEstimateTests.class);
        event.register(OutputAndStorageTests.class);
        event.register(PlantingCompatibilityTests.class);
        event.register(FeedbackGameTests.class);
    }

    private static void releaseTestStructures(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        // Release the disposable fixtures before chunk unloading begins.
        for(var level:event.getServer().getAllLevels())
            io.github.sudabake.appliedagristics.multiblock.PlanterStructure.levelUnloaded(
                new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
    }
}
