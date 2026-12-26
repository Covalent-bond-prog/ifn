package com.covalent.ifn.loom;

import appeng.api.networking.IGrid;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.factory.FactoryShape;
import com.covalent.ifn.item.FactoryDiskItem;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.*;

import static com.covalent.ifn.factory.FactoryNumbers.*;

public final class LoomHardware {
    public static final List<String> MAINTENANCE_COMMANDS = List.of(
            "help", "cpuinfo", "meminfo", "compute", "devices", "ping", "power", "ls", "tree", "df", "more", "cat", "reboot", "err");
    public static final List<String> OFF_COMMANDS = List.of("help", "power", "err", "reboot");
    public record Status(boolean powered, int memory, UUID disk, LoomFault diskFault, String detail) {
        public Status(boolean powered, int memory, UUID disk, LoomFault diskFault) {
            this(powered, memory, disk, diskFault, "");
        }
        public LoomFault fault() {
            if (!powered) return LoomFault.POWER;
            if (diskFault != null) return diskFault;
            if (disk == null) return LoomFault.NO_BOOT;
            return memory < BOOT_BYTES ? LoomFault.RAM : null;
        }
        public boolean ready() { return fault() == null; }
        public boolean allows(String command, String args) {
            if (ready()) return true;
            if (command.equals("power") && !args.isBlank()) return false;
            return (powered ? MAINTENANCE_COMMANDS : OFF_COMMANDS).contains(command);
        }
        public void requireReady() throws IOException {
            if (!ready()) throw new IOException(detail.isEmpty() ? fault().code : fault().code + " " + detail);
        }
    }

    public record Compute(LoomCompute.Policy policy, LoomCompute.Inventory inventory,
                          List<LoomCompute.Source> selected, LoomFault problem) {
        public long external() {
            return selected.stream().filter(s -> !s.route().equals("onboard")).mapToLong(LoomCompute.Source::cuPerTick).sum();
        }
        public long total() { return selected.stream().mapToLong(LoomCompute.Source::cuPerTick).sum(); }
    }

    private final Set<LoomBuiltins> terminals = Collections.newSetFromMap(new IdentityHashMap<>());
    private Status terminalState;

    public LoomBuiltins openShell(LoomMachine host) throws IOException {
        var state = status(host);
        state.requireReady();
        var shell = new LoomBuiltins(state.memory());
        terminals.add(shell);
        return shell;
    }

    public void closeShell(LoomBuiltins shell) { terminals.remove(shell); }

    int shellBytes() {
        int used = 0;
        for (var terminal : terminals) used += terminal.allocatedBytes();
        return used;
    }

    private LoomMachine machine;
    private FactoryShape shape;
    private Status status;
    private IGrid lastGrid;
    private long checkedTick = Long.MIN_VALUE;
    private final DiskIdentity boot = new DiskIdentity(), data = new DiskIdentity();

    private static final class DiskIdentity {
        private net.minecraft.world.item.component.CustomData tag;
        private UUID id;
        UUID read(net.minecraft.world.item.ItemStack stack) {
            if (!(stack.getItem() instanceof FactoryDiskItem)) return null;
            var current = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (current != tag) {
                tag = current;
                id = current == null ? null : FactoryDiskItem.id(stack);
            }
            return id;
        }
    }
    private long scanned;
    private Compute compute;
    private LoomCompute.Policy policy;
    private LoomFault policyFault;

    LoomMachine locate(FactoryRouterBlockEntity router) throws IOException {
        if (machine == null || !machine.valid(shape)) {
            clear();
            machine = LoomMachine.find(router);
            shape = machine.panel().shape();
        }
        return machine;
    }

    public void clear() {
        for (var terminal : terminals) terminal.clearMemory();
        terminalState = null;
        machine = null;
        shape = null;
        invalidate();
    }

    public void invalidate() {
        status = null;
        lastGrid = null;
        compute = null;
        policy = null;
        policyFault = null;
    }

    public static LoomFault validateKernel(String text) {
        if (text == null) return LoomFault.KERNEL;
        try {
            var json = JsonParser.parseString(text).getAsJsonObject();
            if (!json.getAsJsonPrimitive("abi").isNumber() || !json.get("abi").getAsString().equals("1")) return LoomFault.KERNEL;
            var services = new HashSet<String>();
            for (var entry : json.getAsJsonArray("services")) {
                if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) return LoomFault.KERNEL;
                services.add(entry.getAsString());
            }
            return services.containsAll(List.of("vfs", "proc", "io", "power", "net", "sched")) ? null : LoomFault.KERNEL;
        } catch (RuntimeException malformed) {
            return LoomFault.KERNEL;
        }
    }

    public Status status(LoomMachine m) {
        var slots = m.drive().getInternalInventory();
        var disk = boot.read(slots.getStackInSlot(0));
        boolean duplicate = disk != null && disk.equals(data.read(slots.getStackInSlot(1)));
        boolean powered = m.panel().power().powered();
        int memory = m.memory();
        if (status != null && Objects.equals(status.disk(), disk) && status.powered() == powered
                && status.memory() == memory && (!powered || duplicate == (status.diskFault() == LoomFault.DUPLICATE)))
            return status;
        invalidate();
        LoomFault fault = null;
        String detail = "";
        if (powered) {
            if (disk == null) fault = LoomFault.NO_BOOT;
            else if (duplicate) fault = LoomFault.DUPLICATE;
            else try {
                var mount = m.mount("/os/kernel");
                fault = validateKernel(mount.volume().read(mount.name()));
                if (fault == null) {
                    try { policy = LoomCompute.Policy.parse(mount.volume().read("/os/etc/compute.json")); }
                    catch (IOException invalid) { policyFault = LoomFault.CONFIG; }
                }
            } catch (IOException failure) {
                fault = LoomFault.VOLUME;
                if ("E_ENCODING".equals(failure.getMessage())) detail = "E_ENCODING";
            }
        }
        status = new Status(powered, memory, disk, fault, detail);
        if (!status.equals(terminalState)) {
            for (var terminal : terminals) terminal.clearMemory();
            terminalState = status;
        }
        return status;
    }

    static Compute allocate(Object board, boolean powered, LoomCompute.Policy policy,
                            LoomCompute.Inventory inventory, LoomFault problem) {
        var selected = new ArrayList<LoomCompute.Source>();
        if (powered) {
            selected.add(new LoomCompute.Source(board, "onboard", "onboard", 0, 0, 0, ONBOARD_CU, ONBOARD_CU));
            if (policy != null) selected.addAll(inventory.select(policy));
        }
        return new Compute(policy, inventory, List.copyOf(selected), problem);
    }

    public Compute compute(LoomMachine m) {
        var state = status(m);
        long now = m.router().getLevel().getGameTime();
        if (compute != null && now == checkedTick) return compute;
        checkedTick = now;
        var grid = state.powered() ? m.mainGrid() : null;
        if (compute == null || grid != lastGrid || now < scanned || now - scanned >= 10) {
            var inventory = LoomBudget.inventory(m.router().getLevel().getServer(), grid);
            compute = allocate(m.panel(), state.powered(), policy, inventory, policyFault);
            lastGrid = grid;
            scanned = now;
        }
        return compute;
    }
}
