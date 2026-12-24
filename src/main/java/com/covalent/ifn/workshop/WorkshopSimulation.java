package com.covalent.ifn.workshop;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.crafting.inv.ListCraftingInventory;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.loom.LoomBudget;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.loom.LoomVolume;
import com.covalent.ifn.loom.k0.SolverWorker;
import java.io.IOException;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

final class WorkshopSimulation {
    private static final int LIMIT = 64;
    private static final String API = "/os/lib/std/solver.ls";
    private final FactoryRouterBlockEntity router;
    private final Map<Key,Pending> active = new LinkedHashMap<>();
    private final Map<String,Pending> tickets = new HashMap<>();
    private final Map<String,Receipt> recent = new LinkedHashMap<>();
    private Map<AEKey,Source> upstream = Map.of();

    WorkshopSimulation(FactoryRouterBlockEntity router) { this.router = router; }

    record Key(CraftingCPUCluster cpu, IPatternDetails pattern) {}
    record Source(WorkshopController controller, int slot, long revision, IPatternDetails pattern) {
        Source(WorkshopController controller, int slot, IPatternDetails pattern) {
            this(controller,slot,controller.revision(slot),pattern);
        }

        boolean valid(LoomMachine host) {
            return !controller.isRemoved() && controller.revision(slot) == revision && controller.panel() == host.panel()
                    && pattern.getDefinition().equals(AEItemKey.of(controller.getInternalInventory().getStackInSlot(slot)));
        }
    }

    private record Receipt(int owner, String status, String detail, String error) {}
    private record Vector(List<SimTicket.Material> materials, List<Source> dependencies) {}

    private static final class Snapshot {
        private LoomMachine.Mount mount;
        private IOException failure;

        String read(LoomMachine host, UUID disk, String path) throws IOException {
            if (failure != null) throw failure;
            if (mount == null) {
                try { mount = host.mount(path); }
                catch (IOException error) { failure = error; throw error; }
            }
            if (!disk.equals(mount.id())) throw new IOException("E_FACTORY_CHANGED");
            return mount.volume().read(path);
        }
    }

    static final class Pending {
        final Key key;
        final UUID factory, disk;
        final Object link;
        final Collection<?> recipeGeneration;
        final ListCraftingInventory inventory, waiting;
        final BooleanSupplier current;
        final Source source;
        final List<Source> dependencies;
        final WorkshopRecipe recipe;
        final SimTicket ticket;
        final List<String> rows;
        final long count, requested;
        final String path;
        int owner, paid;
        long shortSince = -1;
        CompletableFuture<SolverWorker.Answer> worker;

        Pending(Key key, LoomMachine host, Source source, WorkshopRecipe recipe, long count, long runs, long requested,
                ListCraftingInventory inventory, ListCraftingInventory waiting, BooleanSupplier current, Vector vector) {
            this.key = key;
            this.factory = host.panel().machine();
            this.disk = host.status().disk();
            this.link = key.cpu.craftingLogic.getLastLink();
            this.recipeGeneration = host.router().getLevel().getRecipeManager().getRecipes();
            this.inventory = inventory;
            this.waiting = waiting;
            this.current = current;
            this.source = source;
            this.dependencies = vector.dependencies;
            this.recipe = recipe;
            this.count = count;
            this.requested = requested;
            this.path = source.controller.operator(source.slot);
            this.ticket = new SimTicket(host.router().getLevel().getGameTime(),runs,vector.materials);
            this.rows = ticket.rows();
        }

        boolean manual() { return path.equals("@ls"); }

        boolean valid(LoomMachine host) {
            if (!current.getAsBoolean() || key.cpu.craftingLogic.getLastLink() != link || key.cpu.getGrid() == null
                    || host.router().getLevel().getRecipeManager().getRecipes() != recipeGeneration
                    || key.cpu.getGrid() != host.mainGrid() || !host.status().ready() || !disk.equals(host.status().disk())
                    || !factory.equals(host.panel().machine()) || !source.valid(host)) return false;
            for (var upstream : dependencies) if (!upstream.valid(host)) return false;
            for (var e : recipe.inputs().entrySet()) if (inventory.list.get(e.getKey()) < count * e.getValue()) return false;
            return true;
        }

        void show(String status) {
            if (!source.controller.isRemoved() && source.controller.revision(source.slot) == source.revision) {
                source.controller.observe(source.slot,rows,status,ticket.detail());
                WorkshopTelemetry.update(this, status);
            }
        }

