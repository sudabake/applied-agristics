package io.github.sudabake.appliedagristics.testing;

import appeng.api.stacks.AEItemKey;
import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.block.*;
import io.github.sudabake.appliedagristics.biology.BioData;
import io.github.sudabake.appliedagristics.menu.MachineMenu;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public final class Alpha20Tests {
    @GameTest(template="empty",templateNamespace=Agristics.ID)
    public static void seedStorageCapsEachTypeAndPreservesLegacyCounts(GameTestHelper h) {
        var pos=new BlockPos(1,1,1);h.setBlock(pos,Agristics.SEEDS.get());SeedStorage bank=h.getBlockEntity(pos);
        long capacity=Balance.ME_SEEDS_PER_TYPE.get();
        for(int i=0;i<20;i++) {
            var key=AEItemKey.of(new ItemStack(Crops.all().get(i).getSeedsItem()));
            h.assertTrue(bank.add(key,Long.MAX_VALUE)==capacity,"Every seed type has its own capacity");
            h.assertTrue(bank.add(key,1)==0,"A full type has no remaining space");
        }
        var wheat=AEItemKey.of(new ItemStack(Items.WHEAT_SEEDS));
        var save=bank.saveWithFullMetadata(h.getLevel().registryAccess());
        var stored=save.getList("seeds",10);
        var legacy=new net.minecraft.nbt.CompoundTag();
        legacy.put("key",wheat.toTag(h.getLevel().registryAccess()));
        legacy.putLong("count",10_000_000_000L);
        stored.add(legacy);
        bank.loadWithComponents(save,h.getLevel().registryAccess());
        for(int i=0;i<20;i++) h.assertTrue(bank.count(AEItemKey.of(new ItemStack(Crops.all().get(i).getSeedsItem())))==capacity,"Every current count survives saving");
        h.assertTrue(bank.count(wheat)==10_000_000_000L,"Existing large counts survive loading");
        var inventory=h.makeMockPlayer(GameType.SURVIVAL).getInventory();
        var menu=new MachineMenu(1,inventory,bank);
        menu.page=999;
        var view=menu.createSnapshot();
        int last=view.getInt("pages")-1;
        h.assertTrue(last>0 && menu.page==last && view.getInt("page")==last,"Seed bank returns actual offset");
        menu.page=999;
        menu.receiveSnapshot(view);
        h.assertTrue(menu.page==last,"Client scrollbar follows the rows in the snapshot");
        var vault=new EssenceVault(bank.getBlockPos(),Agristics.ESSENCE_VAULT.get().defaultBlockState());
        vault.setLevel(h.getLevel());
        var other=new MachineMenu(2,inventory,vault);
        other.page=9;
        h.assertTrue(other.createSnapshot().getInt("page")==0 && other.page==0,"An empty vault resets its scrollbar");
        h.assertTrue(bank.extractFree(wheat,1,appeng.api.config.Actionable.MODULATE)==1,"Existing excess remains retrievable");
        h.succeed();
    }

    @GameTest(template="empty",templateNamespace=Agristics.ID,timeoutTicks=180)
    public static void planterHasNoDiversityBonus(GameTestHelper h) {
        var f=PlanterFixture.install(h.getLevel(),h.absolutePos(new BlockPos(2,1,1)),true);
        h.runAtTickTime(100,()->{
            var a=f.controller();var crops=Crops.all().stream().filter(c->c.getCruxBlock()==null&&c.getRequiredBiomes().isEmpty()).limit(3).toList();
            for(var crop:crops){f.seeds().add(AEItemKey.of(new ItemStack(crop.getSeedsItem())),1);a.configure(crop.getId(),true,-1);}a.step();
            for(var crop:crops) {
                h.assertTrue(Math.abs(a.tasks.get(crop.getId()).power-Balance.POWER.get())<1e-8,"Power remains the original per-crop cost");
                h.assertTrue(a.tasks.get(crop.getId()).progress==5,"Multiple species do not grant any production bonus");
            }
            var player=h.makeMockPlayer(GameType.SURVIVAL);player.getPersistentData().putBoolean("appliedagristics.hideOrdinary",true);
            var menu=new MachineMenu(1,player.getInventory(),a);
            h.assertTrue(menu.search.equals("hide_ordinary"),"Reopening restores the player's crop filter");
            var data=menu.createSnapshot();
            menu.page=3;
            menu.receiveSnapshot(data);
            h.assertTrue(menu.page==0,"Server-side filtering resets the client offset");
            h.succeed();
        });
    }
}
