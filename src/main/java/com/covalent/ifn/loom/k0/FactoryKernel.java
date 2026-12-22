package com.covalent.ifn.loom.k0;

import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.loom.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;

public final class FactoryKernel implements Machine.Observer {
    private static L100Image image;
    private final FactoryRouterBlockEntity router;
    private final Map<Integer, Process> jobs = new LinkedHashMap<>();
    private final Map<Long, Process> handles = new HashMap<>();
    private LoomMachine host;
    private Machine vm;
    private UUID identity, boot;
    private int memory, io, phase;
    private long retry, consumed;
    private String diagnostic = "OFF";

    public FactoryKernel(FactoryRouterBlockEntity router) { this.router = router; }
    public UUID identity() { return identity; }
    public String status() { return "LoomOS K0 / L100 " + diagnostic + " · " + consumed + " CU · " + jobs.size() + " PID"; }
    public boolean ready() { return phase == 2; }

    private static L100Image image() throws IOException {
        if (image == null) {
            try (var input = FactoryKernel.class.getResourceAsStream("/loom-k0/os/kernel.lvm")) {
                if (input == null) throw new IOException("E_KERNEL");
                image = L100Image.decode(new String(input.readAllBytes(), StandardCharsets.US_ASCII), true);
            }
        }
        return image;
    }

    private void ensure(LoomMachine m) throws IOException {
        var hw = m.status();
        hw.requireReady();
        int bandwidth = m.memorySlot().ioPerTick();
        if (vm != null && m.equals(host) && identity.equals(m.panel().machine()) && boot.equals(hw.disk())) {
            if (hw.memory() == memory && bandwidth == io) return;
            if (ready()) {
                vm.resize(hw.memory(),bandwidth);
                memory = hw.memory();
                io = bandwidth;
                return;
            }
        }
        shutdown();
        var kernel = image();
        memory = hw.memory();
        io = bandwidth;
        vm = new Machine(kernel.code(), memory, io, 0, kernel.entry(), new GuestDisk(Map.of(), null));
        vm.observer = this;
        host = m;
        identity = m.panel().machine();
        boot = hw.disk();
        consumed = 0;
        diagnostic = "BOOT";
    }

    public void schedule() {
        long now = router.getLevel().getGameTime();
        if (vm == null && now < retry) return;
        try {
            ensure(LoomMachine.at(router));
            if (!ready() || !jobs.isEmpty() || !vm.sleep || vm.irq != 0) ScriptJobs.schedule(host);
        } catch (IOException | RuntimeException e) {
            shutdown();
            diagnostic = e.getMessage();
            retry = now + 20;
        }
    }

    public void shutdown() {
        if (vm != null) {
            ScriptJobs.shutdown(host);
            vm.stop();
            router.services().offline();
            LoomLogin.disconnect(identity);
        }
        for (var p : jobs.values()) p.job.end("STOP E_FACTORY_CHANGED");
        handles.clear();
        jobs.clear();
        phase = 0;
        vm = null;
        host = null;
        identity = boot = null;
        diagnostic = "OFF";
        retry = 0;
    }

    private static final class Process {
        final ScriptJobs.Job job;
        final String path, target, source, original;
        final ProcessFiles files;
        final UUID user;
        final BooleanSupplier delegated;
        int due;
        long handle;
        boolean paused;
        final ProcessPipe pipe;
        ShellRunner shell;
        Process parent;

        Process(ScriptJobs.Job job, String path, String target, String source, ProcessFiles files,
                UUID user, BooleanSupplier delegated, ProcessPipe pipe) throws IOException {
            this.pipe = pipe;
            this.job = job;
            this.path = path;
            this.target = target;
            this.source = source;
            this.files = files;
            this.user = user;
            this.delegated = delegated;
            original = target == null || target.isEmpty() ? null : files.read(target);
            due = Math.max(1, (source.getBytes(StandardCharsets.UTF_8).length + 126) / 127)
                    * (GuestDisk.script(path) || path.endsWith(".sh") ? 12 : 4);
        }
    }

    public int submit(LoomMachine m, String path, String target, UUID user, BooleanSupplier delegated) throws IOException {
        return submit(m, path, target, user, delegated, ScriptJobs.Invocation.DEFAULT);
    }

    public int submit(LoomMachine m, String path, String target, UUID user, BooleanSupplier delegated,
                      ScriptJobs.Invocation invocation) throws IOException {
        var plan = target == null && LoomVolume.utility(path)
                ? new LoomTextCommands.Pipeline(List.of(), null, false) : null;
        return submit(m, path, target, user, delegated, invocation, plan);
    }

