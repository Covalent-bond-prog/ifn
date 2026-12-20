package com.covalent.ifn.loom;

import static com.covalent.ifn.loom.LoomScript.*;

import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.net.DeviceAddress;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import static com.covalent.ifn.factory.FactoryNumbers.MEMORY_BASE_USED;
import java.util.*;
import java.util.concurrent.*;

@EventBusSubscriber(modid = "ifn")
public final class ScriptJobs {
    private static final Map<MinecraftServer, ScriptJobs> servers = new IdentityHashMap<>();
    private final Map<Integer, Job> jobs = new LinkedHashMap<>();
    private int nextId = 1;
    private final ScriptRpc rpc = new ScriptRpc();

    private static ScriptJobs on(LoomMachine m) {
        return servers.computeIfAbsent(m.router().getLevel().getServer(), s -> new ScriptJobs());
    }

    static final class Stopped extends Error {
        Stopped() {
            super(null, null, false, false);
        }
    }

    @FunctionalInterface
    interface Action<T> {
        T run(LoomMachine m) throws IOException;
    }

    static int nextQuantum(int grant) {
        return Math.clamp(grant * 2, 8, 256);
    }

    public static int reservedBytes(LoomMachine m) {
        var group = servers.get(m.router().getLevel().getServer());
        if (group == null) return 0;
        int bytes = 0;
        for (var job : group.jobs.values()) {
            if (!job.finished && !job.stopped && job.machine.equals(m.panel().machine())) bytes += job.capacity;
        }
        return bytes;
    }

    public static int start(
            LoomMachine m, String path, String source, UUID player, boolean privileged)
            throws IOException {
        var group = on(m);
        m.status().requireReady();
        var active =
                group.jobs.values().stream()
                        .filter(j -> j.machine.equals(m.panel().machine()) && !j.finished)
                        .toList();
        if (active.size() >= 8
                || group.jobs.values().stream().filter(j -> !j.finished).count() >= 128)
            throw new IOException("E_JOB_LIMIT");
        int remaining = m.memory() - m.usedMemory();
        if (remaining < 384) throw new IOException("E_NO_MEMORY");
        LoomScript code;
        try {
            code = new LoomScript(source);
        } catch (Fault e) {
            throw new IOException(e.getMessage());
        }
        int bytes = Math.min(65536, Math.max(384, remaining / 2));
        var job = new Job(group, group.nextId++, m, path, player, privileged, bytes);
        group.jobs.put(job.id, job);
        job.worker = Thread.ofVirtual().name("IFN-LS-" + job.id).start(() -> job.run(code));
        return job.id;
    }

    public static String status(LoomMachine m, String arg, boolean stop, UUID user, boolean admin)
            throws IOException {
        var group = on(m);
        var viewer = m.router().getLevel().getServer().getPlayerList().getPlayer(user);
        if (arg.isBlank() && !stop) {
            var lines =
                    group.jobs.values().stream()
                            .filter(j -> j.machine.equals(m.panel().machine()))
                            .filter(j -> admin || user.equals(j.owner))
                            .map(j -> j.id + " " + j.state + " " + j.path + " " + j.last())
                            .toList();
            return lines.isEmpty() ? com.covalent.ifn.IfnText.text(viewer, "shell.ifn.no_jobs") : String.join("\n", lines);
        }
        int id;
        try {
            id = Integer.parseInt(arg);
        } catch (NumberFormatException e) {
            throw new IOException("E_JOB_ID");
        }
        var j = group.jobs.get(id);
        if (j == null || !j.machine.equals(m.panel().machine())) throw new IOException("E_JOB_ID");
        if (!admin && !user.equals(j.owner)) throw new IOException("E_PERM");
        if (stop) {
            j.stop(com.covalent.ifn.IfnText.text(viewer, "shell.ifn.job_stopped"));
        }
        return j.state + "\n" + j.log();
    }

