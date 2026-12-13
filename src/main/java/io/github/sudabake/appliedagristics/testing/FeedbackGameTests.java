package io.github.sudabake.appliedagristics.testing;

import io.github.sudabake.appliedagristics.Agristics;
import io.github.sudabake.appliedagristics.Balance;
import io.github.sudabake.appliedagristics.block.EarlyPlanter;
import io.github.sudabake.appliedagristics.block.NetworkPlanter;
import io.github.sudabake.appliedagristics.multiblock.ArrayConstruction;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public final class FeedbackGameTests {
    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void legacyConfigMigratesWithoutLosingValues(GameTestHelper helper) {
        var config=com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        config.set("earlyCycleTicks",340);
        config.set("networkCycleTicks",440);
        config.set("agriculturalArray",config.createSubConfig());
        config.set("agriculturalArray.networkCycleTicks",600);
        config.set("cacheNetworkLoot",false);
        Balance.SPEC.correct(config);
        helper.assertTrue(config.getInt("basicPlanter.earlyCycleTicks")==340
                && config.getInt("agriculturalArray.networkCycleTicks")==600
                && Boolean.FALSE.equals(config.get("performance.cacheNetworkLoot"))
                && Long.valueOf(256L).equals(config.get("storage.meSeedsPerType"))
                && Long.valueOf(-1L).equals(config.get("storage.cropVaultCapacity"))
                && !config.contains("earlyCycleTicks"),"Categorized settings preserve legacy edits and prefer explicit grouped overrides");
        helper.succeed();
    }
    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void buildMinimumWithMaterials(GameTestHelper helper) {
        var pos=new BlockPos(2,2,2);
        helper.setBlock(pos,Agristics.NETWORK.get());
        NetworkPlanter controller=helper.getBlockEntity(pos);
        var player=player(helper,false);
        player.setPos(controller.getBlockPos().getCenter().add(0,0,-2));
        var bag=player.getInventory();
        bag.add(new ItemStack(Agristics.PLANTER_FRAME.get(),30));
        bag.add(new ItemStack(Agristics.CULTIVATION_CHAMBER.get(),2));
        bag.add(new ItemStack(Agristics.NETWORK_ACCESS.get()));
        bag.add(new ItemStack(Agristics.INPUT_PORT.get()));
        ArrayConstruction.build(controller,player);
        helper.assertTrue(!controller.structure.formed() && bag.countItem(Agristics.PLANTER_FRAME.get().asItem())==30,
                "Missing output leaves the structure and stock unchanged");
        bag.add(new ItemStack(Agristics.OUTPUT_PORT.get()));
        ArrayConstruction.build(controller,player);
        helper.assertTrue(controller.structure.formed() && controller.structure.speedModules()==0
                && bag.countItem(Agristics.PLANTER_FRAME.get().asItem())==0,"Survival forms the minimum build and consumes resources");
        helper.succeed();
    }

    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void creativeBuildHasAllUpgrades(GameTestHelper helper) {
        var pos=new BlockPos(2,2,2);
        helper.setBlock(pos,Agristics.NETWORK.get());
        NetworkPlanter controller=helper.getBlockEntity(pos);
        var player=player(helper,true);
        player.setPos(controller.getBlockPos().getCenter().add(0,0,-2));
        ArrayConstruction.build(controller,player);
        helper.assertTrue(controller.structure.formed() && controller.structure.speedModules()==4
                && controller.structure.parallelModules()==4 && controller.structure.conversion()
                && controller.structure.vaults().size()==1 && controller.structure.seeds().size()==1,
                "Creative uses the full upgraded example");
        helper.succeed();
    }

    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void assemblySkipsLoadedStorage(GameTestHelper helper) {
        var pos=new BlockPos(2,2,2);
        helper.setBlock(pos,Agristics.NETWORK.get());
        NetworkPlanter controller=helper.getBlockEntity(pos);
        var player=player(helper,false);
        player.setPos(controller.getBlockPos().getCenter().add(0,0,-2));
        var bag=player.getInventory();
        var bank=new io.github.sudabake.appliedagristics.block.SeedStorage(controller.getBlockPos().above(6),Agristics.SEEDS.get().defaultBlockState());
        var vault=new io.github.sudabake.appliedagristics.block.EssenceVault(controller.getBlockPos().above(7),Agristics.ESSENCE_VAULT.get().defaultBlockState());
        bank.setLevel(helper.getLevel()); vault.setLevel(helper.getLevel());
        bank.add(appeng.api.stacks.AEItemKey.of(new ItemStack(Items.WHEAT_SEEDS)),37);
        vault.storeProduced(appeng.api.stacks.AEItemKey.of(new ItemStack(Items.WHEAT)),1234,false);
        var a=new ItemStack(Agristics.SEEDS.get());
        var b=new ItemStack(Agristics.ESSENCE_VAULT.get());
        bank.saveToItem(a,helper.getLevel().registryAccess());
        vault.saveToItem(b,helper.getLevel().registryAccess());
        bag.setItem(0,a.copy()); bag.setItem(1,b.copy());
        bag.add(new ItemStack(Agristics.PLANTER_FRAME.get(),30));
        bag.add(new ItemStack(Agristics.CULTIVATION_CHAMBER.get(),2));
        bag.add(new ItemStack(Agristics.NETWORK_ACCESS.get()));
        ArrayConstruction.build(controller,player);
        helper.assertTrue(!controller.structure.formed() && bag.countItem(Agristics.PLANTER_FRAME.get().asItem())==30,
                "Having only loaded storage must leave the world and inventory untouched");
        bag.add(new ItemStack(Agristics.SEEDS.get()));
        bag.add(new ItemStack(Agristics.ESSENCE_VAULT.get()));
        ArrayConstruction.build(controller,player);
        helper.assertTrue(controller.structure.formed() && ItemStack.matches(a,bag.getItem(0)) && ItemStack.matches(b,bag.getItem(1))
                && bag.countItem(Agristics.SEEDS.get().asItem())==1 && bag.countItem(Agristics.ESSENCE_VAULT.get().asItem())==1,
                "Plain blocks may be consumed but both filled blocks survive with their exact data");
        helper.succeed();
    }

    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void creativeTransfersRespectRealSlots(GameTestHelper h) {
        var f=PlanterFixture.install(h.getLevel(),h.absolutePos(new BlockPos(2,1,1)),true);
        var key=appeng.api.stacks.AEItemKey.of(new ItemStack(Items.WHEAT_SEEDS));
        var player=player(h,true);
        player.getAbilities().instabuild=true;
        var bag=player.getInventory();
        for(int i=0;i<36;i++) bag.setItem(i,new ItemStack(Items.STONE,64));
        f.seeds().add(key,37);
        f.seeds().withdraw(key,player);
        h.assertTrue(f.seeds().count(key)==37 && bag.countItem(Items.WHEAT_SEEDS)==0,"Full bags cannot discard seed withdrawals");
        bag.setItem(8,new ItemStack(Items.WHEAT_SEEDS,60));
        f.seeds().withdraw(key,player);
        h.assertTrue(f.seeds().count(key)==33 && bag.countItem(Items.WHEAT_SEEDS)==64,"Only four seeds fit");
        var pos=f.vault().getBlockPos();
        f.vault().storeProduced(appeng.api.stacks.AEItemKey.of(new ItemStack(Items.WHEAT)),999,false);
        player.setPos(pos.getCenter().add(0,0,-2));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,appeng.core.definitions.AEItems.CERTUS_QUARTZ_WRENCH.stack());
        player.setShiftKeyDown(true);
        var hit=new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),net.minecraft.core.Direction.NORTH,pos,false);
        for(int attempt=0;attempt<2;attempt++) {
            var event=new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player,net.minecraft.world.InteractionHand.MAIN_HAND,pos,hit);
            io.github.sudabake.appliedagristics.block.MachineWrench.wrench(event);
            if (attempt==0) {
                h.assertTrue(event.isCanceled() && h.getLevel().getBlockEntity(pos)==f.vault(),"A full creative inventory must not destroy the loaded vault");
                bag.setItem(12,ItemStack.EMPTY);
            }
        }
        h.assertTrue(h.getLevel().isEmptyBlock(pos) && bag.getItem(12).is(Agristics.ESSENCE_VAULT.get().asItem())
                && bag.getItem(12).has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA),"Dismantling resumes with one open slot");
        h.succeed();
    }

    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void releasedWallWakesWaitingArray(GameTestHelper h) {
        var level=h.getLevel();
        var first=h.absolutePos(new BlockPos(2,1,1));
        var active=PlanterFixture.install(level,first,false).controller();
        var other=first.south(4);
        for (int y=0;y<4;y++) for(int x=-1;x<=1;x++) for(int z=0;z<2;z++) {
            var block=x==0 && z==1 && y>0 && y<3 ? Agristics.CULTIVATION_CHAMBER.get() : Agristics.PLANTER_FRAME.get();
            level.setBlockAndUpdate(other.offset(x,y-1,-z),block.defaultBlockState());
        }
        level.setBlockAndUpdate(other,Agristics.NETWORK.get().defaultBlockState().setValue(
                io.github.sudabake.appliedagristics.block.PlanterPartBlock.FACING,net.minecraft.core.Direction.SOUTH));
        level.setBlockAndUpdate(other.east(),Agristics.NETWORK_ACCESS.get().defaultBlockState());
        level.setBlockAndUpdate(other.west(),Agristics.INPUT_PORT.get().defaultBlockState());
        level.setBlockAndUpdate(other.below(),Agristics.OUTPUT_PORT.get().defaultBlockState());
        var waiting=(NetworkPlanter)level.getBlockEntity(other);
        h.assertTrue(active.structure.formed() && waiting.structure.status().equals("structure_overlap"),"A shared wall must have exactly one owner");
        level.setBlockAndUpdate(first.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(!active.structure.formed() && waiting.structure.formed(),"Releasing distant cells wakes the waiting owner");
        h.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, boolean creative) {
        var level=helper.getLevel();
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Array Test");
        return new ServerPlayer(level.getServer(),level,profile,ClientInformation.createDefault()) {
            @Override public boolean isCreative() { return creative; }
            @Override public void sendSystemMessage(Component message) {}
        };
    }

    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void basicPlanterShowsCompletionWhenHarvestAppears(GameTestHelper helper) {
        var pos=new BlockPos(2,2,2);
        helper.setBlock(pos,Agristics.EARLY.get());
        EarlyPlanter planter=helper.getBlockEntity(pos);
        planter.items.setStackInSlot(0,new ItemStack(Items.WHEAT_SEEDS));
        planter.items.setStackInSlot(1,new ItemStack(Blocks.FARMLAND));
        long earlySteps=(Balance.EARLY_TICKS.get()+19)/20;
        for (long i=1;i<earlySteps;i++) planter.step();
        helper.assertTrue(planter.snapshot(0,"").getInt("progress")<1000 && planter.items.getStackInSlot(2).isEmpty(),
                "The final pre-harvest state has no harvest");
        planter.step();
        helper.assertTrue(planter.harvestFlash() && planter.snapshot(0,"").getInt("progress")==1000
                && !planter.items.getStackInSlot(2).isEmpty(),"The completed visual accompanies committed output");
        helper.succeed();
    }
}