    public int submit(LoomMachine m, String path, String target, UUID user, BooleanSupplier delegated,
                      ScriptJobs.Invocation invocation, LoomTextCommands.Pipeline plan) throws IOException {
        ensure(m);
        boolean shell = path.endsWith(".sh");
        if (shell && target != null && !target.isEmpty()) throw new IOException("E_SUFFIX");
        boolean nativeFile = GuestDisk.script(path) || path.endsWith(".exl") || path.endsWith(".lvm");
        boolean legacy = "legacy".equals(target) || target == null && !shell && !nativeFile;
        if (plan != null && (legacy || shell || target != null)) throw new IOException("E_PIPE");
        if (!legacy && !shell && !nativeFile) throw new IOException("E_SUFFIX");
        if (!legacy && target != null && !target.isEmpty() && (!path.endsWith(".ls") || !target.endsWith(".exl")))
            throw new IOException("E_SUFFIX");
        var mount = m.mount(path);
        String source = mount.volume().read(mount.name());
        if (source == null) throw new IOException("E_NOENT " + path);
        var job = ScriptJobs.submit(m, path, user, delegated, invocation);
        try {
            if (legacy) {
                job.legacy(source);
                return job.pid();
            }
            if (target != null && !target.isEmpty() && !job.root(m)) throw new IOException("E_PERM");
            var files = job.files();
            ProcessPipe pipe = null;
            if (plan != null) {
                if (plan.target() != null && !job.root(m)) throw new IOException("E_PERM");
                pipe = new ProcessPipe(plan, files);
                job.stage(path, invocation.arguments(), invocation.stdin());
            }
            var process = new Process(job, path, target, source, files, user, delegated, pipe);
            if (shell && target == null) process.shell = new ShellRunner(path, source, invocation, job);
            jobs.put(job.pid(), process);
            ScriptJobs.schedule(host);
            return job.pid();
        } catch (IOException | RuntimeException e) {
            job.end("FAILED");
            throw new IOException(e.getMessage(), e);
        }
    }

    private void stage(Process p, ProcessPipe pipe, LoomTextCommands.Program program) throws IOException {
        var next = new Process(p.job, program.path(), null, pipe.source(program.path()), p.files, p.user, p.delegated, pipe);
        next.parent = p.shell != null ? p : p.parent;
        jobs.put(p.job.pid(), next);
    }

    private void queueShell(Process p) {
        p.due = 8;
        jobs.put(p.job.pid(), p);
    }

    private void launch(Process p) {
        try {
            if (p.shell != null) {
                jobs.remove(p.job.pid());
                if (!p.shell.loaded()) p.files.unchanged(p.path, p.source);
                else p.files.checkVolume(p.path);
                var next = p.shell.step(host, p.source);
                if (next != null) stage(p, next.pipe(), next.program());
                else if (p.shell.done()) p.shell.finish();
                else queueShell(p);
                return;
            }
            p.files.unchanged(p.path, p.source);
            if (p.path.endsWith(".sh")) {
                new ShellProgram(p.source);
                p.job.print("OK " + p.path);
                p.job.end("DONE K0");
                jobs.remove(p.job.pid());
                return;
            }
            var mpm = new GuestMpm(MpmRegistry.current().guest(host, p.user, p.delegated));
            mpm.bindSystem(FactoryCalls.bind(host, p.job, p.files));
            var disk = GuestDisk.mounted(mpm, p.files);
            var inventory = new FactorySfm(host, p.job);
            if (p.target != null) {
                if (p.path.endsWith(".ls")) {
                    var code = LoomCompiler.compile(disk, p.path);
                    if (!p.target.isEmpty()) {
                        p.files.unchanged(p.target, p.original);
                        p.files.save(p.target, L100Image.encode(code, false, 0));
                    }
                } else if (p.path.endsWith(".js")) new GuestJs(p.source, p.job.bytes() - 128);
                else if (p.path.endsWith(".sfm")) new GuestSfm(p.source, inventory, 0);
                else disk.program(p.path);
                p.job.print("OK " + (p.target.isEmpty() ? p.path : p.target));
                p.job.end("DONE K0");
                jobs.remove(p.job.pid());
                return;
            }
            try {
                p.handle = vm.launch(disk, p.path, p.job.bytes(), inventory);
            } catch (IllegalArgumentException unsupported) {
                String reason = Objects.toString(unsupported.getMessage(), "");
                if (p.pipe != null || !p.path.endsWith(".ls") || !reason.startsWith("E_LS") || reason.endsWith(" limit")
                        || reason.endsWith("circular import")) throw unsupported;
                p.job.legacy(p.source);
                p.job.print("LS compatibility · " + unsupported.getMessage());
                jobs.remove(p.job.pid());
                return;
            }
            handles.put(p.handle, p);
            com.covalent.ifn.IfnAdvancement.COFFEE_LOGIC.award(router.getLevel().getServer().getPlayerList().getPlayer(p.user));
        } catch (IOException | RuntimeException | StackOverflowError failure) {
            cancel(p.job.pid());
            p.job.print(Objects.toString(failure.getMessage(), "E_SCRIPT"));
            p.job.end("FAILED K0" + location(p));
        }
    }

