package com.covalent.ifn.loom;

import appeng.api.stacks.AEItemKey;
import com.covalent.ifn.loom.ScriptJobs.Job;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.capabilities.Capabilities;

public final class FactoryPorts {
    private final LoomMachine host;
    private final Job job;
    public FactoryPorts(LoomMachine host, Job job) { this.host = host; this.job = job; }

    public static Item item(String name) {
        var id = ResourceLocation.tryParse(name);
        if (id == null) throw LoomScript.fault("E_ITEM");
        return BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> LoomScript.fault("E_ITEM " + name));
    }

    private static String selector(String value) {
        if (value.contains(":") || value.equals("*")) return value;
        return (value.matches("[0-9.]+") ? "ip:" : "name:") + value;
    }

    private final Map<String, Job.Device> bound = new HashMap<>();
    public String addresses(String match) throws IOException {
        var values = new StringJoiner("\n");
        for (var device : job.select(host, selector(match))) {
            String ip = com.covalent.ifn.net.DeviceAddress.text(device.ip());
            var previous = bound.putIfAbsent(ip, device);
            if (previous != null && !previous.equals(device)) throw new IOException("E_DEVICE_CHANGED");
            values.add(ip);
        }
        return values.toString();
    }

    Job.Device device(String match) throws IOException {
        var matches = job.select(host, selector(match));
        if (matches.size() != 1) throw new IOException(matches.isEmpty() ? "E_NO_DEVICE " + match : "E_AMBIGUOUS " + match);
        var device = matches.getFirst();
        var original = bound.get(com.covalent.ifn.net.DeviceAddress.text(device.ip()));
        if (original != null && !original.equals(device)) throw new IOException("E_DEVICE_CHANGED");
        return device;
    }

    Object port(String label, boolean input) throws IOException {
        if (label.equalsIgnoreCase("me")) return job.io.me;
        String[] parts = label.split("/", -1);
        var device = device(parts[0]);
        Direction side = parts.length > 1 ? Direction.byName(parts[1]) : input ? Direction.UP : Direction.DOWN;
        if (side == null || parts.length > 3) throw new IOException("E_SIDE");
        int slot = -1;
        if (parts.length == 3) {
            try { slot = Integer.parseInt(parts[2]); }
            catch (NumberFormatException e) { throw new IOException("E_OOB"); }
            if (slot < 0 || slot >= 65536) throw new IOException("E_OOB");
        }
        return new Job.Port(job, device.pos(), device.ip(), side, slot);
    }

    private record Stock(Item first, int count) {}
    private Stock stock(Object endpoint, Item filter) throws IOException {
        long count = 0;
        Item first = null;
        if (endpoint == job.io.me) {
            var grid = host.mainGrid();
            if (grid == null) throw new IOException("E_NO_NETWORK");
            var items = grid.getStorageService().getCachedInventory();
            if (filter != null) return new Stock(filter, (int)Math.min(Integer.MAX_VALUE, items.get(AEItemKey.of(filter))));
            for (var entry : items) if (entry.getKey() instanceof AEItemKey key && entry.getLongValue() > 0) {
                if (first == null) first = key.getItem();
                count += Math.min(Integer.MAX_VALUE, entry.getLongValue());
            }
        } else {
            var p = (Job.Port)endpoint;
            var slots = host.router().getLevel().getCapability(Capabilities.ItemHandler.BLOCK, p.pos(), p.side());
            if (slots == null) throw new IOException("E_NO_PORT");
            if (p.slot() >= slots.getSlots()) throw new IOException("E_OOB");
            for (int i = Math.max(0, p.slot()); i < (p.slot() < 0 ? slots.getSlots() : p.slot() + 1); i++) {
                var stack = slots.getStackInSlot(i);
                if (stack.isEmpty() || filter != null && !stack.is(filter)) continue;
                if (first == null) first = stack.getItem();
                count += stack.getCount();
            }
        }
        return new Stock(first, (int)Math.min(Integer.MAX_VALUE, count));
    }

    long inspect(String label, String method) throws IOException {
        if (method.equals("online")) {
            try { device(label); return 1; }
            catch (IOException offline) { return 0; }
        }
        if (method.equals("busy")) {
            var pos = device(label).pos();
            var level = host.router().getLevel();
            if (!job.capability(pos, "process")) throw new IOException("E_NO_CAP");
            if (level.getBlockEntity(pos) instanceof com.covalent.ifn.sequence.SequenceMachine s) return s.working() ? 1 : 0;
            return level.getBlockState(pos).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT) ? 1 : 0;
        }
        if (!(port(label, false) instanceof Job.Port p)) throw new IOException("E_PORT");
        if (method.equals("done") && !job.capability(p.pos(),"process")) throw new IOException("E_NO_CAP");
        var h = host.router().getLevel().getCapability(Capabilities.ItemHandler.BLOCK,p.pos(),p.side());
        if (h == null) throw new IOException("E_NO_PORT");
        if (p.slot() >= h.getSlots()) throw new IOException("E_OOB");
        long total = 0;
        for (int i = Math.max(0,p.slot()); i < (p.slot() < 0 ? h.getSlots() : p.slot() + 1); i++) {
            if (method.equals("done")) {
                if (!h.extractItem(i,1,true).isEmpty()) return 1;
            } else if (method.equals("capacity")) total += h.getSlotLimit(i);
            else total += Math.max(0,h.getSlotLimit(i)-h.getStackInSlot(i).getCount());
        }
        return total;
    }

    public int count(String label, Item filter) throws IOException { return stock(port(label, false), filter).count; }

    public int move(String from, Item take, int keep, String to, Item put, int maximum, int limit) throws IOException {
        if (!job.root(host)) throw new IOException("E_PERM");
        if (take != null && put != null && take != put) return 0;
        Object source = port(from, false), dest = port(to, true);
        if (source == dest || source instanceof Job.Port a && dest instanceof Job.Port b && a.pos().equals(b.pos())
                && (a.slot() < 0 || b.slot() < 0 || a.slot() == b.slot())) return 0;
        var have = stock(source, take);
        int amount = Math.min(limit, have.count - keep);
        if (maximum < Integer.MAX_VALUE) amount = Math.min(amount, maximum - stock(dest, put).count);
        Item chosen = put != null ? put : take != null ? take : have.first;
        if (amount <= 0 || chosen == null) return 0;
        return job.io.transfer(host, new ScriptIO.Ends(source, dest), chosen, amount);
    }
}