    public static void reset(LoomMachine m) {
        var group = on(m);
        group.rpc.forgetMachine(m.panel().machine(), m.router().getLevel().getServer().getTickCount());
        group.jobs.values().removeIf(job -> {
            if (!job.machine.equals(m.panel().machine())) return false;
            job.stop("E_FACTORY_RESET");
            group.rpc.remove(job);
            return true;
        });
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var group = servers.get(event.getServer());
        if (group == null || group.jobs.isEmpty()) return;
        int now = event.getServer().getTickCount();
        group.rpc.tick(now);
        var history = new HashMap<UUID, Integer>();
        var ordered = new ArrayList<>(group.jobs.values());
        Collections.reverse(ordered);
        for (var j : ordered)
            if (j.finished) {
                if (!j.detached) {
                    group.rpc.remove(j);
                    j.detached = true;
                }
                if (history.merge(j.machine, 1, Integer::sum) > 8
                        || (long) now - j.lastSeen > 12000) group.jobs.remove(j.id);
            }

        var queues = new LinkedHashMap<UUID, MachineQueue>();
        for (var job : group.jobs.values()) if (!job.finished && !job.stopped) {
            var queue = queues.computeIfAbsent(job.machine, ignored -> new MachineQueue());
            if (job.prepare(now, queue.reserved)) {
                queue.reserved += job.capacity;
                queue.workers.add(job);
            }
        }
        if (queues.isEmpty()) return;
        var factories = new ArrayList<>(queues.values());
        Collections.rotate(factories, Math.floorMod(now, factories.size()));
        for (var queue : factories) {
            var workers = queue.workers;
            if (workers.isEmpty()) continue;
            Collections.rotate(workers, Math.floorMod(now, workers.size()));
            for (var job : workers) if (!job.finished && !job.stopped) job.runSlice();
        }
    }

    private static final class MachineQueue {
        final List<Job> workers = new ArrayList<>(2);
        int reserved;
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        var group = servers.remove(event.getServer());
        if (group != null) group.jobs.values().forEach(j -> j.stop("E_SHUTDOWN"));
    }

    static final class Job implements LoomScript.Runtime {
        final ScriptJobs group;
        final int id, capacity;
        final UUID machine, owner, disk;
        final boolean privileged;
        final FactoryRouterBlockEntity router;
        final String path;
        Thread worker;
        volatile boolean finished, stopped;
        volatile String state = "RUN";
        private final Deque<String> output = new ArrayDeque<>();
        final Map<String, Native> handlers = new HashMap<>();
        final BlockingQueue<ScriptRpc.Request> inbox = new ArrayBlockingQueue<>(16);
        final ScriptMemory memory;
        final ScriptIO io = new ScriptIO(this);
        boolean detached;
        boolean startedExecution;
        final Map<String, Object> globals = new HashMap<>();
        final List<String> packageIndex = MpmRegistry.current().index();
        final Map<String, Obj> modules = new HashMap<>();
        final Set<String> loading = new HashSet<>();
        volatile Task<?> task;
        volatile CompletableFuture<Integer> refill;
        int quantum = 8;
        int credit, allocated, lastSeen;

        Job(
                ScriptJobs group,
                int id,
                LoomMachine m,
                String path,
                UUID owner,
                boolean privileged,
                int capacity) {
            this.group = group;
            this.id = id;
            this.router = m.router();
            this.machine = m.panel().machine();
            this.path = path;
            this.owner = owner;
            this.privileged = privileged;
            this.capacity = capacity;
            disk = FactoryDiskItem.id(m.drive().getInternalInventory().getStackInSlot(0));
            memory = new ScriptMemory(capacity, () -> allocated);
        }

