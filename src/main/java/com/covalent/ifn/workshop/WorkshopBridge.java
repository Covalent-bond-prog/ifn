package com.covalent.ifn.workshop;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.*;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.crafting.pattern.AEProcessingPattern;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.loom.LoomBudget;
import com.covalent.ifn.loom.LoomCompute;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.storage.OrderRecoveryCell;
import java.io.IOException;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

public final class WorkshopBridge {
    private final FactoryRouterBlockEntity router;
    private List<IPatternDetails> visible = List.of();
    private record Destination(UUID factory, UUID anchor, BlockPos pos, String dimension) {}
    private static final int QUEUE_LIMIT = 64;
    private final Map<Destination,Map<AEKey,Long>> deliveries = new LinkedHashMap<>();
    private final WorkshopSimulation simulation;
    private boolean active;
    private Set<AEItemKey> definitions = Set.of();
    private long nextFlush;
    public WorkshopBridge(FactoryRouterBlockEntity router) {
        this.router = router;
        simulation = new WorkshopSimulation(router);
    }
    public String next(int pid) { return simulation.next(pid); }
    public String read(int pid, String id, String field) { return simulation.read(pid,id,field); }
    public String commit(int pid, String id, String solution) { return simulation.commit(pid,id,solution); }
    public boolean active() { return active; }
    public boolean buffered() { return !deliveries.isEmpty(); }
    public List<IPatternDetails> patterns() { return visible; }
    public boolean refresh(LoomMachine host) {
        boolean wasActive = active;
        active = false;
        var all = new LinkedHashSet<IPatternDetails>();
        var index = new LinkedHashMap<AEKey,WorkshopSimulation.Source>();
        if (host != null) for (var room : host.panel().shape().layout().rooms()) {
            if (!(room.type().controller() instanceof WorkshopBlock) || room.type().id().equals(com.covalent.ifn.api.workshop.WorkshopRegistry.NETWORK) || !room.loaded(router.getLevel())) continue;
            var pos = room.controllers().getFirst();
            if (!(router.getLevel().getBlockEntity(pos) instanceof WorkshopController c) || c.panel() != host.panel()) continue;
            c.published(0);
            if (c.kind().service()) continue;
            var slots = c.getInternalInventory();
            int n = 0;
            for (int i = c.kind().processing() ? 1 : 0; i < slots.size(); i++) {
                var decoded = WorkshopRecipe.decode(c, slots.getStackInSlot(i));
                if (decoded == null || decoded.getOutputs().isEmpty()) continue;
                all.add(decoded);
                n++;
                index.putIfAbsent(decoded.getOutputs().getFirst().what(),new WorkshopSimulation.Source(c,i,decoded));
            }
            c.published(n);
        }
        simulation.index(index);
        if (host == null) simulation.clear();
        var updated = List.copyOf(all);
        active = !updated.isEmpty();
        var keys = new HashSet<AEItemKey>();
        for (var pattern : updated) keys.add(pattern.getDefinition());
        definitions = keys;
        boolean changed = wasActive != active || !visible.equals(updated);
        visible = updated;
        return changed;
    }

    public void release(int pid) { simulation.release(pid); }
    public static Batch dispatch(Collection<WorkshopBridge> bridges, appeng.me.cluster.implementations.CraftingCPUCluster cpu,
                                 IPatternDetails pattern, long remaining, ListCraftingInventory inventory,
                                 ListCraftingInventory waiting, IEnergyService energy, java.util.function.BooleanSupplier current) {
        var key = new WorkshopSimulation.Key(cpu,pattern);
        for (var bridge : bridges) {
            if (bridge.simulation.holds(key)) return bridge.run(cpu,pattern,remaining,inventory,waiting,energy,current);
        }
        for (var bridge : bridges) {
            if (!bridge.definitions.contains(pattern.getDefinition())) continue;
            var batch = bridge.run(cpu,pattern,remaining,inventory,waiting,energy,current);
            if (batch != null || bridge.simulation.holds(key)) return batch;
        }
        return null;
    }