    public void tick() {
        if (vm == null) return;
        try {
            ensure(LoomMachine.at(router));
            var server = router.getLevel().getServer();
            var sources = host.compute().selected();
            int grant = LoomBudget.available(server, sources, 256);
            int left = grant;
            if (ready() && grant > 0) {
                Process next = null;
                for (var p : jobs.values()) if (p.handle == 0 && !p.paused) { next = p; break; }
                if (next != null) {
                    int paid = Math.min(next.due, handles.isEmpty() ? grant : (grant + 1) / 2);
                    left -= paid;
                    next.due -= paid;
                    if (next.due == 0) launch(next);
                }
            }
            int used = grant - left + vm.tickBudget(left, 0);
            consumed += LoomBudget.spend(server, sources, used);
            vm.log.clear();
            long status = ByteBuffer.wrap(vm.kernel.ram).order(ByteOrder.LITTLE_ENDIAN).getLong(144 - vm.kernel.base);
            if (vm.fault != 0 || status < 0) throw new IOException("E_KERNEL " + status + "/" + vm.fault);
            if (!ready() && vm.sleep && vm.irq == 0 && vm.pending() == 0 && status == 1) {
                if (phase == 0) vm.input("");
                else diagnostic = "READY";
                phase++;
                if (ready()) router.services().boot(host);
            }
            for (var p : handles.values()) p.job.state("K0 " + vm.state(p.handle));
        } catch (IOException | RuntimeException problem) {
            shutdown();
            diagnostic = Objects.toString(problem.getMessage(), "E_KERNEL");
            retry = router.getLevel().getGameTime() + 20;
        }
    }

    public void cancel(int pid) {
        var p = jobs.remove(pid);
        if (p == null || p.handle == 0) return;
        handles.remove(p.handle);
        vm.revoke(p.handle);
    }
    public void pause(int pid, boolean pause) throws IOException {
        var p = jobs.get(pid);
        if (p == null) throw new IOException("E_JOB_ID");
        try { if (p.handle != 0) vm.pause(p.handle, pause); }
        catch (IllegalArgumentException ex) { throw new IOException(ex.getMessage()); }
        p.paused = pause;
    }
    public void send(int pid, String text) throws IOException {
        var p = jobs.get(pid);
        if (p == null || p.handle == 0) throw new IOException("E_NOT_WAITING");
        try { vm.send(p.handle, text); }
        catch (IllegalArgumentException ex) { throw new IOException(ex.getMessage()); }
    }
    @Override public void output(long handle, String text) {
        var p = handles.get(handle);
        if (p != null) p.job.write(text);
    }
    private static String location(Process p) {
        var shell = p.parent == null ? p.shell : p.parent.shell;
        return shell == null ? "" : shell.location();
    }

    @Override public void exit(long handle, long result, String failure, int pc) {
        var p = handles.remove(handle);
        if (p == null) return;
        jobs.remove(p.job.pid());
        p.job.flush();
        if (failure != null) {
            p.job.end("FAILED K0 " + failure + " pc=" + pc + location(p));
            return;
        }
        if (p.pipe != null) {
            try {
                if (p.parent != null) p.files.checkVolume(p.parent.path);
                if (result == 0) {
                    var next = p.pipe.advance(p.job);
                    if (next != null) {
                        stage(p, p.pipe, next);
                        return;
                    }
                } else if (p.parent == null) {
                    p.job.end("FAILED K0 exit=" + result);
                    return;
                } else p.pipe.failed(p.job);
                if (p.parent != null) {
                    p.parent.shell.resume(result);
                    queueShell(p.parent);
                    return;
                }
            } catch (IOException | RuntimeException error) {
                if (p.parent != null && error instanceof IOException io) {
                    try {
                        p.parent.shell.recover(io);
                        queueShell(p.parent);
                        return;
                    } catch (IOException fatal) {
                        p.job.end("FAILED K0 " + fatal.getMessage() + location(p));
                        return;
                    }
                }
                p.job.end("FAILED K0 " + Objects.toString(error.getMessage(), "E_PIPE") + location(p));
                return;
            }
        }
        p.job.end("DONE K0 exit=" + result);
    }
}
