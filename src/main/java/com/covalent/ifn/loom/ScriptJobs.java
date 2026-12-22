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
            if (!job.finished && !job.stopped && job.machine.equals(m.panel().machine())) bytes += job.reservation;
        }
        return bytes;
    }

    public record Invocation(String directory, List<String> arguments, String stdin) {
        public Invocation(String directory, List<String> arguments) { this(directory, arguments, ""); }
        public static final Invocation DEFAULT = new Invocation("/", List.of());
        public Invocation {
            arguments = List.copyOf(arguments);
        }
        int bytes() throws IOException {
            LoomVolume.path(directory);
            int used = directory.equals("/") ? 0 : directory.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + 1;
            for (String arg : arguments) {
                LoomEncoding.require(arg);
                used += arg.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + 1;
                if (used > LoomVolume.MAX_TEXT) throw new IOException("E_ARITY");
            }
            LoomEncoding.require(stdin);
            int input = stdin.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (input > LoomVolume.MAX_TEXT) throw new IOException("E_OUTPUT_LIMIT");
            return (used + input + 7) & ~7;
        }
    }

    private static Job reserve(LoomMachine m, String path, UUID player, boolean privileged, Invocation invocation) throws IOException {
        var group = on(m);
        m.status().requireReady();
        var active =
                group.jobs.values().stream()
                        .filter(j -> j.machine.equals(m.panel().machine()) && !j.finished && !j.stopped)
                        .toList();
        if (active.size() >= 8
                || group.jobs.values().stream().filter(j -> !j.finished && !j.stopped).count() >= 128)
            throw new IOException("E_JOB_LIMIT");
        int remaining = m.memory() - m.usedMemory();
        int extra = invocation.bytes();
        if (remaining < 384 + extra) throw new IOException("E_NO_MEMORY");
        int bytes = Math.min(65536, Math.max(384 + extra, remaining / 2));
        var job = new Job(group, group.nextId++, m, path, player, privileged, bytes, extra, invocation);
        group.jobs.put(job.id, job);
        return job;
    }

    public static int start(LoomMachine m, String path, String source, UUID player, boolean privileged) throws IOException {
        var job = reserve(m, path, player, privileged, Invocation.DEFAULT);
        try { job.legacy(source); }
        catch (RuntimeException e) {
            job.group.jobs.remove(job.id);
            throw new IOException(e.getMessage(), e);
        }
        return job.id;
    }

    public static Job submit(LoomMachine m, String path, UUID player, java.util.function.BooleanSupplier delegated)
            throws IOException {
        return submit(m, path, player, delegated, Invocation.DEFAULT);
    }

    public static Job submit(LoomMachine m, String path, UUID player, java.util.function.BooleanSupplier delegated,
                             Invocation invocation) throws IOException {
        boolean owner = m.canWrite(player);
        var job = reserve(m, path, player, owner || delegated.getAsBoolean(), invocation);
        if (!owner) job.delegated = delegated;
        job.managed = true;
        job.nativeJob = true;
        job.state = "K0 LOAD";
        return job;
    }

    public static void shutdown(LoomMachine host) {
        var group = servers.get(host.router().getLevel().getServer());
        if (group == null) return;
        group.kernels.remove(host.router());
        for (Job job : group.jobs.values()) if (job.router == host.router() && !job.finished) {
            job.cancelPlan();
            job.stop("E_FACTORY_CHANGED");
            group.rpc.remove(job);
        }
    }

    static boolean live(LoomMachine m, int id) {
        var job = on(m).jobs.get(id);
        return job != null && !job.stopped && !job.finished && job.machine.equals(m.panel().machine());
    }

    public static String control(LoomMachine m, String command, String arg, UUID user, boolean admin) throws IOException {
        int split = arg.indexOf(' ');
        int id;
        try { id = Integer.parseInt(split < 0 ? arg : arg.substring(0, split)); }
        catch (NumberFormatException e) { throw new IOException("E_JOB_ID"); }
        var job = on(m).jobs.get(id);
        if (job == null || job.finished || job.stopped || !job.machine.equals(m.panel().machine()))
            throw new IOException("E_JOB_ID");
        if (!admin && !user.equals(job.owner)) throw new IOException("E_PERM");
        if (command.equals("send")) {
            if (!job.nativeJob || split < 0) throw new IOException("send <pid> <text>");
            job.router.kernel().send(id, arg.substring(split + 1));
        } else {
            if (split >= 0) throw new IOException("E_JOB_ID");
            boolean pause = command.equals("pause");
            if (job.nativeJob) job.router.kernel().pause(id, pause);
            job.paused = pause;
            job.state = pause ? "PAUSED" : "RUN";
        }
        return job.state + " " + id;
    }

    private final Set<FactoryRouterBlockEntity> kernels = new LinkedHashSet<>();
    public static void schedule(LoomMachine host) { on(host).kernels.add(host.router()); }

    public static String status(LoomMachine m, String arg, boolean stop, UUID user, boolean admin)
            throws IOException {
        var group = on(m);
        var viewer = m.router().getLevel().getServer().getPlayerList().getPlayer(user);
        if (arg.isBlank() && !stop) {
            var lines =
                    group.jobs.values().stream()
                            .filter(j -> j.machine.equals(m.panel().machine()))
                            .filter(j -> admin || user.equals(j.owner))
                            .map(j -> j.id + " " + j.state + " " + (j.entry.endsWith(".sh") ? j.entry : j.path) + " " + j.last())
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
        m.router().kernel().shutdown();
        var group = on(m);
        group.rpc.forgetMachine(m.panel().machine(), m.router().getLevel().getServer().getTickCount());
        group.jobs.values().removeIf(job -> {
            if (!job.machine.equals(m.panel().machine())) return false;
            job.cancelPlan();
            job.stop("E_FACTORY_RESET");
            job.router.loom().workshops().release(job.id);
            group.rpc.remove(job);
            return true;
        });
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var group = servers.get(event.getServer());
        if (group == null || group.jobs.isEmpty() && group.kernels.isEmpty()) return;
        int now = event.getServer().getTickCount();
        group.rpc.tick(now);
        var history = new HashMap<UUID, Integer>();
        var ordered = new ArrayList<>(group.jobs.values());
        Collections.reverse(ordered);
        for (var j : ordered)
            if (j.finished) {
                if (!j.detached) {
                    j.cancelPlan();
                    j.router.services().forget(j);
                    j.router.loom().workshops().release(j.id);
                    group.rpc.remove(j);
                    j.invocation = Invocation.DEFAULT;
                    j.capture = null;
                    j.detached = true;
                }
                if (history.merge(j.machine, 1, Integer::sum) > 8
                        || (long) now - j.lastSeen > 12000) group.jobs.remove(j.id);
            }
        var queues = new LinkedHashMap<UUID, MachineQueue>();
        for (var job : group.jobs.values()) if (!job.finished && !job.stopped) {
            var queue = queues.computeIfAbsent(job.machine, ignored -> new MachineQueue());
            if (job.prepare(now, queue.reserved)) {
                queue.reserved += job.reservation;
                if (!job.nativeJob && !job.paused) queue.workers.add(job);
            }
        }
        for (var router : group.kernels) {
            if (!router.isRemoved()) {
                var key = router.kernel().identity();
                if (key != null) queues.computeIfAbsent(key, ignored -> new MachineQueue()).router = router;
            }
        }
        group.kernels.clear();
        if (queues.isEmpty()) return;
        var factories = new ArrayList<>(queues.values());
        Collections.rotate(factories, Math.floorMod(now, factories.size()));
        for (var queue : factories) {
            var workers = queue.workers;
            if (queue.router != null && (now & 1) == 0) queue.router.kernel().tick();
            if (!workers.isEmpty()) {
                Collections.rotate(workers, Math.floorMod(now, workers.size()));
                for (var job : workers) if (!job.finished && !job.stopped) job.runSlice();
            }
            if (queue.router != null && (now & 1) != 0) queue.router.kernel().tick();
        }
    }

    private static final class MachineQueue {
        FactoryRouterBlockEntity router;
        final List<Job> workers = new ArrayList<>(2);
        int reserved;
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        var group = servers.remove(event.getServer());
        if (group != null) group.jobs.values().forEach(j -> { j.cancelPlan(); j.stop("E_SHUTDOWN"); });
    }

    public static final class Job implements LoomScript.Runtime {
        FactoryCalls.Craft craft;
        void cancelPlan() {
            if (craft != null && !craft.plan.result().isDone()) craft.plan.result().cancel(true);
            craft = null;
        }
        private final com.covalent.ifn.loom.k0.ProcessFiles files;
        private Map<String,com.covalent.ifn.loom.mpm.MpmCatalog.Export> system;
        private boolean nativeJob, paused, managed;
        private java.util.function.BooleanSupplier delegated;
        public int pid() { return id; }
        public com.covalent.ifn.loom.k0.ProcessFiles files() { return files; }
        public int bytes() { return capacity; }
        public boolean root(LoomMachine m) throws IOException {
            return privileged && (!managed || (delegated == null ? m.canWrite(owner) : delegated.getAsBoolean()));
        }
        public void state(String value) { state = value; }
        public void end(String result) {
            cancelPlan();
            state = result;
            finished = true;
            prepared = null;
        }
        public void legacy(String source) {
            var code = new LoomScript(source);
            nativeJob = false;
            state = "RUN";
            worker = Thread.ofVirtual().name("IFN-LS-" + id).start(() -> run(code));
        }
        final ScriptJobs group;
        final int id, reservation;
        int capacity;
        private Invocation invocation;
        int argc() { return 1 + invocation.arguments().size(); }
        String cwd() { return invocation.directory(); }
        String stdin() { return invocation.stdin(); }
        private final StringBuilder line = new StringBuilder();
        private StringBuilder capture;
        private int available;
        private String result;

        private int retained, transcriptBytes, transcriptLimit;
        private StringBuilder transcript;

        public void shellWrite(String text) throws IOException {
            LoomEncoding.require(text);
            int bytes = text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (bytes > transcriptLimit - transcriptBytes) throw new IOException("E_OUTPUT_LIMIT");
            transcript.append(text);
            transcriptBytes += bytes;
        }

        private void clearStage() {
            cancelPlan();
            router.services().forget(this);
            messages.clear();
            sender = "";
            messageBytes = 0;
            capture = null;
        }

        public void shellContext(Invocation shell, int bytes) throws IOException {
            int base = shell.bytes() + bytes;
            retained = base + transcriptBytes;
            if (reservation - retained < 384) throw new IOException("E_NO_MEMORY");
            transcriptLimit = Math.min(LoomVolume.MAX_TEXT, reservation - base - 384);
            if (transcript == null) transcript = new StringBuilder();
            clearStage();
            invocation = shell;
            path = entry;
            capacity = reservation - retained;
            state = "K0 SH";
        }

        public void stage(String program, List<String> args, String input) throws IOException {
            var next = new Invocation(cwd(), args, input);
            int free = reservation - retained - next.bytes();
            if (free < 384) throw new IOException("E_NO_MEMORY");
            clearStage();
            output.clear();
            path = program;
            invocation = next;
            int buffer = Math.min(LoomVolume.MAX_TEXT, (free - 384) / 3);
            if (!input.isEmpty()) {
                int stdinBytes = input.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                buffer = Math.min(buffer, Math.max(128, free - stdinBytes - 768));
            }
            available = buffer & ~7;
            capacity = free - available;
            capture = new StringBuilder();
            state = "K0 LOAD";
        }

        public void write(String text) {
            if (capture != null && available >= 0) {
                available -= text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if (available >= 0) capture.append(text);
            }
            if (transcript != null && capture != null) return;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch == '\n') flush();
                else if (line.length() < 257) line.append(ch);
            }
        }

        public void flush() {
            if (!line.isEmpty()) {
                String text = line.toString();
                line.setLength(0);
                print(text);
            }
        }

        public String captured() throws IOException {
            if (available < 0) throw new IOException("E_OUTPUT_LIMIT");
            String text = capture.toString();
            LoomEncoding.require(text);
            capture = null;
            return text;
        }

        public void publish(String text) {
            result = text;
            output.clear();
            write(text);
            flush();
        }
        String argv(String value) throws IOException {
            int index;
            try { index = Integer.parseInt(value); }
            catch (NumberFormatException badIndex) { throw new IOException("E_OOB"); }
            if (index < 0 || index >= argc()) throw new IOException("E_OOB");
            return index == 0 ? path : invocation.arguments().get(index - 1);
        }
        final UUID machine, owner, disk;
        final boolean privileged;
        final FactoryRouterBlockEntity router;
        final String entry;
        String path;
        Thread worker;
        volatile boolean finished, stopped;
        volatile String state = "RUN";
        private final Deque<String> output = new ArrayDeque<>();
        private record Message(String from, String body, int size) {}
        private final ArrayDeque<Message> messages = new ArrayDeque<>();
        private int messageBytes;
        private String sender = "";
        String offer(String from, String text) throws IOException {
            int size = 16 + from.length() + text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (messages.size() >= 16 || size > Math.min(capacity / 2, 4096) - messageBytes) throw new IOException("E_BUSY");
            messages.addLast(new Message(from, text, size));
            messageBytes += size;
            return "OK";
        }
        String receive() {
            var message = messages.pollFirst();
            if (message == null) { sender = ""; return ""; }
            sender = message.from;
            messageBytes -= message.size;
            return message.body;
        }
        String sender() { return sender; }
        String send(int pid, String body) throws IOException {
            var recipient = group.jobs.get(pid);
            if (recipient == null || recipient.stopped || recipient.finished || !recipient.machine.equals(machine))
                throw new IOException("E_JOB_ID");
            if (!privileged && !recipient.owner.equals(owner)) throw new IOException("E_PERM");
            return recipient.offer(Integer.toString(id), body);
        }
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
                int reservation, int extra, Invocation invocation) {
            this.group = group;
            this.id = id;
            this.router = m.router();
            this.machine = m.panel().machine();
            this.entry = this.path = path;
            this.owner = owner;
            this.privileged = privileged;
            this.invocation = invocation;
            this.reservation = reservation;
            this.capacity = reservation - extra;
            disk = FactoryDiskItem.id(m.drive().getInternalInventory().getStackInSlot(0));
            memory = new ScriptMemory(capacity, () -> allocated);
            files = new com.covalent.ifn.loom.k0.ProcessFiles(m,this);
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
                flush();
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
            if (Set.of("std/process", "std/time", "std/fs", "std/ae2", "std/device").contains(name)) {
                if (system == null) system = world(m -> FactoryCalls.bind(m,this,files));
                return (Obj) method -> {
                    var f = system.get(name + "." + method);
                    if (f == null) throw fault("E_METHOD " + method);
                    return fn(f.arity(), args -> {
                        var values = args.stream().map(LoomScript::display).toList();
                        String result = world(f.cost(), m -> f.handler().invoke(files,values));
                        return switch (method) {
                            case "pid", "argc", "day", "tick", "count", "size", "capacity", "free" -> Long.parseLong(result);
                            case "online", "cap", "busy", "done", "empty" -> result.equals("1");
                            case "exists", "isDir", "has" -> Boolean.parseBoolean(result);
                            default -> result;
                        };
                    });
                };
            }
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
                    return world(f.cost(), m -> MpmRegistry.invoke(f, root(m), MpmRegistry.context(m), values));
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
            return io.run(op, src, dst, item, java.math.BigInteger.valueOf(count), timeout);
        }

        @Override
        public Object wideIo(String op, Object src, Object dst, String item, java.math.BigInteger count, long timeout) {
            return io.run(op, src, dst, item, count, timeout);
        }

        public void print(String text) {
            if (!nativeJob && !line.isEmpty()) {
                text = line + text;
                line.setLength(0);
            }
            synchronized (output) {
                if (output.size() >= 32) output.removeFirst();
                output.add(LoomEncoding.prefix(text, 256));
            }
        }

        String tail(int n) throws IOException {
            if (n < 0 || n > 32) throw new IOException("E_RANGE");
            synchronized (output) {
                return String.join("\n", output.stream().skip(Math.max(0, output.size()-n)).toList());
            }
        }

        String log() {
            if (result != null) return result;
            synchronized (output) {
                String messages = String.join("\n", output);
                if (transcript == null || transcript.isEmpty()) return messages;
                if (messages.isEmpty()) return transcript.toString();
                return transcript + (transcript.charAt(transcript.length() - 1) == '\n' ? "" : "\n") + messages;
            }
        }

        String last() {
            synchronized (output) {
                if (!output.isEmpty()) return output.getLast();
                if (transcript == null || transcript.isEmpty()) return "";
                int end = transcript.length();
                if (transcript.charAt(end - 1) == '\n') end--;
                int start = transcript.lastIndexOf("\n", end - 1) + 1;
                return LoomEncoding.prefix(transcript.substring(start, Math.min(end, start + 257)), 256);
            }
        }

        void stop(String why) {
            if (finished || stopped) return;
            stopped = true;
            state = "STOP";
            print(why);
            if (nativeJob) {
                router.kernel().cancel(id);
                finished = true;
            } else worker.interrupt();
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
                if (nativeJob) {
                    files.checkVolume(entry);
                    if (!entry.equals(path)) files.checkVolume(path);
                }
                if (hw.memory() < MEMORY_BASE_USED + router.hardware().shellBytes() + router.loom().reservedBytes(m) + reserved + reservation)
                    throw new IOException("E_NO_MEMORY");
                if (privileged && managed && (delegated != null || !nativeJob && task != null) && !root(m))
                    throw new IOException("E_PERM");
                if (!nativeJob) prepared = m;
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
            DeviceSet devices = world(m -> select(m, selector));
            allocate(8 * devices.size() + 8);
            return devices;
        }

        DeviceSet select(LoomMachine m, String selector) throws IOException {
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

        boolean capability(BlockPos pos, String cap) {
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
