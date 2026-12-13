package io.github.sudabake.appliedagristics.block;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Inventory.add discards excess in creative mode. Only count real main-inventory writes. */
public final class PlayerTransfers {
    private PlayerTransfers() {}

    public static int insert(Player player, ItemStack offered, boolean simulate) {
        var inventory=player.getInventory();
        int left=offered.getCount();
        int limit=Math.min(offered.getMaxStackSize(),inventory.getMaxStackSize());
        for (int pass=0;pass<2 && left>0;pass++) {
            for (int i=0;i<36 && left>0;i++) {
                var existing=inventory.getItem(i);
                if (existing.isEmpty()!=(pass==1)) continue;
                if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing,offered)) continue;
                int accepted=Math.min(left,limit-existing.getCount());
                if (accepted<=0) continue;
                if (!simulate) inventory.setItem(i,offered.copyWithCount(existing.getCount()+accepted));
                left-=accepted;
            }
        }
        if (!simulate && left<offered.getCount()) inventory.setChanged();
        return offered.getCount()-left;
    }
}