        void cancelWorker() {
            if (worker != null) {
                worker.cancel(false);
                worker = null;
            }
        }

        void advance(LoomMachine host, long now, Snapshot snapshot) {
            if (ticket.grade() != null) return;
            if (now >= ticket.deadline()) {
                cancelWorker();
                ticket.fallback("ERR_EXPIRED",now);
                show(ticket.status());
                return;
            }
            if (manual()) return;
            if (worker == null) {
                paid += LoomBudget.spend(host.router().getLevel().getServer(),host.compute().selected(),ticket.budget() - paid);
                if (paid < ticket.budget()) return;
                try {
                    String program = LoomVolume.solverResource(path);
                    if (program == null) program = snapshot.read(host,disk,path);
                    if (program == null) {
                        ticket.fallback("ERR_NOENT",now);
                        show(ticket.status());
                        return;
                    }
                    worker = SolverWorker.submit(Map.of(path,program,API,LoomVolume.solverResource(API)),path,
                            ticket.data(),ticket.budget() * 4096);
                    show("working");
                } catch (IOException problem) {
                    ticket.fallback("ERR_SNAPSHOT",now);
                    show(ticket.status());
                    return;
                }
            }
            if (!worker.isDone()) return;
            var answer = worker.isCompletedExceptionally() ? null : worker.getNow(null);
            worker = null;
            String result = answer == null ? "ERR_PROGRAM" : answer.error();
            if (result == null) result = ticket.commit(ticket.id(),answer.solution(),now);
            if (!"OK".equals(result)) ticket.fallback(result,now);
            show(ticket.status());
        }
    }

    void index(Map<AEKey,Source> sources) { upstream = sources; }

    private Vector vector(LoomMachine host, WorkshopRecipe recipe, long count) {
        var amounts = new LinkedHashMap<AEKey,BigInteger>();
        var fixed = new HashSet<>(recipe.fixed());
        var dependencies = new ArrayList<Source>();
        for (var row : recipe.inputs().entrySet()) {
            if (!(row.getKey() instanceof AEItemKey || row.getKey() instanceof AEFluidKey)) return null;
            amounts.put(row.getKey(),BigInteger.valueOf(row.getValue()).multiply(BigInteger.valueOf(count)));
        }
        if (amounts.size() > SimTicket.MAX_ROWS) return null;
        for (var input : recipe.inputs().entrySet()) {
            var key = input.getKey();
            var source = upstream.get(key);
            if (source == null || recipe.outputs().containsKey(key) || !source.valid(host)) continue;
            try {
                var level = router.getLevel();
                var pattern = WorkshopRecipe.decode(source.controller,source.controller.getInternalInventory().getStackInSlot(source.slot));
                if (pattern == null || !pattern.equals(source.pattern)) continue;
                var child = WorkshopRecipe.preview(pattern,level);
                if (child == null || !child.outputs().containsKey(key) || child.inputs().containsKey(key)
                        || !Collections.disjoint(child.inputs().keySet(),recipe.outputs().keySet())) continue;
                var demand = BigInteger.valueOf(input.getValue()).multiply(BigInteger.valueOf(count));
                var n = demand.subtract(BigInteger.ONE).divide(BigInteger.valueOf(child.outputs().get(key))).add(BigInteger.ONE);
                var extra = new LinkedHashMap<AEKey,BigInteger>();
                int size = amounts.size();
                for (var row : child.inputs().entrySet()) {
                    if (!(row.getKey() instanceof AEItemKey || row.getKey() instanceof AEFluidKey)) { extra.clear(); break; }
                    var base = amounts.get(row.getKey());
                    if (base == null) { base = BigInteger.ZERO; size++; }
                    var quantity = base.add(n.multiply(BigInteger.valueOf(row.getValue())));
                    if (size > SimTicket.MAX_ROWS || quantity.bitLength() > 128) { extra.clear(); break; }
                    extra.put(row.getKey(),quantity);
                }
                if (extra.isEmpty()) continue;
                dependencies.add(source);
                amounts.putAll(extra);
                fixed.addAll(child.fixed());
            } catch (RuntimeException invalid) { continue; }
        }
        var rows = new ArrayList<SimTicket.Material>(amounts.size());
        amounts.forEach((key,n) -> rows.add(new SimTicket.Material(
                key.getId().toString(),n,fixed.contains(key),key instanceof AEFluidKey)));
        return new Vector(rows,dependencies);
    }

