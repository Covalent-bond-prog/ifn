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
    private final Map<Destination,Map<AEItemKey,Long>> deliveries = new LinkedHashMap<>();
    private boolean active;
    private long nextFlush;
    public WorkshopBridge(FactoryRouterBlockEntity router) { this.router = router; }
    public boolean active() { return active; }
    public boolean buffered() { return !deliveries.isEmpty(); }
    public List<IPatternDetails> patterns() { return visible; }
    public boolean refresh(LoomMachine host) {
        boolean wasActive = active;
        active = false;
        var all = new LinkedHashSet<IPatternDetails>();
        if (host != null) for (var room : host.panel().shape().layout().rooms()) {
            if (!(room.type().controller() instanceof WorkshopBlock) || room.type().id().equals(com.covalent.ifn.api.workshop.WorkshopRegistry.NETWORK) || !room.loaded(router.getLevel())) continue;
            var pos = room.controllers().getFirst();
            if (!(router.getLevel().getBlockEntity(pos) instanceof WorkshopController c) || c.panel() != host.panel()) continue;
            c.published(0);
            if (c.kind() == Kind.CRAFTING && room.devices().isEmpty()) continue;
            active = true;
            var slots = c.getInternalInventory();
            int n = 0;
            for (int i = c.kind() == Kind.PROCESSING ? 1 : 0; i < slots.size(); i++) {
                var decoded = WorkshopRecipe.decode(c, slots.getStackInSlot(i));
                if (decoded != null) { all.add(decoded); n++; }
            }
            c.published(n);
        }
        var updated = List.copyOf(all);
        boolean changed = wasActive != active || !visible.equals(updated);
        visible = updated;
        return changed;
    }

    public record Batch(long count, Map<AEItemKey, Long> products, Map<AEItemKey, Long> returns) {}
    public Batch run(appeng.me.cluster.implementations.CraftingCPUCluster cluster, IPatternDetails pattern, long requested, ListCraftingInventory inventory,
                     ListCraftingInventory waiting, IEnergyService energy) {
        var grid = cluster.getGrid();
        if (grid == null || !active || deliveries.size() >= QUEUE_LIMIT || requested <= 0 || router.isRemoved()) return null;
        LoomMachine host;
        try { host = LoomMachine.at(router); } catch (IOException e) { return null; }
        if (host.mainGrid() != grid || !host.status().ready()) return null;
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
            if (c.kind() == Kind.PROCESSING ? !(pattern instanceof AEProcessingPattern)
                    : !(pattern instanceof IMolecularAssemblerSupportedPattern)) continue;
            var slots = c.getInternalInventory();
            if (c.kind() == Kind.CRAFTING) {
                boolean installed = false;
                for (var stack : slots) if (pattern.getDefinition().equals(AEItemKey.of(stack))) { installed = true; break; }
                if (!installed) continue;
            }
            var server = level.getServer();
            var sources = host.compute().selected();
            int available = LoomBudget.available(server, sources, 64);
            int pooled = 0;
            if (c.kind() == Kind.CRAFTING) for (var p : room.devices())
                if (level.getBlockEntity(p) instanceof appeng.blockentity.crafting.MolecularAssemblerBlockEntity) pooled++;
            var cap = c.remaining(pooled);
            if (c.kind().simulated()) cap = cap.min(WorkshopMath.capacity(available,c.bits()));
            if (cap.signum() == 0) continue;
            WorkshopRecipe recipe;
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
                power = CraftingCpuHelper.calculatePatternPower(offer);
            } catch (RuntimeException invalid) { continue; }
            long n = WorkshopMath.fit(requested,cap,recipe.inputs(),recipe.outputs(),inventory.list::get,waiting.list::get);
            if (n <= 0 || !Double.isFinite(power) || power <= 0) continue;
            if (c.kind() == Kind.CRAFTING) {
                double budget = energy.extractAEPower(power*n,Actionable.SIMULATE,PowerMultiplier.CONFIG);
                n = Math.min(n,(long)((budget + 0.0001) / power));
                if (n <= 0) continue;
                power *= n;
            }
            if (energy.extractAEPower(power,Actionable.SIMULATE,PowerMultiplier.CONFIG) < power - 0.0001) continue;
            var products = multiply(recipe.outputs(),n);
            var returns = multiply(recipe.containers(),n);
            var debit = multiply(recipe.inputs(),n);
            if (energy.extractAEPower(power,Actionable.MODULATE,PowerMultiplier.CONFIG) < power - 0.0001) continue;
            if (c.kind().simulated()) {
                int cost = WorkshopMath.cost(BigInteger.valueOf(n), c.bits());
                if (LoomBudget.spend(server,sources,cost) != cost) continue;
            }
            for (var e : debit.entrySet()) inventory.extract(e.getKey(), e.getValue(), Actionable.MODULATE);
            deliveries.put(destination,products);
            target.setChanged();
            nextFlush = 0;
            router.setChanged();
            c.account(n);
            return new Batch(n,products,returns);
        }
        return null;
    }
    private static <K> Map<K,Long> multiply(Map<K,Long> amounts, long n) {
        var result = new LinkedHashMap<K,Long>();
        amounts.forEach((k,v) -> result.put(k,Math.multiplyExact(v,n)));
        return result;
    }
    public void flush() {
        if (!buffered() || router.getLevel().getGameTime() < nextFlush) return;
        nextFlush = router.getLevel().getGameTime() + 10;
        LoomMachine host;
        try { host = LoomMachine.at(router); } catch (IOException e) { return; }
        var grid = host.mainGrid();
        if (grid == null || !host.panel().power().powered()) return;
        var connected = new HashSet<Destination>();
        for (var node : grid.getNodes()) {
            if (node.getOwner() instanceof net.minecraft.world.level.block.entity.BlockEntity be
                    && be.hasData(IfnAttachments.LOOM_NETWORK_ANCHOR)) {
                connected.add(new Destination(host.panel().machine(),be.getData(IfnAttachments.LOOM_NETWORK_ANCHOR),
                        be.getBlockPos(),node.getLevel().dimension().location().toString()));
            }
        }
        var queue = deliveries.entrySet().iterator();
        while (queue.hasNext()) {
            var entry = queue.next();
            if (!connected.contains(entry.getKey())) continue;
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
            var buffer = new LinkedHashMap<AEItemKey,Long>();
            for (var item : tag.getList("outputs",Tag.TAG_COMPOUND)) {
                var s=GenericStack.readTag(registry,(CompoundTag)item);
                if (s != null && s.what() instanceof AEItemKey key && s.amount()>0) buffer.put(key,s.amount());
            }
            if (!buffer.isEmpty()) deliveries.put(dest,buffer);
        }
    }
    public void drops(List<ItemStack> drops) {
        for (var buffer : deliveries.values()) buffer.forEach((k,n) -> drops.add(OrderRecoveryCell.pack(k,n)));
    }
    public void clear() { deliveries.clear(); nextFlush=0; }
}