    public record Batch(long count, Map<AEKey, Long> products, Map<AEItemKey, Long> returns) {}
    public Batch run(appeng.me.cluster.implementations.CraftingCPUCluster cluster, IPatternDetails pattern, long requested, ListCraftingInventory inventory,
                     ListCraftingInventory waiting, IEnergyService energy) {
        return run(cluster,pattern,requested,inventory,waiting,energy,() -> true);
    }
    public Batch run(appeng.me.cluster.implementations.CraftingCPUCluster cluster, IPatternDetails pattern, long requested,
                     ListCraftingInventory inventory, ListCraftingInventory waiting, IEnergyService energy,
                     java.util.function.BooleanSupplier currentJob) {
        var grid = cluster.getGrid();
        if (grid == null || !active || deliveries.size() >= QUEUE_LIMIT || requested <= 0 || router.isRemoved()) return null;
        LoomMachine host;
        try { host = LoomMachine.at(router); } catch (IOException e) { return null; }
        if (host.mainGrid() != grid || !host.status().ready()) return null;
        var order = new WorkshopSimulation.Key(cluster,pattern);
        var pending = simulation.find(order,requested,inventory,waiting,host);
        if (pending != null && !pending.ticket.ready(router.getLevel().getGameTime())) return null;
        var parts = cluster.getBlockEntities();
        if (!parts.hasNext()) return null;
        var target = parts.next();
        var destination = new Destination(host.panel().machine(),target.getData(IfnAttachments.LOOM_NETWORK_ANCHOR),
                target.getBlockPos(),target.getLevel().dimension().location().toString());
        if (deliveries.containsKey(destination)) return null;
        var level = router.getLevel();
        var layout = host.panel().shape().layout();
        for (var room : layout.rooms()) {
            if (!(room.type().controller() instanceof WorkshopBlock) || room.type().id().equals(com.covalent.ifn.api.workshop.WorkshopRegistry.NETWORK) || !room.loaded(level)) continue;
            if (!(level.getBlockEntity(room.controllers().getFirst()) instanceof WorkshopController c) || c.panel() != host.panel()) continue;
            if (c.kind().service()) continue;
            if (c.kind().processing() ? !(pattern instanceof AEProcessingPattern)
                    : !(pattern instanceof IMolecularAssemblerSupportedPattern)) continue;
            var slots = c.getInternalInventory();
            if (pending != null && pending.source.controller() != c) continue;
            int slot = c.kind().processing() ? 1 : 0;
            while (slot < slots.size() && !pattern.getDefinition().equals(AEItemKey.of(slots.getStackInSlot(slot)))) slot++;
            if (slot == slots.size()) continue;
            if (pending != null) slot = pending.source.slot();
            int pooled = 0;
            if (c.kind() == Kind.CRAFTING) for (var p : room.devices())
                if (level.getBlockEntity(p) instanceof appeng.blockentity.crafting.MolecularAssemblerBlockEntity) pooled++;
            var cap = c.remaining(pooled);
            if (cap.signum() == 0) continue;
            WorkshopRecipe recipe;
            boolean simulated = c.kind().simulated();
            double power;
            try {
                var current = PatternDetailsHelper.decodePattern(pattern.getDefinition(),level);
                if (current == null || !current.equals(pattern) || !current.getOutputs().equals(pattern.getOutputs())
                        || !WorkshopRecipe.supports(c,current)) continue;

                var sample = new ListCraftingInventory(k -> {});
                for (var input : current.getInputs()) for (var template : input.getPossibleInputs()) {
                    for (var key : inventory.findFuzzyTemplates(template.what())) sample.list.set(key,inventory.list.get(key));
                }
                var offer = CraftingCpuHelper.extractPatternInputs(current,sample,level,new KeyCounter(),new KeyCounter());
                if (offer == null) continue;
                recipe = WorkshopRecipe.prepare(current,offer,level);
                if (recipe == null) continue;
                if (simulated && c.kind() != Kind.PETROCHEMICAL
                        && recipe.inputs().keySet().stream().anyMatch(k -> !(k instanceof AEItemKey))) continue;
                power = CraftingCpuHelper.calculatePatternPower(offer);
            } catch (RuntimeException invalid) { continue; }
            if (!Double.isFinite(power) || power <= 0) continue;
            var server = level.getServer();
            var sources = simulated ? host.compute().selected() : List.<LoomCompute.Source>of();
            long operations = c.kind() == Kind.PROCESSING
                    ? com.covalent.ifn.api.workshop.WorkshopMachines.operationsPerPattern(slots.getStackInSlot(0),recipe.inputs()) : 1;
            if (pending != null && !pending.recipe.equals(recipe)) {
                simulation.discard(pending);
                return null;
            }
            if (simulated) {
                int available = LoomBudget.available(server,sources,WorkshopMath.charge(WorkshopMath.U64));
                cap = cap.min(WorkshopMath.lanes(available)).divide(BigInteger.valueOf(operations));
                if (cap.signum() == 0 || pending != null && cap.compareTo(BigInteger.valueOf(pending.count)) < 0) {
                    if (pending != null) {
                        long now = level.getGameTime();
                        if (pending.shortSince < 0) pending.shortSince = now;
                        if (now - pending.shortSince >= 20) simulation.discard(pending);
                        else pending.show("capacity");
                        return null;
                    }
                    c.observe(slot,List.of(),"capacity","");
                    continue;
                }
                if (pending != null) pending.shortSince = -1;
            }
            long n = WorkshopMath.fit(pending == null ? requested : pending.count,cap,recipe.inputs(),recipe.outputs(),
                    inventory.list::get,waiting.list::get);
            if (n <= 0 || pending != null && n != pending.count) continue;
            if (!simulated) {
                double budget = energy.extractAEPower(power*n,Actionable.SIMULATE,PowerMultiplier.CONFIG);
                if (!Double.isFinite(budget)) continue;
                n = Math.min(n,(long)((budget + 0.0001) / power));
                if (n <= 0) continue;
                power *= n;
            }
            long runs = Math.multiplyExact(n,operations);
            if (simulated && pending == null) {
                simulation.issue(order,host,new WorkshopSimulation.Source(c,slot,pattern),recipe,n,runs,requested,inventory,waiting,currentJob);
                return null;
            }
            var products = multiply(recipe.outputs(),n);
            var returns = multiply(recipe.containers(),n);
            var debit = multiply(recipe.inputs(),n);
            double required = power;
            if (!simulated) {
                if (!pay(energy,required)) continue;
            } else {
                if (pending.ticket.batch() != runs || !currentJob.getAsBoolean()) {
                    simulation.discard(pending);
                    return null;
                }
                int cost = WorkshopMath.charge(BigInteger.valueOf(runs));
                if (!LoomBudget.trySpend(server,sources,cost,() -> pay(energy,required))) {
                    pending.show("power");
                    continue;
                }
                simulation.finish(pending);
            }
            for (var e : debit.entrySet()) inventory.extract(e.getKey(), e.getValue(), Actionable.MODULATE);
            deliveries.put(destination,products);
            target.setChanged();
            nextFlush = 0;
            router.setChanged();
            c.account(runs);
            return new Batch(n,products,returns);
        }
        return null;
    }
    private static boolean pay(IEnergyService energy, double required) {
        double budget = energy.extractAEPower(required, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        if (!Double.isFinite(budget) || budget < required - 0.0001) return false;
        double drawn = energy.extractAEPower(required, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (!Double.isFinite(drawn)) return false;
        if (drawn >= required - 0.0001) return true;
        if (drawn > 0) energy.injectPower(PowerMultiplier.CONFIG.multiply(drawn), Actionable.MODULATE);
        return false;
    }
    private static <K> Map<K,Long> multiply(Map<K,Long> amounts, long n) {
        var result = new LinkedHashMap<K,Long>();
        amounts.forEach((k,v) -> result.put(k,Math.multiplyExact(v,n)));
        return result;
    }
    public void flush() {
        simulation.tick();
        if (!buffered() || router.getLevel().getGameTime() < nextFlush) return;
        nextFlush = router.getLevel().getGameTime() + 10;
        LoomMachine host;
        try { host = LoomMachine.at(router); } catch (IOException e) { return; }
        var grid = host.mainGrid();
        if (grid == null || !host.panel().power().powered()) return;
        var server = router.getLevel().getServer();
        var queue = deliveries.entrySet().iterator();
        while (queue.hasNext()) {
            var entry = queue.next();
            var dest = entry.getKey();
            if (!dest.factory().equals(host.panel().machine())) continue;
            var dimension = net.minecraft.resources.ResourceLocation.tryParse(dest.dimension());
            if (dimension == null) continue;
            var world = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,dimension));
            if (world == null || !world.isLoaded(dest.pos())
                    || !(world.getBlockEntity(dest.pos()) instanceof appeng.blockentity.crafting.CraftingBlockEntity cpu)
                    || !cpu.hasData(IfnAttachments.LOOM_NETWORK_ANCHOR)
                    || !dest.anchor().equals(cpu.getData(IfnAttachments.LOOM_NETWORK_ANCHOR))
                    || cpu.getMainNode().getGrid() != grid) continue;
            var it = entry.getValue().entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                long n = grid.getStorageService().getInventory().insert(e.getKey(),e.getValue(),Actionable.MODULATE,IActionSource.ofMachine(router));
                if (n > 0) {
                    if (n == e.getValue()) it.remove(); else e.setValue(e.getValue()-n);
                    router.setChanged();
                }
            }
            if (entry.getValue().isEmpty()) queue.remove();
        }
        if (!buffered()) nextFlush = 0;
    }
    public CompoundTag save(HolderLookup.Provider registry) {
        var root = new CompoundTag();
        var queue = new ListTag();
        deliveries.forEach((dest,buffer) -> {
            var tag = new CompoundTag();
            tag.putUUID("factory",dest.factory()); tag.putUUID("anchor",dest.anchor());
            tag.putLong("pos",dest.pos().asLong()); tag.putString("level",dest.dimension());
            var list = new ListTag();
            buffer.forEach((k,n) -> list.add(GenericStack.writeTag(registry,new GenericStack(k,n))));
            tag.put("outputs",list);
            queue.add(tag);
        });
        root.put("deliveries",queue);
        return root;
    }
    public void load(CompoundTag root, HolderLookup.Provider registry) {
        clear();
        for (var raw : root.getList("deliveries",Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag)raw;
            if (!tag.hasUUID("factory") || !tag.hasUUID("anchor")) continue;
            var dest = new Destination(tag.getUUID("factory"),tag.getUUID("anchor"),BlockPos.of(tag.getLong("pos")),tag.getString("level"));
            var buffer = new LinkedHashMap<AEKey,Long>();
            for (var item : tag.getList("outputs",Tag.TAG_COMPOUND)) {
                var s=GenericStack.readTag(registry,(CompoundTag)item);
                if (s != null && (s.what() instanceof AEItemKey || s.what() instanceof AEFluidKey) && s.amount()>0)
                    buffer.put(s.what(),s.amount());
            }
            if (!buffer.isEmpty()) deliveries.put(dest,buffer);
        }
    }
    public void drops(List<ItemStack> drops) {
        for (var buffer : deliveries.values()) buffer.forEach((k,n) -> drops.add(OrderRecoveryCell.pack(k,n)));
    }
    public void clear() { simulation.clear(); deliveries.clear(); nextFlush=0; }
}