    Pending find(Key key, long requested, ListCraftingInventory inventory, ListCraftingInventory waiting, LoomMachine host) {
        var pending = active.get(key);
        if (pending == null) return null;
        if (pending.inventory == inventory && pending.waiting == waiting && pending.requested == requested && pending.valid(host))
            return pending;
        discard(pending);
        return null;
    }

    void issue(Key key, LoomMachine host, Source source, WorkshopRecipe recipe, long count, long runs, long requested,
               ListCraftingInventory inventory, ListCraftingInventory waiting, BooleanSupplier current) {
        if (active.size() >= LIMIT) {
            source.controller.observe(source.slot,List.of(),"ERR_BUSY","");
            return;
        }
        var vector = vector(host,recipe,count);
        if (vector == null) return;
        var p = new Pending(key,host,source,recipe,count,runs,requested,inventory,waiting,current,vector);
        active.put(key,p);
        tickets.put(p.ticket.id(),p);
        p.show("pending");
    }

    void tick() {
        if (active.isEmpty()) return;
        LoomMachine host;
        try { host = LoomMachine.at(router); }
        catch (IOException offline) { clear(); return; }
        var now = router.getLevel().getGameTime();
        var snapshot = new Snapshot();
        var it = active.values().iterator();
        while (it.hasNext()) {
            var pending = it.next();
            if (!pending.valid(host)) {
                it.remove();
                retire(pending,true);
            } else pending.advance(host,now,snapshot);
        }
    }

    boolean holds(Key key) { return active.containsKey(key); }

    void release(int pid) {
        for (var p : active.values())
            if (p.owner == pid && p.ticket.grade() == null) p.owner = 0;
    }

    void discard(Pending p) {
        if (active.remove(p.key,p)) retire(p,true);
    }

    void finish(Pending p) {
        if (active.remove(p.key,p)) retire(p,false);
    }

    private void retire(Pending p, boolean stale) {
        p.cancelWorker();
        var ticket = p.ticket;
        tickets.remove(ticket.id());
        String status = stale ? "ERR_STALE" : ticket.status();
        p.show(status);
        if (!stale && !p.source.controller.isRemoved() && p.source.controller.revision(p.source.slot)==p.source.revision)
            WorkshopTelemetry.update(p, status.equals("accepted") ? "complete" : status);
        if (p.owner == 0) return;
        if (recent.size() >= LIMIT) recent.remove(recent.keySet().iterator().next());
        recent.put(ticket.id(),new Receipt(p.owner,status,ticket.detail(),
                stale || status.equals("ERR_EXPIRED") ? status : "ERR_REPLAY"));
    }

    void clear() {
        for (var p : active.values()) retire(p,true);
        active.clear();
        recent.clear();
    }

    private boolean live(Pending p) {
        try { return p.valid(LoomMachine.at(router)); }
        catch (IOException offline) { return false; }
    }

    String next(int pid) {
        if (pid <= 0) return "";
        long now = router.getLevel().getGameTime();
        for (var p : active.values()) {
            if (!p.manual() || p.ticket.grade() != null || now >= p.ticket.deadline()
                    || p.owner != 0 && p.owner != pid || !live(p)) continue;
            p.owner = pid;
            return p.ticket.id();
        }
        return "";
    }

    String read(int pid, String id, String field) {
        var p = tickets.get(id);
        if (p == null) {
            var receipt = recent.get(id);
            if (receipt == null) return "ERR_TICKET";
            if (receipt.owner != pid) return "ERR_OWNER";
            return field.equals("status") ? receipt.status : field.equals("detail") ? receipt.detail : "";
        }
        if (pid <= 0 || p.owner != pid) return "ERR_OWNER";
        if (!live(p)) { discard(p); return "ERR_STALE"; }
        return switch (field) {
            case "status" -> p.ticket.status();
            case "detail" -> p.ticket.detail();
            default -> p.ticket.data().getOrDefault(field,"");
        };
    }

    String commit(int pid, String id, String solution) {
        var p = tickets.get(id);
        if (p == null) {
            var receipt = recent.get(id);
            return receipt == null ? "ERR_TICKET" : receipt.owner != pid ? "ERR_OWNER" : receipt.error;
        }
        if (pid <= 0 || p.owner != pid) return "ERR_OWNER";
        if (!live(p)) { discard(p); return "ERR_STALE"; }
        String result = p.ticket.commit(id,solution,router.getLevel().getGameTime());
        p.show(p.ticket.status());
        return result;
    }
}
