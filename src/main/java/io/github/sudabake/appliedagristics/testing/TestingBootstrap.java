package io.github.sudabake.appliedagristics.testing;

import io.github.sudabake.appliedagristics.Agristics;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
@EventBusSubscriber(modid=Agristics.ID)
public final class TestingBootstrap {
    @SubscribeEvent
    public static void registerTestSapling(RegisterEvent event) {
        if (!Boolean.getBoolean("appliedagristics.tests")) return;
        var id=PlantingCompatibilityTests.SAPLING_WITHOUT_GROWER;
        event.register(Registries.BLOCK,id,() -> new SaplingBlock(null,BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id))));
        event.register(Registries.ITEM,id,() -> new BlockItem(BuiltInRegistries.BLOCK.getValue(id),new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))));
        event.register(Registries.BLOCK, PlantingCompatibilityTests.FAILING_CROP, () -> new Block(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, PlantingCompatibilityTests.FAILING_CROP))) {
            @Override public java.util.List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
                throw new IllegalStateException("Test fixture: harvest provider failed");
            }
        });
    }

    private static final Identifier STRUCTURE = Identifier.fromNamespaceAndPath(Agristics.ID, "empty");
    private static final List<Class<?>> SUITES = List.of(
            AgristicsGameTests.class, BiologyGameTests.class, UniversalSeedGameTests.class,
            MultiblockGameTests.class, RemainingWorkGameTests.class, RevisionGameTests.class,
            AuditRegressionTests.class, DeepReviewTests.class, Alpha18Tests.class,
            Alpha19Tests.class, Alpha20Tests.class, ReviewRegressionTests.class,
            WordUpdateTests.class, InteractionRevisionTests.class, VideoDemoTests.class,
            CropStorageTests.class, NextPhaseTests.class, ReferenceAdoptionTests.class,
            MEBiologyTests.class, UIUnificationTests.class, JdteBatchTests.class,
            CultivationRevisionTests.class, HarvestEstimateTests.class, OutputAndStorageTests.class,
            PlantingCompatibilityTests.class, FeedbackGameTests.class);

    private static List<Method> tests() {
        var suites = Boolean.getBoolean("appliedagristics.storageRepro") ? List.of(OutputAndStorageTests.class)
                : System.getProperty("appliedagristics.benchmark") != null ? List.of(PlanterPerformanceTest.class) : SUITES;
        return suites.stream().flatMap(suite -> Arrays.stream(suite.getDeclaredMethods()))
                .filter(method -> method.isAnnotationPresent(AgristicsTest.class))
                .sorted(Comparator.comparing(method -> testId(method).toString()))
                .toList();
    }

    private static Identifier testId(Method test) {
        var name = test.getDeclaringClass().getSimpleName() + "/" + test.getName();
        return Identifier.fromNamespaceAndPath(Agristics.ID, name.toLowerCase(java.util.Locale.ROOT));
    }

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        if (!Boolean.getBoolean("appliedagristics.tests") || !event.getRegistryKey().equals(Registries.TEST_FUNCTION)) return;
        for (var test : tests()) {
            event.register(Registries.TEST_FUNCTION, testId(test), () -> helper -> {
                try {
                    test.invoke(null, helper);
                } catch (InvocationTargetException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new IllegalStateException(test.getName(), cause);
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException(test.getName(), exception);
                }
            });
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TestingBootstrap::releaseTestStructures);
    }

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        if (!Boolean.getBoolean("appliedagristics.tests")) return;
        var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(Agristics.ID, "default"));
        for (var test : tests()) {
            var id = testId(test);
            var data = new TestData<>(environment, STRUCTURE, test.getAnnotation(AgristicsTest.class).value(), 0, true);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
    }

    private static void releaseTestStructures(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        // Release the disposable fixtures before chunk unloading begins.
        for(var level:event.getServer().getAllLevels())
            io.github.sudabake.appliedagristics.multiblock.PlanterStructure.levelUnloaded(
                new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
    }
}
