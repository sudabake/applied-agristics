package io.github.sudabake.appliedagristics.block;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** Native AE processing IO, acceleration slots and result delivery shared by the two processors. */
public abstract class AEProcessingMachine extends GridMachine
    implements AltarControls, appeng.api.implementations.blockentities.ICraftingMachine {
  protected final int outputSlot;
  private final int firstUpgrade;
  private final int[] sides = {1, 1, 1, 1, 1, 1};
  protected boolean autoOutput;
  protected boolean craftingDelivery;

  protected AEProcessingMachine(
      BlockEntityType<?> type,
      BlockPos pos,
      BlockState state,
      int slots,
      int outputSlot,
      int firstUpgrade) {
    super(type, pos, state, slots);
    this.outputSlot = outputSlot;
    this.firstUpgrade = firstUpgrade;
  }

  @Override
  protected int slotLimit(int slot) {
    return slot >= firstUpgrade ? 1 : 64;
  }

  protected final boolean isAcceleration(ItemStack stack) {
    return stack.is(appeng.core.definitions.AEItems.SPEED_CARD.asItem());
  }

  @Override
  public int accelerationCards() {
    int count = 0;
    for (int slot = firstUpgrade; slot < firstUpgrade + 4; slot++)
      if (isAcceleration(items.getStackInSlot(slot))) count++;
    return count;
  }

  public final boolean insertAcceleration(ItemStack held, boolean simulate) {
    if (!isAcceleration(held)) return false;
    for (int slot = firstUpgrade; slot < firstUpgrade + 4; slot++)
      if (items.getStackInSlot(slot).isEmpty()) {
        if (!simulate) items.setStackInSlot(slot, held.copyWithCount(1));
        return true;
      }
    return false;
  }

  public final int speed() {
    return 1 << accelerationCards();
  }

  @Override
  public final void configureSide(int side, int mode) {
    if (side >= 0 && side < 6 && mode >= 0 && mode <= 3) {
      // All faces accept input. Bit 2 enables output on the selected face.
      sides[side] = (mode & 2) == 0 ? 1 : 3;
      setChanged();
      invalidateCapabilities();
    }
  }

  @Override
  public final int sideMode(int side) {
    return sides[side];
  }

  @Override
  public final void toggleAutoOutput() {
    autoOutput = !autoOutput;
    setChanged();
  }

  protected final void deliverOutput() {
    if (!(autoOutput || craftingDelivery) || items.getStackInSlot(outputSlot).isEmpty()) return;
    exportOutput();
    if (craftingDelivery && items.getStackInSlot(outputSlot).isEmpty()) {
      craftingDelivery = false;
      setChanged();
    }
  }

  @Override
  public appeng.api.implementations.blockentities.PatternContainerGroup getCraftingMachineInfo() {
    return new appeng.api.implementations.blockentities.PatternContainerGroup(
        AEItemKey.of(new ItemStack(getBlockState().getBlock())), getDisplayName(), List.of());
  }

  public ResourceHandler<ItemResource> automation(Direction side) {
    return automationSlots(0, outputSlot + 1,
        (slot, stack) -> slot < outputSlot && items.isItemValid(slot, stack) && items.getStackInSlot(outputSlot).isEmpty(),
        slot -> slot == outputSlot && (side == null || (sides[side.ordinal()] & 2) != 0));
  }

  protected final void exportOutput() {
    var output = items.getStackInSlot(outputSlot);
    if (output.isEmpty()) return;
    var grid = getMainNode().getGrid();
    if (craftingDelivery) {
      if (grid != null && getMainNode().isActive()) {
        long accepted =
            grid.getStorageService()
                .getInventory()
                .insert(
                    AEItemKey.of(output),
                    output.getCount(),
                    Actionable.MODULATE,
                    IActionSource.ofMachine(this));
        items.extractItem(outputSlot, (int) accepted, false);
      }
      return;
    }
    if (!autoOutput) return;
    for (var side : Direction.values()) {
      if (sides[side.ordinal()] != 2 && sides[side.ordinal()] != 3) continue;
      var pos = worldPosition.relative(side);
      if (!level.hasChunkAt(pos)) continue;
      var target = level.getCapability(Capabilities.Item.BLOCK, pos, side.getOpposite());
      if (target == null) continue;
      transferTo(automation(side), outputSlot, target, false);
      if (items.getStackInSlot(outputSlot).isEmpty()) return;
    }
  }

  @Override
  protected void saveAdditional(ValueOutput output) {
    super.saveAdditional(output);
    output.putBoolean("autoOutput", autoOutput);
    output.putBoolean("craftingDelivery", craftingDelivery);
    output.putIntArray("sides", sides);
  }

  @Override
  protected void loadAdditional(ValueInput input) {
    super.loadAdditional(input);
    autoOutput = input.getBooleanOr("autoOutput", false);
    craftingDelivery = input.getBooleanOr("craftingDelivery", false);
    var modes = input.getIntArray("sides").orElseGet(() -> new int[0]);
    if (modes.length == 6)
      for (int side = 0; side < 6; side++) sides[side] = (Math.clamp(modes[side], 0, 3) & 2) == 0 ? 1 : 3;
  }

  @Override
  public CompoundTag snapshot(int page, String search) {
    var tag = super.snapshot(page, search);
    tag.putBoolean("autoOutput", autoOutput);
    tag.putIntArray("sides", sides);
    tag.putInt("acceleration", accelerationCards());
    return tag;
  }
}
