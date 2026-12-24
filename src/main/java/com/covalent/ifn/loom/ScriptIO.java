package com.covalent.ifn.loom;

import static com.covalent.ifn.loom.LoomScript.*;

import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;

import com.covalent.ifn.sequence.*;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.io.IOException;
import java.math.BigInteger;
import java.util.*;

final class ScriptIO {
    private final ScriptJobs.Job job;
    final Obj me;

    ScriptIO(ScriptJobs.Job job) {
        this.job = job;
        me =
                method ->
                        fn(
                                method.equals("has") ? 2 : 1,
                                a -> {
                                    long count =
                                            job.world(
                                                    m -> {
                                                        var grid = m.mainGrid();
                                                        if (grid == null)
                                                            throw new IOException("E_NO_NETWORK");
                                                        return grid.getStorageService()
                                                                .getCachedInventory()
                                                                .get(
                                                                        AEItemKey.of(
                                                                                item(
                                                                                        string(
                                                                                                a
                                                                                                        .getFirst()))));
                                                    });
                                    return switch (method) {
                                        case "count" -> count;
                                        case "has" -> BigInteger.valueOf(count).compareTo(quantity(a.get(1))) >= 0;
                                        default -> throw fault("E_METHOD " + method);
                                    };
                                });
    }

    private static Item item(String name) {
        var id = ResourceLocation.tryParse(name);
        if (id == null) throw fault("E_ITEM");
        return BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> fault("E_ITEM"));
    }

    private record SeqPort(LogicalDevice machine, int face) {}

    private LogicalDevice assembler(LoomMachine m, Object value) throws IOException {
        if (!(value instanceof ScriptJobs.Job.Device d) || !job.accessible(m, d.pos(), d.ip()))
            throw new IOException("E_SEQUENCE_CONFIG");
        return LogicalDevice.at(m, d.pos());
    }

    long sequenceStep(LoomMachine m, ScriptJobs.Job.Device device, String op, String side, String id, long count)
            throws IOException {
        var s = assembler(m, device);
        if (op.equals("faces")) return s.faces();
        if (op.equals("physical")) {
            var d = Direction.byName(side);
            if (d == null) throw new IOException("E_SIDE");
            return s.physical(d);
        }
        int face = SequenceRecipes.face(side);
        if (face < 1 || face > s.faces()) throw new IOException("E_SEQUENCE_FACE");
        if (op.equals("available")) return s.available(face);
        var port = new SeqPort(s, face);
        return transfer(m, op.equals("put") ? new Ends(me, port) : new Ends(port, me), item(id), count);
    }

    Obj sequence() {
        return method ->
                switch (method) {
                    case "available" -> fn(2, a -> job.world(m -> (long) assembler(m, a.getFirst())
                            .available(SequenceRecipes.face(display(a.get(1))))));
                    case "faces" ->
                            fn(1, a -> job.world(m -> (long) assembler(m, a.getFirst()).faces()));
                    case "physical" ->
                            fn(
                                    2,
                                    a ->
                                            job.world(
                                                    m -> {
                                                        Direction d =
                                                                Direction.byName(string(a.get(1)));
                                                        if (d == null)
                                                            throw new IOException("E_SIDE");
                                                        return (long)
                                                                assembler(m, a.getFirst())
                                                                        .physical(d);
                                                    }));
                    case "put", "take" ->
                            (Native)
                                    a -> {
                                        check(a.size() == 3 || a.size() == 4, "E_ARITY");
                                        String id = string(a.get(2));
                                        BigInteger n = a.size() == 4 ? quantity(a.get(3)) : BigInteger.ONE;
                                        check(n.signum() > 0, "E_RANGE");
                                        int face = SequenceRecipes.face(display(a.get(1)));
                                        return move(
                                                id,
                                                n,
                                                1200,
                                                m -> {
                                                    var s = assembler(m, a.getFirst());
                                                    if (face < 1 || face > s.faces())
                                                        throw new IOException("E_SEQUENCE_FACE");
                                                    return new Ends(
                                                            method.equals("put")
                                                                    ? me
                                                                    : new SeqPort(s, face),
                                                            method.equals("put")
                                                                    ? new SeqPort(s, face)
                                                                    : me);
                                                });
                                    };
                    default -> throw fault("E_METHOD " + method);
                };
    }

    record Ends(Object source, Object dest) {}

    Object run(String op, Object source, Object dest, String id, BigInteger count, long timeout) {
        check(count.signum() > 0 && timeout > 0 && timeout <= 72000, "E_RANGE");
        if (op.equals("craft")) {
            check(job.privileged, "E_PERM");
            BigInteger remaining = count;
            long limit = count.bitLength() > 31 ? job.world(m -> FactoryCalls.craftLimit(m.mainGrid())) : Integer.MAX_VALUE;
            while (remaining.signum() > 0) {
                long part = remaining.min(BigInteger.valueOf(limit)).longValueExact();
                craft(id,part,timeout);
                remaining = remaining.subtract(BigInteger.valueOf(part));
            }
            return count.bitLength()<=63 ? count.longValueExact() : count;
        }
        return move(id, count, timeout, m -> new Ends(op.equals("supply") ? me : source, dest));
    }

    record SubmittedCraft(
            ICraftingLink link,
            appeng.me.cluster.implementations.CraftingCPUCluster cpu,
            AEItemKey output,
            long initial,
            long count) {
        boolean delivered(LoomMachine machine, LoomPlanner planner) throws IOException {
            if (machine.mainGrid() != planner.grid()) throw new IOException("E_NO_NETWORK");
            if (link != null && link.isCanceled()) throw new IOException("E_CANCELLED");
            if (link != null && link.isDone()) return true;
            if (cpu != null && cpu.craftingLogic.getLastLink() == link) return false;
            long stored =
                    planner.grid()
                            .getStorageService()
                            .getInventory()
                            .extract(
                                    output,
                                    Long.MAX_VALUE,
                                    Actionable.SIMULATE,
                                    IActionSource.ofMachine(machine.router()));
            return stored >= initial && stored - initial >= count;
        }
    }

    private Object craft(String id, long count, long timeout) {
        check(job.privileged, "E_PERM");
        long end = job.tick() + timeout;
        LoomPlanner plan =
                job.world(
                        m ->
                                LoomPlanner.begin(
                                        m.router().getLevel(),
                                        m.mainGrid(),
                                        IActionSource.ofMachine(m.router()),
                                        AEItemKey.of(item(id)),
                                        count));
        try {
            while (!plan.result().isDone()) if (job.tick() >= end) throw fault("E_TIMEOUT");
            SubmittedCraft submitted =
                    job.world(m -> submit(m, plan, AEItemKey.of(item(id)), count));
            while (!job.world(m -> submitted.delivered(m, plan)))
                if (job.tick() >= end) throw fault("E_TIMEOUT");
            return count;
        } finally {
            if (!plan.result().isDone()) plan.result().cancel(true);
        }
    }

    static SubmittedCraft submit(
            LoomMachine machine, LoomPlanner planner, AEItemKey target, long count)
            throws IOException {
        var grid = planner.grid();
        if (machine.mainGrid() != grid) throw new IOException("E_NO_NETWORK");
        var source = IActionSource.ofMachine(machine.router());
        var service = grid.getCraftingService();
        try {
            var plan = planner.result().get();
            if (plan.simulation()) throw new IOException("E_NO_MATERIAL");
            long initial =
                    grid.getStorageService()
                            .getInventory()
                            .extract(target, Long.MAX_VALUE, Actionable.SIMULATE, source);
            var idle =
                    service.getCpus().stream()
                            .filter(c -> !c.isBusy())
                            .filter(
                                    appeng.me.cluster.implementations.CraftingCPUCluster.class
                                            ::isInstance)
                            .map(appeng.me.cluster.implementations.CraftingCPUCluster.class::cast)
                            .toList();
            var result = service.submitJob(plan, null, null, false, source);
            if (!result.successful()) throw new IOException("E_CRAFT " + result.errorCode());
            for (var cpu : idle)
                if (cpu.isBusy() && cpu.craftingLogic.getLastLink() != null)
                    return new SubmittedCraft(
                            cpu.craftingLogic.getLastLink(), cpu, target, initial, count);
            return new SubmittedCraft(result.link(), null, target, initial, count);
        } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
            throw new IOException("E_PLAN", e);
        }
    }

    private Object move(String id, BigInteger count, long timeout, ScriptJobs.Action<Ends> endpoints) {
        check(job.privileged, "E_PERM");
        long deadline = job.tick() + timeout;
        BigInteger remaining = count;
        while (remaining.signum() > 0) {
            long want = FactoryCalls.portion(remaining);
            int moved =
                    job.world(
                            m -> {
                                var ports = endpoints.run(m);
                                return transfer(m, ports, item(id), want);
                            });
            remaining = remaining.subtract(BigInteger.valueOf(moved));
            if (remaining.signum() > 0) {
                long now = job.tick();
                if (moved > 0) deadline = now + timeout;
                else if (now >= deadline) throw fault("E_TIMEOUT moved=" + count.subtract(remaining));
            }
        }
        return count.bitLength()<=63 ? count.longValueExact() : count;
    }

    private IItemHandler handler(LoomMachine m, ScriptJobs.Job.Port p) throws IOException {
        if (!job.accessible(m, p.pos(), p.ip())) throw new IOException("E_DEVICE_OFFLINE");
        var h =
                m.router()
                        .getLevel()
                        .getCapability(Capabilities.ItemHandler.BLOCK, p.pos(), p.side());
        if (h == null) throw new IOException("E_NO_PORT");
        if (p.slot() >= h.getSlots()) throw new IOException("E_OOB");
        return h;
    }

    private ItemStack extract(LoomMachine m, Object src, Item key, int n, boolean simulate)
            throws IOException {
        if (src == me) {
            var grid = m.mainGrid();
            if (grid == null) throw new IOException("E_NO_NETWORK");
            var k = AEItemKey.of(key);
            long amount =
                    grid.getStorageService()
                            .getInventory()
                            .extract(
                                    k,
                                    n,
                                    simulate ? Actionable.SIMULATE : Actionable.MODULATE,
                                    IActionSource.ofMachine(m.router()));
            return k.toStack((int) amount);
        }
        if (src instanceof SeqPort p) {
            var stack = p.machine.extract(p.face, key, n, true);
            return stack.is(key) ? p.machine.extract(p.face, key, n, simulate) : ItemStack.EMPTY;
        }
        if (!(src instanceof ScriptJobs.Job.Port p)) throw new IOException("E_PORT");
        var h = handler(m, p);
        for (int i = Math.max(0, p.slot()); i < (p.slot() < 0 ? h.getSlots() : p.slot() + 1); i++) {
            if (h.getStackInSlot(i).is(key)) {
                var sample = h.extractItem(i, n, true);
                if (sample.is(key) && !sample.isEmpty())
                    return simulate ? sample : h.extractItem(i, n, false);
            }
        }
        return ItemStack.EMPTY;
    }

    private ItemStack insert(LoomMachine m, Object dst, ItemStack stack, long remaining, boolean simulate)
            throws IOException {
        if (dst == me) {
            var grid = m.mainGrid();
            if (grid == null) throw new IOException("E_NO_NETWORK");
            long inserted =
                    grid.getStorageService()
                            .getInventory()
                            .insert(
                                    AEItemKey.of(stack),
                                    stack.getCount(),
                                    simulate ? Actionable.SIMULATE : Actionable.MODULATE,
                                    IActionSource.ofMachine(m.router()));
            return stack.copyWithCount(stack.getCount() - (int) inserted);
        }
        if (dst instanceof SeqPort p) return p.machine.insertStep(p.face, stack, remaining, simulate);
        if (!(dst instanceof ScriptJobs.Job.Port p)) throw new IOException("E_PORT");
        var h = handler(m, p);
        for (int i = Math.max(0, p.slot());
                !stack.isEmpty() && i < (p.slot() < 0 ? h.getSlots() : p.slot() + 1);
                i++) stack = h.insertItem(i, stack, simulate);
        return stack;
    }

    int transfer(LoomMachine m, Ends ports, Item item, long remaining) throws IOException {
        if (ports.source == null || ports.dest == null) throw new IOException("E_PORT");
        if (ports.source.equals(ports.dest)) throw new IOException("E_SAME_PORT");
        var memory = m.memorySlot();
        if (memory == null) throw new IOException("E_NO_MEMORY");
        int n = Math.toIntExact(memory.transferAllowance(remaining, true));
        if (n == 0) return 0;
        var sample = extract(m, ports.source, item, n, true);
        if (sample.isEmpty()) return 0;
        int fit = sample.getCount() - insert(m, ports.dest, sample.copy(), remaining, true).getCount();
        if (fit == 0) return 0;
        var actual = extract(m, ports.source, item, fit, false);
        if (actual.isEmpty()) return 0;
        ItemStack left = actual;
        try {
            if (!ItemStack.isSameItemSameComponents(sample, actual))
                throw new IOException("E_PORT_CHANGED");
            left = insert(m, ports.dest, actual.copy(), remaining, false);
            int accepted = actual.getCount() - left.getCount();
            memory.recordTransfer(accepted, true);
            return accepted;
        } finally {
            if (!left.isEmpty())
                net.minecraft.world.level.block.Block.popResource(
                        m.router().getLevel(), m.router().getBlockPos().above(), left);
        }
    }
}