        void run(LoomScript code) {
            try {
                globals.put("me", io.me);
                globals.put("vm", memory);
                globals.put("bind", fn(1, a -> select(string(arg(a, 0)))));
                globals.put("bindAll", (Native) a -> select(a.isEmpty() ? "*" : string(arg(a, 0))));
                var builtins = new LoomBuiltins(capacity);
                for (String namespace : List.of("math", "time", "item", "resource", "log")) {
                    globals.put(
                            namespace,
                            (Obj)
                                    method ->
                                            (Native)
                                                    a -> {
                                                        String key = namespace + "." + method;
                                                        if (!LoomBuiltins.NAMES.contains(key))
                                                            throw fault("E_FUNCTION " + key);
                                                        if (key.equals("log.tail")) {
                                                            int n = (int) integer(arg(a, 0));
                                                            check(n >= 0 && n <= 32, "E_RANGE");
                                                            synchronized (output) {
                                                                return String.join(
                                                                        "\n",
                                                                        output.stream()
                                                                                .skip(
                                                                                        Math.max(
                                                                                                0,
                                                                                                output
                                                                                                                .size()
                                                                                                        - n))
                                                                                .toList());
                                                            }
                                                        }
                                                        String s =
                                                                world(
                                                                        m ->
                                                                                builtins.execute(
                                                                                        new LoomBuiltins
                                                                                                .Call(
                                                                                                key,
                                                                                                a
                                                                                                        .stream()
                                                                                                        .map(
                                                                                                                LoomScript
                                                                                                                        ::display)
                                                                                                        .toList()),
                                                                                        (net
                                                                                                        .minecraft
                                                                                                        .server
                                                                                                        .level
                                                                                                        .ServerLevel)
                                                                                                router
                                                                                                        .getLevel()));
                                                        try {
                                                            return Long.parseLong(s);
                                                        } catch (NumberFormatException ex) {
                                                            return s;
                                                        }
                                                    });
                }
                code.run(this, globals);
                state = "DONE";
            } catch (Stopped interrupted) {
                if (!stopped) state = "STOP";
            } catch (StackOverflowError e) {
                state = "FAILED";
                print(LoomFault.tagged("E_STACK_OVERFLOW"));
            } catch (RuntimeException e) {
                state = "FAILED";
                print(LoomFault.tagged(e.getMessage() == null ? "E_SCRIPT" : e.getMessage()));
            } finally {
                handlers.clear();
                modules.clear();
                globals.clear();
                memory.clear();
                inbox.clear();
                finished = true;
            }
        }

        public void step() {
            if (stopped) throw new Stopped();
            if (credit <= 0) {
                var request = new CompletableFuture<Integer>();
                refill = request;
                credit = await(request);
                quantum = nextQuantum(credit);
            }
            credit--;
        }

        public void allocate(int bytes) {
            if (bytes > capacity - allocated - memory.used()) throw fault("E_NO_MEMORY");
            allocated += bytes;
        }

        public Object library(String name) {
            if (name.equals("std/env")) return (Obj)key -> {
                if (!key.equals("get")) throw fault("E_FUNCTION env." + key);
                return fn(1, args -> world(m -> new MpmEnvironment(m).get(string(args.getFirst()))));
            };
            if (name.equals("std/net")) return group.rpc.library(this);
            if (name.equals("std/sequence")) return io.sequence();
            if (name.equals("std/transfer")) return new ScriptTransfer(this, io.me);
            if (name.startsWith("@")) {
                try {
                    return library(MpmRegistry.LIB + MpmRegistry.expandIndex(packageIndex, name) + ".mpm");
                } catch (IOException ex) { throw fault(ex.getMessage()); }
            }
            if (name.startsWith(MpmRegistry.LIB)) {
                return modules.computeIfAbsent(name, path -> MpmRegistry.current().library(path, f -> args -> {
                    var values = new ArrayList<String>();
                    for (var a : args) {
                        if (!(a instanceof String || a instanceof Number || a instanceof Boolean)) throw fault("E_ARGUMENT");
                        values.add(LoomScript.display(a));
                    }
                    return world(f.cost(), m -> MpmRegistry.invoke(f, privileged, MpmRegistry.context(m), values));
                }));
            }
            if (!name.startsWith("/")) throw fault("E_LIBRARY " + name);
            if (modules.containsKey(name)) return modules.get(name);
            check(modules.size() + loading.size() < 32, "E_MODULE_LIMIT");
            check(loading.add(name), "E_IMPORT_CYCLE " + name);
            try {
                String text =
                        world(
                                m -> {
                                    var file = m.mount(name);
                                    String value = file.volume().read(file.name());
                                    if (value == null) throw new IOException("E_NOENT " + name);
                                    return value;
                                });
                Obj exports = new LoomScript(text).module(this, globals);
                modules.put(name, exports);
                return exports;
            } finally {
                loading.remove(name);
            }
        }

        public long tick() {
            return world(m -> m.router().getLevel().getGameTime());
        }

