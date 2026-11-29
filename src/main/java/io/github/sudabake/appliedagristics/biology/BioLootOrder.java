package io.github.sudabake.appliedagristics.biology;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** World-owned, append-only pattern slots. Missing drops leave tombstones instead of shifting recipes. */
public final class BioLootOrder extends SavedData {
    private static final SavedDataType<BioLootOrder> TYPE = new SavedDataType<>(
            Identifier.withDefaultNamespace("appliedagristics_bio_loot_order"), BioLootOrder::new,
            CompoundTag.CODEC.xmap(BioLootOrder::load, data -> data.save(new CompoundTag())));
    private final Map<Identifier,List<Identifier>> slots=new LinkedHashMap<>();

    public static BioLootOrder get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }
    public Map<Identifier,List<Item>> reconcile(Map<Identifier,List<Item>> current) {
        var result=new LinkedHashMap<Identifier,List<Item>>();
        current.forEach((entity,items)->{
            var active=new HashSet<Identifier>();
            for(var item:items) if(item!=Items.AIR) active.add(BuiltInRegistries.ITEM.getKey(item));
            var order=slots.computeIfAbsent(entity,k->new ArrayList<>());
            var known=new HashSet<>(order);
            active.stream().sorted(Comparator.comparing(Identifier::toString)).filter(id->!known.contains(id)).forEach(id->{order.add(id);setDirty();});
            result.put(entity,order.stream().map(id->active.contains(id)?BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR):Items.AIR).toList());
        });
        return Collections.unmodifiableMap(result);
    }
    public static BioLootOrder load(CompoundTag tag) {
        var data=new BioLootOrder();
        for(var raw:tag.getListOrEmpty("entities")) {
            if (!(raw instanceof CompoundTag entry)) continue;var entity=Identifier.tryParse(entry.getStringOr("entity", ""));if(entity==null) continue;
            var order=new ArrayList<Identifier>();
            for(var value:entry.getListOrEmpty("slots")) {
                // Keep IDs even when their mod is absent, so reinstalling it restores the same slot.
                var id=value.asString().map(Identifier::tryParse).orElse(null);if(id!=null) order.add(id);
            }
            data.slots.put(entity,order);
        }
        return data;
    }
    private CompoundTag save(CompoundTag tag) {
        var entries=new ListTag();
        slots.forEach((entity,order)->{
            var entry=new CompoundTag();entry.putString("entity",entity.toString());var values=new ListTag();
            order.forEach(id->values.add(StringTag.valueOf(id.toString())));entry.put("slots",values);entries.add(entry);
        });
        tag.put("entities",entries);return tag;
    }
}
