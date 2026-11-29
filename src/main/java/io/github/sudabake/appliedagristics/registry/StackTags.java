package io.github.sudabake.appliedagristics.registry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import appeng.api.stacks.AEItemKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueOutput;

/** Adapts the existing machine and catalog payload fields to the current storage codecs. */
public final class StackTags {
    private static final Codec<ListTag> LIST_CODEC = Codec.PASSTHROUGH.flatXmap(
        dynamic -> dynamic.convert(NbtOps.INSTANCE).getValue().asList()
            .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Expected an NBT list")),
        list -> DataResult.success(new Dynamic<>(NbtOps.INSTANCE, list)));

    private StackTags() {}

    public static void storeList(ValueOutput output, String name, ListTag entries) {
        output.store(name, LIST_CODEC, entries);
    }

    public static ListTag readList(ValueInput input, String name) {
        return input.read(name, LIST_CODEC).orElseGet(ListTag::new);
    }


    public static CompoundTag save(ItemStack stack, HolderLookup.Provider registries) {
        return saveOptional(stack, registries);
    }

    public static CompoundTag saveOptional(ItemStack stack, HolderLookup.Provider registries) {
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        return (CompoundTag) ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack).getOrThrow();
    }

    public static ItemStack read(HolderLookup.Provider registries, CompoundTag tag) {
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        return ItemStack.OPTIONAL_CODEC.parse(ops, tag).result().orElse(ItemStack.EMPTY);
    }

    public static CompoundTag key(AEItemKey key, HolderLookup.Provider registries) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        key.toTag(output);
        return output.buildResult();
    }

    public static AEItemKey readKey(HolderLookup.Provider registries, CompoundTag tag) {
        return AEItemKey.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).result().orElse(null);
    }
}
