package io.github.sudabake.appliedagristics.block;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;

import io.github.sudabake.appliedagristics.registry.StackTags;

import appeng.api.config.*;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import io.github.sudabake.appliedagristics.*;
import io.github.sudabake.appliedagristics.logic.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

public final class NetworkPlanter extends GridMachine {
    private boolean poweredVisual;
    public boolean poweredVisual() { return poweredVisual; }
    @Override public void updateWorkVisual() {
        boolean next=level!=null && !level.isClientSide() && structure.formed() && getMainNode().isActive();
        boolean changed=poweredVisual!=next; poweredVisual=next;
        super.updateWorkVisual();
        if(changed && level!=null && !level.isClientSide()) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }
    @Override public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        var tag=super.getUpdateTag(registries);tag.putBoolean("poweredVisual",poweredVisual);return tag;
    }
    @Override public void handleUpdateTag(ValueInput input) {
        super.handleUpdateTag(input);poweredVisual=input.getBooleanOr("poweredVisual", false);
    }
    public final io.github.sudabake.appliedagristics.multiblock.PlanterStructure structure = new io.github.sudabake.appliedagristics.multiblock.PlanterStructure(this);
    @Override protected boolean ownsNode() { return false; }
    @Override protected NetworkAccess accessModule() { return structure.access(); }
    @Override public void ensureNode() { structure.refresh(); }
    @Override public void onLoad() { super.onLoad(); structure.register(); }
    public java.util.List<io.github.sudabake.appliedagristics.multiblock.SeedBank> seedStores() { return structure.seedBanks(); }
    public void stopForStructure() {
        tasks.values().forEach(t -> { releaseTask(t); t.status="unformed"; });
        status="unformed";
        updateWorkVisual();
    }
    private record SeedLocation(io.github.sudabake.appliedagristics.multiblock.SeedBank drive, AEItemKey key) {}
    public static final class Task {
        public boolean enabled; public long target = -1; public double progress; public String status = "disabled";
        public long occupied; public double power;
        long heartbeat;
        long failedGeneration = -1;
        final Map<SeedLocation, Long> allocations = new LinkedHashMap<>();
        final Map<AEItemKey, Long> pending = new LinkedHashMap<>();
        final Map<AEItemKey, Double> fractions = new LinkedHashMap<>();
        ListTag unresolvedBatch = new ListTag();
        ListTag unresolvedFractions = new ListTag();
    }
    public final Map<Identifier, Task> tasks = new LinkedHashMap<>();
    private int fairnessCursor;
    private boolean autoEnableNewSeeds;
    private final Set<Identifier> seenSeeds=new HashSet<>();
    public void toggleAutoEnableNewSeeds() {
        for(var bank:seedStores()) for(var key:bank.keys()) seenSeeds.add(Cultivations.id(key.toStack(1),level));
        autoEnableNewSeeds=!autoEnableNewSeeds;setChanged();
    }
    private void observeNewSeeds() {
        for(var bank:seedStores()) for(var key:bank.keys()) {
            if(bank.count(key)<=0) continue;
            var id=Cultivations.id(key.toStack(1),level);
            if(!seenSeeds.add(id)) continue;
            if(autoEnableNewSeeds && !tasks.containsKey(id) && Cultivations.seed(key.toStack(1),(ServerLevel)level,worldPosition)!=null) {
                var task=new Task();task.enabled=true;task.status="waiting";tasks.put(id,task);
            }
            setChanged();
        }
    }
    private ListTag unresolvedTasks = new ListTag();
    public NetworkPlanter(BlockPos pos, BlockState state) { super(Agristics.NETWORK_BE.get(), pos, state, 0); }
    @Override protected boolean valid(int slot, ItemStack stack) {
        return false;
    }
    public int parallel() { return ProductionMath.moduleParallel(structure.parallelModules(), Balance.PARALLEL_MAX.get()); }
    public double speed() { return ProductionMath.moduleSpeed(structure.speedModules(), Balance.SPEED_MAX.get()); }
    public boolean conversion() { return structure.conversion(); }
    public void configure(Identifier id, boolean enabled, long target) {
        boolean owned=seedStores().stream().anyMatch(bank->bank.keys().stream().anyMatch(key->bank.count(key)>0 && Cultivations.id(key.toStack(1),level).equals(id) && Cultivations.seed(key.toStack(1),(ServerLevel)level,worldPosition)!=null));
        if (!owned) return;
        if (target < -1) return;
        var task = tasks.computeIfAbsent(id, k -> new Task()); task.enabled = enabled; task.target = target;
        task.failedGeneration = -1;
        if (!enabled) { releaseTask(task); task.status = "disabled"; } setChanged();
    }
    public void configureAll(boolean enabled) {
        var owned = new HashSet<Identifier>();
        for (var drive : seedStores()) for (var key : drive.keys())
            if (drive.count(key) > 0) owned.add(Cultivations.id(key.toStack(1),level));
        for (var id : owned) configure(id, enabled, tasks.containsKey(id) ? tasks.get(id).target : -1);
    }
    public void pauseForSeedRemoval(AEItemKey seed) {
        var task=tasks.get(Cultivations.id(seed.toStack(1),level));
        if (task==null) return;
        task.enabled=false;
        releaseTask(task);
        task.status="disabled";
        setChanged();
    }
    private void releaseTask(Task task) {
        task.allocations.keySet().forEach(a -> a.drive.unclaim(a.key, this));
        task.allocations.clear(); task.occupied = 0; task.power = 0;
    }
    public boolean leaseValid(io.github.sudabake.appliedagristics.multiblock.SeedBank drive, AEItemKey seed) {
        var t = tasks.get(Cultivations.id(seed.toStack(1),level));
        return t != null && !isRemoved() && getMainNode().isActive()
            && drive.belongsTo(this) && t.enabled
            && t.allocations.containsKey(new SeedLocation(drive, seed)) && level.getGameTime() - t.heartbeat <= 40;
    }
    @Override public void release() { structure.unload(); tasks.values().forEach(this::releaseTask); super.release(); }
    @Override public void dropContents() {
        super.dropContents();
        var server=(ServerLevel)level;
        for(var task:tasks.values()) if(!task.pending.isEmpty()) {
            DeferredDrops.get(server).enqueue(server,worldPosition,task.pending);
            task.pending.clear();
        }
        for (var task : tasks.values()) {
            task.unresolvedBatch=DeferredDrops.get(server).enqueueSerialized(server,worldPosition,task.unresolvedBatch);
        }
        // Fractions and unparseable task metadata cannot become item entities. Keep a world-owned recovery copy.
        if (unresolvedCount()>0) {
            var recovery=new CompoundTag();
            var entries=unresolvedTasks.copy();
            tasks.forEach((id,task) -> {
                if (task.unresolvedBatch.isEmpty() && task.unresolvedFractions.isEmpty()) return;
                var entry=new CompoundTag();
                entry.putString("id",id.toString());
                entry.put("batch",task.unresolvedBatch.copy());
                entry.put("fractions",task.unresolvedFractions.copy());
                entries.add(entry);
            });
            recovery.put("tasks",entries);
            DeferredDrops.get(server).preserveMachine(worldPosition,recovery);
        }
        setChanged();
    }
    private void reserve(Task task, List<SeedLocation> locations) {
        var previous = new HashSet<>(task.allocations.keySet()); task.heartbeat = level.getGameTime();
        long left = parallel();
        for (var location : locations) {
            task.allocations.putIfAbsent(location, 0L);
            long count = location.drive.claim(location.key, this, left);
            if (count > 0) task.allocations.put(location, count); else task.allocations.remove(location);
            previous.remove(location); left -= count;
        }
        for (var obsolete : previous) { obsolete.drive.unclaim(obsolete.key, this); task.allocations.remove(obsolete); }
        task.occupied = parallel() - left;
    }
    @Override public void step() {
        if (!structure.formed()) { stopForStructure(); status=structure.status(); return; }
        var grid = getMainNode().getGrid();
        if (grid == null || !getMainNode().isActive()) { status = "offline"; tasks.values().forEach(t -> { releaseTask(t); t.status = "offline"; }); return; }
        observeNewSeeds();
        var enabled = tasks.entrySet().stream().filter(e -> e.getValue().enabled || !e.getValue().pending.isEmpty()).toList();
        if (enabled.isEmpty()) { status="idle"; return; }
        // Reservation deltas may be negative. Keep them out of AE counters, whose
        // semantics can be extended to represent infinite external storage.
        var available = new HashMap<appeng.api.stacks.AEKey,Long>();
        if (enabled.stream().anyMatch(entry -> entry.getValue().enabled && entry.getValue().target >= 0))
            for (var entry:grid.getStorageService().getInventory().getAvailableStacks())
                available.put(entry.getKey(),entry.getLongValue());
        var access=structure.access();
        access.beginProduction(available);
        try { produce(grid,available,enabled); }
        finally { access.endProduction(); }
    }
    private void produce(appeng.api.networking.IGrid grid,Map<appeng.api.stacks.AEKey,Long> available,
            List<Map.Entry<Identifier,Task>> enabled) {
        var source=IActionSource.ofMachine(this);
        var destination=structure.outputs();
        var energy=grid.getEnergyService();
        Map<Identifier, List<SeedLocation>> locations = new HashMap<>();
        for (var drive : seedStores()) for (var key : drive.keys()) {
            locations.computeIfAbsent(Cultivations.id(key.toStack(1),level), id -> new ArrayList<>()).add(new SeedLocation(drive, key));
        }
        int running = 0;
        for (int i = 0; i < enabled.size(); i++) {
            var entry = enabled.get(Math.floorMod(i + fairnessCursor, enabled.size())); var task = entry.getValue(); task.power = 0;
            if (!task.pending.isEmpty()) {
                if (!flush(task, destination, source)) { task.status = blockedOutput(); continue; }
            }
            if (!task.enabled) { task.status = "disabled"; continue; }
            var inputs=locations.getOrDefault(entry.getKey(),List.of());
            var crop = inputs.isEmpty()?null:Cultivations.seed(inputs.getFirst().key.toStack(1),(ServerLevel)level,worldPosition);
            if (crop == null) { task.status = "missing_inputs"; releaseTask(task); continue; }
            if (task.failedGeneration == CropSources.generation()) { pauseFailedCrop(task); continue; }
            reserve(task, locations.getOrDefault(crop.getId(), List.of()));
            if (!task.unresolvedBatch.isEmpty()) { task.status="inventory_recovery"; releaseTask(task); continue; }
            if (task.occupied == 0) { task.status = "missing_seed"; continue; }
            var seed=task.allocations.keySet().iterator().next().key.toStack(1);
            var settings = cycleSettings(seed, "read cycle");
            if (settings == null) { pauseFailedCrop(task); continue; }
            int duration = settings.duration();
            long batchLimit = settings.batchLimit();
            var output = AEItemKey.of(crop.essenceStack()); long stock = task.target >= 0 ? available.getOrDefault(output,0L) : 0;
            if (Amounts.harvestSize(stock, task.target, 1) == 0) { task.status = "target_reached"; continue; }
            if (destination.insert(output, 1, Actionable.SIMULATE, source) == 0) { task.status = blockedOutput(); continue; }
            double work=ProductionMath.stepWork(task.occupied,speed(),duration,batchLimit);
            double cost=expectedPower(task.occupied,speed(),duration,batchLimit)*5;
            if (energy.extractAEPower(cost, Actionable.SIMULATE, PowerMultiplier.CONFIG) + 0.000001 < cost) { task.status = "no_power"; continue; }
            double paid = energy.extractAEPower(cost, Actionable.MODULATE, PowerMultiplier.CONFIG);
            task.progress += work * Math.clamp(paid / cost, 0, 1);
            task.power = paid / 5; task.status = "growing";
            long cycles = Math.min((long)(task.progress / duration),batchLimit);
            if (cycles > 0) {
                var fractions = new LinkedHashMap<>(task.fractions);
                var batch = CropSources.probe("harvest", CropSources.provider(level, seed), seed, () ->
                        Harvests.networkBatch((ServerLevel)level, worldPosition, seed, cycles, fractions));
                if (batch == null) { pauseFailedCrop(task); continue; }
                task.progress -= cycles * (double)duration;
                task.fractions.clear();
                task.fractions.putAll(fractions);
                task.pending.putAll(batch);
                {
                    var key = AEItemKey.of(seed); long extra = task.pending.getOrDefault(key, 0L);
                    boolean convert=conversion() && Cultivations.essenceCrop(seed);
                    // Only this new batch is eligible for conversion. Stored seeds are never consumed.
                    long needed = Math.max(0, parallel() - task.occupied);
                    // Edible planting materials remain harvests after parallel is filled.
                    long toStore = convert || output.equals(key) ? Math.min(needed, extra) : extra;
                    // Only this array's ME seed banks collect new seeds. Ordinary
                    // input slots never refill, independently of the output storage.
                    for (var location : locations.getOrDefault(crop.getId(), List.of())) {
                        if (!(location.drive instanceof SeedStorage)) continue;
                        long accepted = location.drive.add(key, toStore); extra -= accepted; toStore -= accepted; if (toStore == 0) break;
                    }
                    reserve(task, locations.getOrDefault(crop.getId(), List.of()));
                    // Edible seeds can also be the product. Their remaining net harvest
                    // already has the output key and must not be merged into itself then removed.
                    if (convert && task.occupied == parallel() && !output.equals(key)) {
                        if (extra > 0) task.pending.merge(output, extra, Math::addExact);
                        extra = 0;
                    }
                    if (extra == 0) task.pending.remove(key); else task.pending.put(key, extra);
                }
                if (!flush(task, destination, source)) task.status = blockedOutput();
            }
            running++;
        }
        if (!enabled.isEmpty()) fairnessCursor = (fairnessCursor + 1) % enabled.size();
        status = running > 0 ? "growing" : "idle"; setChanged();
    }

    private void pauseFailedCrop(Task task) {
        task.failedGeneration = CropSources.generation();
        releaseTask(task);
        task.status = "crop_error";
    }

    private record CycleSettings(int duration, long batchLimit) {}

    private CycleSettings cycleSettings(ItemStack seed, String stage) {
        int limit = structure.vaults().isEmpty() ? 64 : Integer.MAX_VALUE;
        var source = CropSources.find(level, seed);
        if (source == null) return new CycleSettings(Balance.LATE_TICKS.get(), limit);
        return CropSources.probe(stage, source.provider(), seed, () -> {
            int duration = source.ticks(level, worldPosition, source.networkSoil());
            int batch = Math.min(source.maximumBatch(), limit);
            if (duration <= 0 || batch <= 0) throw new IllegalArgumentException("Invalid crop duration or batch limit");
            return new CycleSettings(duration, batch);
        });
    }
    private boolean flush(Task task, appeng.api.storage.MEStorage storage, IActionSource source) {
        for (var e : task.pending.entrySet()) e.setValue(e.getValue() - storage.insert(e.getKey(), e.getValue(), Actionable.MODULATE, source));
        task.pending.values().removeIf(n -> n <= 0); setChanged(); return task.pending.isEmpty();
    }
    private String blockedOutput() {
        return "output_full";
    }
    private double expectedPower(long occupied,double speed,int duration,long batchLimit) {
        return ProductionMath.limitedPower(occupied,speed,duration,batchLimit,Balance.POWER.get(),
                (double)Balance.PARALLEL_MAX.get()*Balance.SPEED_MAX.get(),Balance.FULL_POWER.get());
    }
    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var registries = level.registryAccess(); var list = new ListTag();
        output.putBoolean("autoEnableNewSeeds",autoEnableNewSeeds);
        var seen = output.list("seenSeeds", Identifier.CODEC);
        seenSeeds.forEach(seen::add);
        tasks.forEach((id, t) -> {
            var e = new CompoundTag(); e.putString("id", id.toString()); e.putBoolean("enabled", t.enabled); e.putLong("target", t.target); e.putDouble("work", t.progress);
            e.put("batch",StoredItemCounts.save(t.pending,t.unresolvedBatch,registries));
            var fractions = new ListTag();
            t.fractions.forEach((key, amount) -> { var f = new CompoundTag(); f.put("key", StackTags.key(key, registries)); f.putDouble("fraction", amount); fractions.add(f); });
            fractions.addAll(t.unresolvedFractions.copy());
            e.put("fractions",fractions); list.add(e);
        });
        list.addAll(unresolvedTasks.copy());
        StackTags.storeList(output, "tasks", list);
    }
    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        var registries = input.lookup();
        tasks.clear(); unresolvedTasks=new ListTag();
        autoEnableNewSeeds=input.getBooleanOr("autoEnableNewSeeds", false);seenSeeds.clear();
        for (var id : input.listOrEmpty("seenSeeds", Identifier.CODEC)) seenSeeds.add(id);
        for (var raw : StackTags.readList(input, "tasks")) {
            var e=(CompoundTag)raw;
            var id=Identifier.tryParse(e.getStringOr("id", ""));
            if (id==null || tasks.containsKey(id)) { unresolvedTasks.add(e.copy()); continue; }
            var t=new Task();
            t.enabled=e.getBooleanOr("enabled", false);
            t.target=e.contains("target") ? Math.max(-1,e.getLongOr("target", 0L)) : -1;
            double work=e.getDoubleOr("work", 0.0);
            t.progress=Double.isFinite(work) ? Math.max(0,work) : 0;
            t.unresolvedBatch=StoredItemCounts.load(e.getListOrEmpty("batch"),t.pending,registries);
            for (var item : e.getListOrEmpty("fractions")) {
                var f=(CompoundTag)item;
                var key=StackTags.readKey(registries,f.getCompoundOrEmpty("key"));
                double fraction=f.getDoubleOr("fraction", 0.0);
                if (key==null || !Double.isFinite(fraction) || t.fractions.containsKey(key)) t.unresolvedFractions.add(f.copy());
                else t.fractions.put(key,Math.clamp(fraction,0,Math.nextDown(1.0)));
            }
            tasks.put(id,t);
        }
    }
    private int unresolvedCount() {
        return unresolvedTasks.size()+tasks.values().stream().mapToInt(t -> t.unresolvedBatch.size()+t.unresolvedFractions.size()).sum();
    }
    @Override public CompoundTag snapshot(int page, String search) {
        var tag = super.snapshot(page, ""); tag.putInt("unresolved",unresolvedCount()); tag.putBoolean("autoEnableNewSeeds",autoEnableNewSeeds); var grid = getMainNode().getGrid();
        var inventory = grid == null ? null : grid.getStorageService().getInventory().getAvailableStacks();
        var owned = new LinkedHashMap<Identifier, Cultivations.Entry>();
        for (var drive : seedStores()) for (var key : drive.keys()) if (drive.count(key) > 0) {
            var crop = Cultivations.seed(key.toStack(1), (ServerLevel)level, worldPosition); if (crop != null) owned.put(crop.getId(), crop);
        }
        // The filter belongs to the viewer/menu; it must never disable hidden crops.
        boolean hideOrdinary="hide_ordinary".equals(search);
        var crops = owned.values().stream().filter(c -> !hideOrdinary || !net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.seedStack().getItem()).getNamespace().equals("minecraft")).sorted(Comparator.comparing(c -> c.getId().toString())).toList();
        var rows = new ListTag(); int start = Math.min(Math.max(0, crops.size() - 4), Math.max(0, page));
        for (var crop : crops.subList(start, Math.min(start + 4, crops.size()))) {
            var t = tasks.getOrDefault(crop.getId(), new Task()); var row = new CompoundTag();
            row.putString("id", crop.getId().toString()); row.putString("name", crop.getDisplayName().getString());
            row.put("seed", StackTags.save(crop.seedStack(), level.registryAccess())); row.put("output", StackTags.save(crop.essenceStack(), level.registryAccess()));
            row.putLong("stock", inventory == null ? 0 : inventory.get(AEItemKey.of(crop.essenceStack())));
            var settings = t.failedGeneration == CropSources.generation() ? null : cycleSettings(crop.seedStack(), "preview cycle");
            String rowStatus=!t.enabled?"disabled":!structure.formed()?"unformed":grid==null || !getMainNode().isActive()?"offline":settings==null?"crop_error":Set.of("offline","unformed","disabled","crop_error").contains(t.status)?"waiting":t.status;
            row.putLong("target", t.target); row.putBoolean("enabled", t.enabled); row.putString("status", rowStatus);
            long usable = 0;
            for (var drive : seedStores()) for (var key : drive.keys()) if (Cultivations.id(key.toStack(1),level).equals(crop.getId())) {
                long freeForThis = drive.count(key) - drive.used(key) + t.allocations.getOrDefault(new SeedLocation(drive, key), 0L);
                usable += Math.min(Long.MAX_VALUE - usable, Math.max(0, freeForThis));
            }
            long nextUsed = Math.min(usable, ProductionMath.moduleParallel(structure.parallelModules() + 1, Balance.PARALLEL_MAX.get()));
            if (settings != null) {
                int duration = settings.duration();
                long batchLimit = settings.batchLimit();
                row.putDouble("requiredPower",expectedPower(t.occupied,speed(),duration,batchLimit));
                row.putDouble("fullLoadPower",ProductionMath.power(t.occupied,speed(),Balance.POWER.get(),(double)Balance.PARALLEL_MAX.get()*Balance.SPEED_MAX.get(),Balance.FULL_POWER.get()));
                row.putDouble("nextSpeedPower",expectedPower(t.occupied,ProductionMath.moduleSpeed(structure.speedModules()+1,Balance.SPEED_MAX.get()),duration,batchLimit));
                row.putDouble("nextParallelPower",expectedPower(nextUsed,speed(),duration,batchLimit));
            }
            row.putLong("count", parallel()); row.putLong("used", t.occupied); row.putDouble("power", t.power); rows.add(row);
        }
        tag.put("rows", rows); tag.putInt("pages", Math.max(1, crops.size() - 3)); tag.putInt("parallel", parallel()); tag.putDouble("speed", speed());
        tag.putBoolean("hideOrdinary",hideOrdinary);
        tag.putDouble("power", tasks.values().stream().mapToDouble(t -> t.power).sum());
        tag.putBoolean("formed",structure.formed()); tag.putInt("speedModules",structure.speedModules()); tag.putInt("parallelModules",structure.parallelModules()); tag.putBoolean("conversion",conversion());
        if (!structure.formed()) tag.putString("status",structure.status());
        return tag;
    }
}

