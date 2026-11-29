package io.github.sudabake.appliedagristics.block;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import java.util.function.BiPredicate;
import java.util.function.IntPredicate;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import io.github.sudabake.appliedagristics.menu.MachineMenu;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

public abstract class MachineEntity extends BlockEntity implements MenuProvider {
    public final ItemStackHandler items;
    private final MachineInventory inventory;
    private final int inventorySize;
    public String status = "idle";
    private boolean workingVisual;
    public boolean workingVisual() { return workingVisual; }
    public void updateWorkVisual() {
        boolean next=status.equals("growing") || status.equals("culturing");
        if (workingVisual==next) return;
        workingVisual=next;
        if (level!=null && !level.isClientSide()) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { var tag=new CompoundTag(); tag.putBoolean("working",workingVisual); return tag; }
    @Override public void handleUpdateTag(ValueInput input) { workingVisual=input.getBooleanOr("working", false); }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() { return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(net.minecraft.network.Connection connection, ValueInput input) { handleUpdateTag(input); }
    protected MachineEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slots) {
        super(type, pos, state); inventorySize = slots;
        inventory = new MachineInventory(slots);
        items = inventory;
    }

    private final class MachineInventory extends ItemStackHandler {
        private final java.util.Map<Integer, SnapshotJournal<ItemStack>> journals = new java.util.HashMap<>();

        MachineInventory(int slots) { super(slots); }

        void loadSlot(int slot, ItemStack stack) { stacks.set(slot, stack); }

        void update(int slot, ItemStack stack, TransactionContext transaction) {
            journals.computeIfAbsent(slot, index -> new SnapshotJournal<>() {
                @Override protected ItemStack createSnapshot() { return stacks.get(index).copy(); }
                @Override protected void revertToSnapshot(ItemStack snapshot) { stacks.set(index, snapshot); }
                @Override protected void onRootCommit(ItemStack previous) {
                    if (!ItemStack.matches(previous, stacks.get(index))) onContentsChanged(index);
                }
            }).updateSnapshots(transaction);
            stacks.set(slot, stack);
        }
            @Override public boolean isItemValid(int slot, net.minecraft.world.item.ItemStack stack) { return valid(slot, stack); }
            @Override public int getSlotLimit(int slot) { return MachineEntity.this.slotLimit(slot); }
            @Override protected void onContentsChanged(int slot) { MachineEntity.this.inventoryChanged(slot); setChanged(); }
            @Override public net.minecraft.world.item.ItemStack extractItem(int slot,int amount,boolean simulate) { return super.extractItem(slot,MachineEntity.this.extractable(slot,amount),simulate); }
    }

    protected final ResourceHandler<ItemResource> automationSlots(int first, int count,
            BiPredicate<Integer, ItemStack> accepts, IntPredicate allowsExtraction) {
        return new ResourceHandler<>() {
            private int index(int slot) { return first + java.util.Objects.checkIndex(slot, count); }
            @Override public int size() { return count; }
            @Override public ItemResource getResource(int slot) { return ItemResource.of(items.getStackInSlot(index(slot))); }
            @Override public long getAmountAsLong(int slot) { return items.getStackInSlot(index(slot)).getCount(); }
            @Override public long getCapacityAsLong(int slot, ItemResource resource) {
                return Math.min(items.getSlotLimit(index(slot)), resource.isEmpty() ? 64 : resource.getMaxStackSize());
            }
            @Override public boolean isValid(int slot, ItemResource resource) {
                return !resource.isEmpty() && accepts.test(index(slot), resource.toStack());
            }
            @Override public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                if (amount <= 0 || !isValid(slot, resource)) return 0;
                int index = index(slot);
                var stack = items.getStackInSlot(index);
                var offered = resource.toStack(Math.min(amount, resource.getMaxStackSize()));
                int accepted = offered.getCount() - items.insertItem(index, offered, true).getCount();
                if (accepted > 0) inventory.update(index, resource.toStack(stack.getCount() + accepted), transaction);
                return accepted;
            }
            @Override public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                int index = index(slot);
                var stack = items.getStackInSlot(index);
                if (amount <= 0 || stack.isEmpty() || !resource.matches(stack) || !allowsExtraction.test(index)) return 0;
                int extracted = items.extractItem(index, amount, true).getCount();
                if (extracted > 0) inventory.update(index, stack.copyWithCount(stack.getCount() - extracted), transaction);
                return extracted;
            }
        };
    }

    protected final int transferTo(ResourceHandler<ItemResource> source, int slot,
            ResourceHandler<ItemResource> target, boolean fillExistingFirst) {
        var resource = source.getResource(slot);
        int requested = source.getAmountAsInt(slot);
        if (requested == 0) return 0;

        try (var transaction = Transaction.openRoot()) {
            int accepted;
            if (fillExistingFirst) {
                accepted = 0;
                for (boolean empty : new boolean[] { false, true }) {
                    for (int index = 0; index < target.size() && accepted < requested; index++) {
                        var existing = target.getResource(index);
                        if (empty ? existing.isEmpty() : existing.equals(resource))
                            accepted += target.insert(index, resource, requested - accepted, transaction);
                    }
                }
            } else {
                accepted = target.insert(resource, requested, transaction);
            }
            if (accepted == 0 || source.extract(slot, resource, accepted, transaction) != accepted) return 0;
            transaction.commit();
            return accepted;
        }
    }

    protected boolean valid(int slot, net.minecraft.world.item.ItemStack stack) { return true; }
    protected int slotLimit(int slot) { return 64; }
    protected void inventoryChanged(int slot) {}
    protected int extractable(int slot,int requested) { return requested; }
    public java.util.List<net.minecraft.world.item.ItemStack> breakContents() {
        var drops=new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        for (int i=0;i<items.getSlots();i++) if (!items.getStackInSlot(i).isEmpty()) drops.add(items.getStackInSlot(i).copy());
        return drops;
    }
    public void dropContents() {
        for(var drop:breakContents()) net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,drop);
    }
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof MachineBlock block && !block.preservesContents()) dropContents();
        super.preRemoveSideEffects(pos, state);
    }

    public void savePortableContents(ItemStack stack, HolderLookup.Provider registries) {
        var output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                net.minecraft.util.ProblemReporter.DISCARDING, registries);
        saveCustomOnly(output);
        removeComponentsFromTag(output);
        net.minecraft.world.item.BlockItem.setBlockEntityData(stack, getType(), output);
        stack.applyComponents(collectComponents());
    }

    public final ResourceHandler<ItemResource> menuInventory() {
        return automationSlots(0, items.getSlots(), items::isItemValid, slot -> true);
    }

    public abstract void step();
    public boolean networkMachine() { return false; }
    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    public void open(net.minecraft.server.level.ServerPlayer player) {
        long token=java.util.concurrent.ThreadLocalRandom.current().nextLong();
        var provider=new net.minecraft.world.SimpleMenuProvider(
            (id, inventory, owner) -> new MachineMenu(id, inventory, this, token), getDisplayName());
        player.openMenu(provider, buffer -> {
            buffer.writeBlockPos(worldPosition);
            buffer.writeVarInt(((MachineBlock) getBlockState().getBlock()).kind().menuId);
            buffer.writeLong(token);
        });
    }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new MachineMenu(id, inventory, this); }
    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output); output.putChild("inventory", items);
    }
    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input); var savedInventory = input.childOrEmpty("inventory");
        inventory.setSize(inventorySize);
        savedInventory.listOrEmpty("Items", net.minecraft.world.ItemStackWithSlot.CODEC).forEach(entry -> {
            if (entry.slot() >= 0 && entry.slot() < inventorySize) inventory.loadSlot(entry.slot(), entry.stack());
        });
    }
    public CompoundTag snapshot(int page, String search) {
        var tag = new CompoundTag(); tag.putString("status", status); return tag;
    }
}
