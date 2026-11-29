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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.registries.RegisterEvent;

/** Development classpath only: this package is excluded from the distributed JAR. */
@EventBusSubscriber(modid=Agristics.ID,bus=EventBusSubscriber.Bus.MOD)
public final class TestingBootstrap {
    @SubscribeEvent
    public static void registerTestSapling(RegisterEvent event) {
        if (!Boolean.getBoolean("appliedagristics.tests")) return;
        var id=PlantingCompatibilityTests.SAPLING_WITHOUT_GROWER;
        event.register(Registries.BLOCK,id,UnsupportedSapling::new);
        event.register(Registries.ITEM,id,() -> new BlockItem(BuiltInRegistries.BLOCK.get(id),new Item.Properties()));
        event.register(Registries.BLOCK, PlantingCompatibilityTests.FAILING_CROP, FailingHarvest::new);
    }

    private static final class UnsupportedSapling extends SaplingBlock {
        UnsupportedSapling() { super(null, BlockBehaviour.Properties.of()); }
    }

    private static final class FailingHarvest extends Block {
        FailingHarvest() { super(BlockBehaviour.Properties.of()); }

        @Override public java.util.List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
            throw new IllegalStateException("Test fixture: harvest provider failed");
        }
    }

    @SubscribeEvent public static void register(RegisterGameTestsEvent event) {
        if(!Boolean.getBoolean("appliedagristics.tests")) return;
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(TestingBootstrap::releaseTestStructures);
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

    private static void releaseTestStructures(net.minecraftforge.event.server.ServerStoppingEvent event) {
        // Release the disposable fixtures before chunk unloading begins.
        for(var level:event.getServer().getAllLevels())
            io.github.sudabake.appliedagristics.multiblock.PlanterStructure.levelUnloaded(
                new net.minecraftforge.event.level.LevelEvent.Unload(level));
    }
}
