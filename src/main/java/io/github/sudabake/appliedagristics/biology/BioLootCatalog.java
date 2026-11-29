package io.github.sudabake.appliedagristics.biology;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.logic.CropSources;
import io.github.sudabake.appliedagristics.logic.PlantingCatalog;
import io.github.sudabake.appliedagristics.network.Messages;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Enumerate item possibilities, not a random kill. Code-only drops use explicit additions. */
@EventBusSubscriber(modid = Agristics.ID)
public final class BioLootCatalog {
    private static final Map<HolderLookup.Provider, Map<Identifier, List<Item>>> SERVER = new WeakHashMap<>();
    private static final Map<ServerLevel, CatalogPages> PAGES = new WeakHashMap<>();
    private static final int PAGE_BUDGET = 512 * 1024;
    private static final int ENTRY_BUDGET = 768 * 1024;
    private record CatalogPages(long generation, List<CompoundTag> pages) {}
    private static volatile Map<Identifier, List<Item>> client = Map.of();
    private static CompoundTag incoming;
    private static int nextPage;
    private BioLootCatalog() {}
    public static List<Item> clientDrops(Identifier entity) { return client.getOrDefault(entity, List.of()); }
    public static Map<Identifier, List<Item>> clientCatalog() { return client; }
    /** Optional client integrations can refresh after server loot data arrives or reloads. */
    public static final class ClientCatalogUpdated extends net.neoforged.bus.api.Event {}
    public static List<Item> drops(Level level, Identifier entity) {
        if (entity == null) return List.of();
        return level instanceof ServerLevel server ? catalog(server).getOrDefault(entity, List.of()) : clientDrops(entity);
    }
    public static List<Item> drops(HolderLookup.Provider registries, Identifier entity) {
        synchronized (SERVER) { var data = SERVER.get(registries); return data == null ? clientDrops(entity) : data.getOrDefault(entity, List.of()); }
    }
    private static Map<Identifier, List<Item>> catalog(ServerLevel level) {
        synchronized (SERVER) { return SERVER.computeIfAbsent(level.registryAccess(), p -> build(level)); }
    }
    private static Map<Identifier, List<Item>> build(ServerLevel level) {
        var result = new LinkedHashMap<Identifier, List<Item>>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            var id = BuiltInRegistries.ENTITY_TYPE.getKey(type); var items = new TreeMap<String, Item>();
            try {
                var entity = type.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD); if (!(entity instanceof Mob mob)) continue;
                mob.getLootTable().ifPresent(table -> collectTable(level, table.identifier(), items, new HashSet<>()));
                // Variant sub-tables, e.g. all sheep wool colors.
                var prefix = id.getPath().equals("sheep") && id.getNamespace().equals("minecraft") ? "entities/sheep/" : "entities/" + id.getPath() + "/";
                level.getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE).listElementIds()
                    .map(ResourceKey::identifier)
                    .filter(key -> key.getNamespace().equals(id.getNamespace()) && key.getPath().startsWith(prefix))
                    .forEach(key -> collectTable(level, key, items, new HashSet<>()));
            } catch (RuntimeException exception) {
                org.slf4j.LoggerFactory.getLogger("AppliedAgristics").warn("Unable to enumerate biological loot for {}", id, exception);
            }
            // These are created by entity/world code instead of ordinary loot table entries.
            if (id.toString().equals("minecraft:wither")) add(items, Identifier.parse("minecraft:nether_star"));
            if (id.toString().equals("minecraft:ender_dragon")) add(items, Identifier.parse("minecraft:dragon_egg"));
            List<Item> special = switch (id.toString()) {
                case "minecraft:zombie" -> List.of(Items.ZOMBIE_HEAD, Items.IRON_SWORD, Items.IRON_SHOVEL);
                case "minecraft:husk", "minecraft:zombie_villager" -> List.of(Items.IRON_SWORD, Items.IRON_SHOVEL);
                case "minecraft:drowned" -> List.of(Items.TRIDENT, Items.NAUTILUS_SHELL, Items.FISHING_ROD);
                case "minecraft:skeleton" -> List.of(Items.SKELETON_SKULL, Items.BOW);
                case "minecraft:stray", "minecraft:bogged" -> List.of(Items.BOW);
                case "minecraft:wither_skeleton" -> List.of(Items.STONE_SWORD);
                case "minecraft:creeper" -> List.of(Items.CREEPER_HEAD);
                case "minecraft:piglin" -> List.of(Items.PIGLIN_HEAD, Items.CROSSBOW, Items.GOLDEN_SWORD, Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS);
                case "minecraft:piglin_brute" -> List.of(Items.GOLDEN_AXE);
                case "minecraft:zombified_piglin" -> List.of(Items.GOLDEN_SWORD);
                case "minecraft:pillager" -> List.of(Items.CROSSBOW);
                case "minecraft:vindicator" -> List.of(Items.IRON_AXE);
                default -> List.of();
            };
            for (var item : special) add(items, BuiltInRegistries.ITEM.getKey(item));
            for (String override : Balance.BIO_LOOT_ADDITIONS.get()) {
                var parts = override.split("=", 2); if (parts.length == 2 && parts[0].equals(id.toString()))
                    for (String item : parts[1].split(",")) { var key = Identifier.tryParse(item.trim()); if (key != null) add(items, key); }
            }
            result.put(id, List.copyOf(items.values()));
        }
        return BioLootOrder.get(level).reconcile(result);
    }
    private static void add(Map<String, Item> output, Identifier id) {
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR); if (item != Items.AIR) output.put(id.toString(), item);
    }
    public static List<Item> possibleTableItems(ServerLevel level,Identifier table) {
        var items=new TreeMap<String,Item>();collectTable(level,table,items,new HashSet<>());return List.copyOf(items.values());
    }
    private static void collectTable(ServerLevel level, Identifier id, Map<String, Item> output, Set<Identifier> visited) {
        if (!visited.add(id)) return;
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        var ops = level.getServer().reloadableRegistries().lookup().createSerializationContext(JsonOps.INSTANCE);
        LootTable.DIRECT_CODEC.encodeStart(ops, table).result().ifPresent(json -> {
            collect(level, json, output, visited);
            if (json.toString().contains("minecraft:furnace_smelt")) for (var item : new ArrayList<>(output.values()))
                level.getServer().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, new net.minecraft.world.item.crafting.SingleRecipeInput(new ItemStack(item)), level)
                    .ifPresent(recipe -> add(output, BuiltInRegistries.ITEM.getKey(recipe.value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(new ItemStack(item))).getItem())));
        });
    }
    private static void collect(ServerLevel level, JsonElement json, Map<String, Item> output, Set<Identifier> visited) {
        if (json.isJsonArray()) { for (var value : json.getAsJsonArray()) collect(level, value, output, visited); return; }
        if (!json.isJsonObject()) return;
        var object = json.getAsJsonObject(); String type = object.has("type") ? object.get("type").getAsString() : "";
        if (object.has("name") && object.get("name").isJsonPrimitive()) {
            var name = Identifier.tryParse(object.get("name").getAsString());
            if (name != null) switch (type) {
                case "minecraft:item" -> add(output, name);
                case "minecraft:tag" -> BuiltInRegistries.ITEM.get(net.minecraft.tags.TagKey.create(Registries.ITEM, name)).ifPresent(tag -> tag.forEach(item -> add(output, BuiltInRegistries.ITEM.getKey(item.value()))));
                case "minecraft:loot_table" -> collectTable(level, name, output, visited);
                default -> {}
            }
        }
        if (type.equals("minecraft:loot_table") && object.has("value") && object.get("value").isJsonPrimitive()) {
            var name = Identifier.tryParse(object.get("value").getAsString()); if (name != null) collectTable(level, name, output, visited);
        }
        for (var entry : object.entrySet()) if (entry.getValue().isJsonObject() || entry.getValue().isJsonArray()) collect(level, entry.getValue(), output, visited);
    }
    @SubscribeEvent public static void sync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) return;
        synchronized (SERVER) { SERVER.clear(); }
        var players = event.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        var pages = pages(event.getPlayerList().getServer().overworld());
        for (var player : players) sendPages(player, pages);
    }

    @SubscribeEvent public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
            sendPages(player, pages(player.level().getServer().overworld()));
    }

    private static CatalogPages pages(ServerLevel level) {
        var pages = PAGES.get(level);
        if (pages == null || pages.generation() != CropSources.generation()) {
            pages = new CatalogPages(CropSources.generation(), connectionPages(level));
            PAGES.put(level, pages);
        }
        return pages;
    }

    private static void sendPages(net.minecraft.server.level.ServerPlayer player, CatalogPages pages) {
        for (var page : pages.pages()) PacketDistributor.sendToPlayer(player, new Messages.BiologicalCatalog(page));
    }

    private static List<CompoundTag> connectionPages(ServerLevel level) {
        var data = catalog(level);
        var entities = new ListTag();
        data.forEach((id, items) -> {
            var entry = new CompoundTag(); entry.putString("entity", id.toString()); var list = new ListTag();
            for (var item : items) list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()));
            entry.put("items", list);
            entities.add(entry);
        });
        var pages = splitCatalog(entities, PlantingCatalog.serialize(level));
        if (Boolean.getBoolean("appliedagristics.clientSmoke")) {
            int bytes = 0;
            for (var page : pages) {
                var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
                try {
                    Messages.BiologicalCatalog.CODEC.encode(buffer, new Messages.BiologicalCatalog(page));
                    bytes += buffer.readableBytes();
                } finally { buffer.release(); }
            }
            com.mojang.logging.LogUtils.getLogger().info("CATALOG_PAYLOAD_PROFILE entities={} bytes={} pages={}", entities.size(), bytes, pages.size());
        }
        return pages;
    }

    public static List<CompoundTag> splitCatalog(ListTag entities, ListTag planting) {
        var result = new ArrayList<CompoundTag>();
        var page = new CompoundTag();
        page.put("entities", new ListTag());
        page.put("planting", new ListTag());
        int size = 0;
        int skipped = 0;
        for (var section : List.of("entities", "planting")) {
            for (var entry : section.equals("entities") ? entities : planting) {
                int entrySize = entry.sizeInBytes();
                if (entrySize > ENTRY_BUDGET) { skipped++; continue; }
                if (size > 0 && size + entrySize > PAGE_BUDGET) {
                    page.putInt("page", result.size());
                    result.add(page);
                    page = new CompoundTag();
                    page.put("entities", new ListTag());
                    page.put("planting", new ListTag());
                    size = 0;
                }
                page.getListOrEmpty(section).add(entry);
                size += entrySize + 8;
            }
        }
        page.putInt("page", result.size());
        page.putBoolean("last", true);
        result.add(page);
        if (skipped > 0)
            com.mojang.logging.LogUtils.getLogger().warn("Applied Agristics omitted {} oversized JEI catalog entries", skipped);
        return List.copyOf(result);
    }

    public static void receiveClientPage(CompoundTag page, HolderLookup.Provider registries) {
        int index = page.getIntOr("page", 0);
        if (index == 0) {
            incoming = new CompoundTag();
            incoming.put("entities", new ListTag());
            incoming.put("planting", new ListTag());
            nextPage = 0;
        }
        if (incoming == null || index != nextPage) {
            incoming = null;
            return;
        }
        for (var section : List.of("entities", "planting"))
            incoming.getListOrEmpty(section).addAll(page.getListOrEmpty(section));
        nextPage++;
        if (page.getBooleanOr("last", false)) {
            var complete = incoming;
            incoming = null;
            loadClient(complete, registries);
        }
    }

    public static void loadClient(CompoundTag tag) {
        loadClient(tag, null);
    }

    private static void loadClient(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new HashMap<Identifier, List<Item>>();
        for (var value : tag.getListOrEmpty("entities")) {
            var entry = (CompoundTag)value; var id = Identifier.tryParse(entry.getStringOr("entity", "")); if (id == null) continue;
            var items = new ArrayList<Item>(); for (var raw : entry.getListOrEmpty("items")) {
                var key = raw.asString().map(Identifier::tryParse).orElse(null);
                items.add(key==null?Items.AIR:BuiltInRegistries.ITEM.getOptional(key).orElse(Items.AIR));
            }
            result.put(id, List.copyOf(items));
        }
        client = Map.copyOf(result);
        PlantingCatalog.loadClient(tag.getListOrEmpty("planting"));
        if (registries != null) PlantingCatalog.indexClient(registries);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new ClientCatalogUpdated());
    }
}
