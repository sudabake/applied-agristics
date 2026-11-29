package io.github.sudabake.appliedagristics.biology;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;

import io.github.sudabake.appliedagristics.Agristics;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** No ticking or inventory: only the planted species is saved and synchronized. */
public final class BioCropEntity extends BlockEntity {
    private Identifier identity;
    public BioCropEntity(BlockPos pos,BlockState state) { super(Agristics.BIO_CROP_BE.get(),pos,state); }
    public Identifier identity() { return identity; }
    public void setIdentity(Identifier id) {
        identity=id; setChanged();
        if (level!=null && !level.isClientSide()) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }
    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output); if (identity!=null) output.putString("identity",identity.toString());
    }
    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input); identity=Identifier.tryParse(input.getStringOr("identity", ""));
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
}