        public Object io(String op, Object src, Object dst, String item, long count, long timeout) {
            return io.run(op, src, dst, item, count, timeout);
        }

        public void print(String text) {
            synchronized (output) {
                if (output.size() >= 32) output.removeFirst();
                output.add(text.substring(0, Math.min(256, text.length())));
            }
        }

        String log() {
            synchronized (output) {
                return String.join("\n", output);
            }
        }

        String last() {
            synchronized (output) {
                return output.isEmpty() ? "" : output.getLast();
            }
        }

        void stop(String why) {
            if (finished || stopped) return;
            stopped = true;
            state = "STOP";
            print(why);
            worker.interrupt();
        }

        <T> T await(CompletableFuture<T> f) {
            if (stopped) throw new Stopped();
            try {
                return f.get();
            } catch (InterruptedException e) {
                throw new Stopped();
            } catch (ExecutionException e) {
                throw fault(e.getCause().getMessage());
            }
        }

        record Task<T>(Action<T> code, CompletableFuture<T> result, int cost) {}

        <T> T world(Action<T> code) {
            return world(4, code);
        }

        <T> T world(int cost, Action<T> code) {
            quantum = 8;
            var t = new Task<>(code, new CompletableFuture<T>(), cost);
            task = t;
            return await(t.result);
        }

        int paid;
        private LoomMachine prepared;

        boolean prepare(int now, int reserved) {
            lastSeen = now;
            prepared = null;
            try {
                if (router.isRemoved() || !router.getLevel().isLoaded(router.getBlockPos()))
                    throw new IOException("E_FACTORY_OFFLINE");
                var m = LoomMachine.at(router);
                var hw = m.status();
                hw.requireReady();
                if (!machine.equals(m.panel().machine()) || !Objects.equals(disk, hw.disk()))
                    throw new IOException("E_FACTORY_CHANGED");
                if (hw.memory() < MEMORY_BASE_USED + router.hardware().shellBytes() + router.loom().reservedBytes(m) + reserved + capacity)
                    throw new IOException("E_NO_MEMORY");
                prepared = m;
                return true;
            } catch (IOException | RuntimeException ex) {
                stop(LoomFault.tagged(ex.getMessage()));
                return false;
            }
        }

        void runSlice() {
            var t = task;
            var m = prepared;
            prepared = null;
            var request = refill;
            if (m == null || t == null && request == null) return;
            try {

                int demand = request != null ? quantum : t.cost - paid;
                paid += LoomBudget.spend(router.getLevel().getServer(), m.compute().selected(), demand);
                if (request != null ? paid == 0 : paid < t.cost) {
                    state = "WAIT_COMPUTE";
                    return;
                }
                int granted = paid;
                paid = 0;
                refill = null;
                task = null;
                state = "RUN";
                if (!startedExecution) {
                    startedExecution = true;
                    com.covalent.ifn.IfnAdvancement.COFFEE_LOGIC.award(router.getLevel().getServer().getPlayerList().getPlayer(owner));
                }
                if (request != null) request.complete(granted);
                else execute(t, m);
            } catch (RuntimeException e) {
                stop(LoomFault.tagged(e.getMessage()));
            }
        }

        private <T> void execute(Task<T> t, LoomMachine m) {
            try {
                t.result.complete(t.code.run(m));
            } catch (IOException | RuntimeException ex) {
                t.result.completeExceptionally(ex);
            }
        }

        private DeviceSet select(String selector) {
            DeviceSet devices =
                    world(
                            m -> {
                                DeviceSet matches = new DeviceSet();
                                Integer named = selector.startsWith("dns:") ? com.covalent.ifn.block.DnsServerBlockEntity.resolve(m.mainGrid(),selector.substring(4)) : null;
                                var bus = m.panel().bus();
                                var level = router.getLevel();
                                for (var entry : bus.members()) {
                                    var pos = entry.pos();
                                    if (!entry.needsAddress()
                                            || !bus.locallyAddressable(pos)
                                            || !level.isLoaded(pos)) continue;
                                    String ip = DeviceAddress.text(entry.address());
                                    String type =
                                            BuiltInRegistries.BLOCK
                                                    .getKey(level.getBlockState(pos).getBlock())
                                                    .toString();
                                    if (selector.equals("*")
                                            || selector.equals("type:" + type)
                                            || selector.equals("name:" + entry.name())
                                            || named != null && named == entry.address()
                                            || selector.equals("ip:" + ip)
                                            || selector.equals("pos:" + pos.getX() + "," + pos.getY() + "," + pos.getZ())
                                            || selector.startsWith("cap:")
                                                    && capability(pos, selector.substring(4))) {
                                        matches.entries.add(
                                                new Device(
                                                        this,
                                                        pos,
                                                        entry.address(),
                                                        entry.name(),
                                                        type));
                                    }
                                }
                                matches.entries.sort((x, y) -> Integer.compareUnsigned(x.ip, y.ip));
                                return matches;
                            });
            allocate(8 * devices.size() + 8);
            return devices;
        }

        static final class DeviceSet extends AbstractList<Device> implements Obj {
            final List<Device> entries = new ArrayList<>();

            public int size() {
                return entries.size();
            }

            public Device get(int index) {
                return entries.get(index);
            }

            public Object get(String key) {
                return switch (key) {
                    case "one" ->
                            fn(
                                    0,
                                    a -> {
                                        check(
                                                size() == 1,
                                                isEmpty() ? "E_NO_DEVICE" : "E_AMBIGUOUS");
                                        return getFirst();
                                    });
                    case "count" -> fn(0, a -> (long) size());
                    case "empty" -> fn(0, a -> isEmpty());
                    case "length" -> (long) size();
                    case "at" -> fn(1, a -> member(entries, arg(a, 0)));
                    default -> throw fault("E_METHOD " + key);
                };
            }
        }

        private boolean capability(BlockPos pos, String cap) {
            var level = router.getLevel();
            if (cap.equals("process"))
                return level.getBlockEntity(pos)
                                instanceof com.covalent.ifn.sequence.SequenceMachine
                        || level.getBlockEntity(pos)
                                instanceof
                                net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
            if (!cap.equals("item_input") && !cap.equals("item_output")) return false;
            for (Direction side : Direction.values())
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) != null)
                    return true;
            return false;
        }

        record Device(Job job, BlockPos pos, int ip, String name, String type) implements Obj {
            public Object get(String key) {
                return job.deviceMember(this, key);
            }
        }

        private Obj device(BlockPos pos, int ip, String name, String type) {
            return new Device(this, pos, ip, name, type);
        }

        private Object deviceMember(Device d, String key) {
            var pos = d.pos;
            int ip = d.ip;
            return switch (key) {
                case "ip" -> fn(0, a -> DeviceAddress.text(ip));
                case "name" -> fn(0, a -> d.name);
                case "type" -> fn(0, a -> d.type);
                case "online" -> fn(0, a -> world(m -> accessible(m, pos, ip)));
                case "cap" ->
                        fn(
                                1,
                                a ->
                                        world(
                                                m ->
                                                        accessible(m, pos, ip)
                                                                && capability(
                                                                        pos,
                                                                        string(a.getFirst()))));
                case "process" ->
                        (Obj)
                                method ->
                                        fn(
                                                0,
                                                a ->
                                                        world(
                                                                m -> {
                                                                    if (!accessible(m, pos, ip))
                                                                        throw new IOException(
                                                                                "E_DEVICE_OFFLINE");
                                                                    if (!capability(pos, "process"))
                                                                        throw new IOException(
                                                                                "E_NO_CAP");
                                                                    var level = router.getLevel();
                                                                    return switch (method) {
                                                                        case "busy" ->
                                                                                level
                                                                                                        .getBlockEntity(
                                                                                                                pos)
                                                                                                instanceof
                                                                                                com
                                                                                                                .covalent
                                                                                                                .ifn
                                                                                                                .sequence
                                                                                                                .SequenceMachine
                                                                                                        seq
                                                                                        ? seq
                                                                                                .working()
                                                                                        : level.getBlockState(
                                                                                                        pos)
                                                                                                .getValue(
                                                                                                        net
                                                                                                                .minecraft
                                                                                                                .world
                                                                                                                .level
                                                                                                                .block
                                                                                                                .state
                                                                                                                .properties
                                                                                                                .BlockStateProperties
                                                                                                                .LIT);
                                                                        case "done" -> {
                                                                            var handler =
                                                                                    level
                                                                                            .getCapability(
                                                                                                    Capabilities
                                                                                                            .ItemHandler
                                                                                                            .BLOCK,
                                                                                                    pos,
                                                                                                    Direction
                                                                                                            .DOWN);
                                                                            boolean output = false;
                                                                            if (handler != null)
                                                                                for (int i = 0;
                                                                                        i
                                                                                                < handler
                                                                                                        .getSlots();
                                                                                        i++)
                                                                                    if (!handler.extractItem(
                                                                                                    i,
                                                                                                    1,
                                                                                                    true)
                                                                                            .isEmpty()) {
                                                                                        output =
                                                                                                true;
                                                                                        break;
                                                                                    }
                                                                            yield output;
                                                                        }
                                                                        default ->
                                                                                throw fault(
                                                                                        "E_METHOD "
                                                                                                + method);
                                                                    };
                                                                }));
                case "input", "output" ->
                        port(pos, ip, key.equals("input") ? Direction.UP : Direction.DOWN, -1);
                default -> throw fault("E_METHOD " + key);
            };
        }

        boolean accessible(LoomMachine m, BlockPos pos, int ip) {
            var bus = m.panel().bus();
            var entry = bus.memberAt(pos);
            return entry != null
                    && entry.address() == ip
                    && bus.locallyAddressable(pos)
                    && router.getLevel().isLoaded(pos);
        }

        record Port(Job job, BlockPos pos, int ip, Direction side, int slot) implements Obj {
            public Object get(String key) {
                return job.portMember(this, key);
            }
        }

        private Obj port(BlockPos pos, int ip, Direction side, int slot) {
            return new Port(this, pos, ip, side, slot);
        }

        private Object portMember(Port p, String key) {
            var pos = p.pos;
            int ip = p.ip, slot = p.slot;
            var side = p.side;
            return switch (key) {
                case "side" ->
                        fn(
                                1,
                                a -> {
                                    Direction d = Direction.byName(string(arg(a, 0)));
                                    check(d != null, "E_SIDE");
                                    return port(pos, ip, d, slot);
                                });
                case "slot" ->
                        fn(
                                1,
                                a -> {
                                    long i = integer(arg(a, 0));
                                    check(i >= 0 && i < 65536, "E_OOB");
                                    return port(pos, ip, side, (int) i);
                                });
                case "count", "capacity", "free" ->
                        fn(
                                key.equals("count") ? 1 : 0,
                                a ->
                                        world(
                                                m -> {
                                                    if (!accessible(m, pos, ip))
                                                        throw new IOException("E_DEVICE_OFFLINE");
                                                    var h =
                                                            router.getLevel()
                                                                    .getCapability(
                                                                            Capabilities.ItemHandler
                                                                                    .BLOCK,
                                                                            pos,
                                                                            side);
                                                    if (h == null)
                                                        throw new IOException("E_NO_PORT");
                                                    if (slot >= h.getSlots())
                                                        throw new IOException("E_OOB");
                                                    long total = 0;
                                                    for (int i = slot < 0 ? 0 : slot;
                                                            i
                                                                    < (slot < 0
                                                                            ? h.getSlots()
                                                                            : slot + 1);
                                                            i++) {
                                                        var stack = h.getStackInSlot(i);
                                                        if (key.equals("capacity"))
                                                            total += h.getSlotLimit(i);
                                                        else if (key.equals("free"))
                                                            total +=
                                                                    Math.max(
                                                                            0,
                                                                            h.getSlotLimit(i)
                                                                                    - stack
                                                                                            .getCount());
                                                        else if (!stack.isEmpty()
                                                                && BuiltInRegistries.ITEM
                                                                        .getKey(stack.getItem())
                                                                        .toString()
                                                                        .equals(arg(a, 0)))
                                                            total += stack.getCount();
                                                    }
                                                    return total;
                                                }));
                default -> throw fault("E_METHOD " + key);
            };
        }
    }
}
