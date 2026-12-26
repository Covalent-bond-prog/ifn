package com.covalent.ifn.loom.k0;

import com.covalent.ifn.loom.mpm.GitHistory;
import com.covalent.ifn.loom.mpm.MpmCatalog;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class SolverWorker implements Machine.Observer {
    public record Answer(String solution, String error, int spent) {}

    private static final int RAM = 65_536;
    private static final int THREADS = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 2);
    private static final ThreadPoolExecutor WORKERS = new ThreadPoolExecutor(THREADS, THREADS, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), Thread.ofPlatform().daemon(true).inheritInheritableThreadLocals(false)
                    .name("IFN solver ", 1).factory());
    static { WORKERS.allowCoreThreadTimeOut(true); }

    private static final class Kernel {
        static final L100Image IMAGE = load();

        private static L100Image load() {
            try (var input = SolverWorker.class.getResourceAsStream("/loom-k0/os/kernel.lvm")) {
                if (input == null) throw new IOException("E_KERNEL");
                return L100Image.decode(new String(input.readNBytes(L100Image.MAX_TEXT + 1), US_ASCII), true);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private record Snapshot(Map<String,String> files) implements GitHistory.Files {
        @Override public String read(String path) { return files.get(path); }
        @Override public boolean directory(String path) { return false; }
        @Override public void save(String path, String value) throws IOException { throw new IOException("E_READONLY"); }
    }

    private final CompletableFuture<Answer> result = new CompletableFuture<>();
    private final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
    private final Map<String,String> files, data;
    private final String path;
    private final int fuel;
    private int spent;
    private String solution, error;
    private boolean exited;

    private SolverWorker(Map<String,String> files, String path, Map<String,String> data, int fuel) {
        this.files = files;
        this.path = path;
        this.data = data;
        this.fuel = fuel;
    }

    public static CompletableFuture<Answer> submit(Map<String,String> files, String path, Map<String,String> data, int fuel) {
        if (fuel <= 0) return rejected("ERR_BUDGET");
        if (path == null || !path.startsWith("/") || !(path.endsWith(".ls") || path.endsWith(".exl")))
            return rejected("ERR_PATH");
        if (files == null || data == null || files.size() > 32 || data.size() > 1024) return rejected("ERR_SNAPSHOT");
        try {
            files = Map.copyOf(files);
            data = Map.copyOf(data);
            if (!files.containsKey(path)) return rejected("ERR_NOENT");
            if (data.getOrDefault("id", "").isBlank()) return rejected("ERR_TICKET");
            if (!bounded(files, 1 << 20) || !bounded(data, 65_536)) return rejected("ERR_SNAPSHOT");
            var worker = new SolverWorker(files, path, data, fuel);
            Runnable task = () -> worker.result.complete(worker.solve());
            WORKERS.execute(task);
            worker.result.whenComplete((answer, failure) -> {
                if (worker.result.isCancelled()) WORKERS.remove(task);
            });
            return worker.result;
        } catch (RejectedExecutionException busy) {
            return rejected("ERR_BUSY");
        } catch (NullPointerException invalid) {
            return rejected("ERR_SNAPSHOT");
        }
    }

    private static CompletableFuture<Answer> rejected(String error) {
        return CompletableFuture.completedFuture(new Answer(null, error, 0));
    }

    private static boolean bounded(Map<String,String> values, int limit) {
        for (var entry : values.entrySet()) {
            if (entry.getKey().length() > 256 || entry.getValue().length() > L100Image.MAX_TEXT) return false;
            limit -= entry.getKey().length() + entry.getValue().length();
            if (limit < 0) return false;
        }
        return true;
    }

    private static void validate(Map<String,String> values, int limit) throws IOException {
        var encoder = UTF_8.newEncoder();
        for (var entry : values.entrySet()) {
            String key = entry.getKey(), value = entry.getValue();
            if (!encoder.canEncode(key) || !encoder.canEncode(value)) throw new IOException("ERR_SNAPSHOT");
            int bytes = value.getBytes(UTF_8).length;
            limit -= bytes + key.getBytes(UTF_8).length;
            if (bytes > L100Image.MAX_TEXT || limit < 0) throw new IOException("ERR_SNAPSHOT");
        }
    }

    private static MpmCatalog.Export export(String name, int arity, MpmCatalog.Handler action) {
        return new MpmCatalog.Export(name, name, arity, 4, false, false, action);
    }

    private IOException reject(String code) {
        if (error == null) error = code;
        return new IOException(code);
    }

    private void checkTicket(String id) throws IOException {
        if (!data.get("id").equals(id)) throw reject("ERR_TICKET");
    }

    private GuestDisk volume() {
        var mpm = new GuestMpm(new MpmCatalog(List.of()));
        mpm.bindSystem(Map.of(
                "std/solver.next", export("next", 0, (disk, args) -> data.get("id")),
                "std/solver.read", export("read", 2, (disk, args) -> {
                    checkTicket(args.getFirst());
                    return data.getOrDefault(args.get(1), "");
                }),
                "std/solver.commit", export("commit", 2, (disk, args) -> {
                    checkTicket(args.getFirst());
                    if (solution != null) throw reject("ERR_DUPLICATE");
                    String value = args.get(1);
                    if (value.length() > 4096 || value.getBytes(UTF_8).length > 4096) throw reject("ERR_SOLUTION_SIZE");
                    solution = value;
                    return "QUEUED";
                })));
        return GuestDisk.mounted(mpm, new Snapshot(files));
    }

    private void checkTime() throws IOException {
        if (result.isCancelled() || Thread.currentThread().isInterrupted()) throw new IOException("ERR_CANCELLED");
        if (System.nanoTime() - deadline >= 0) throw new IOException("ERR_TIMEOUT");
    }

    private void settle(Machine vm) throws IOException {
        var memory = ByteBuffer.wrap(vm.kernel.ram).order(ByteOrder.LITTLE_ENDIAN);
        while (!vm.sleep || vm.irq != 0 || vm.pending() != 0) {
            checkTime();
            if (spent >= fuel) throw new IOException("ERR_BUDGET");
            int used = vm.tickBudget(Math.min(256, fuel - spent), 0);
            spent += used;
            vm.log.clear();
            if (error != null) throw new IOException(error);
            if (vm.fault != 0 || memory.getLong(144 - vm.kernel.base) < 0) throw new IOException("ERR_KERNEL");
            if (used == 0) throw new IOException("ERR_BLOCKED");
        }
        if (vm.taskCount() != 0) throw new IOException("ERR_BLOCKED");
        if (memory.getLong(144 - vm.kernel.base) != 1) throw new IOException("ERR_KERNEL");
    }

    private Answer solve() {
        Machine vm = null;
        try {
            checkTime();
            validate(files, 1 << 20);
            validate(data, 65_536);
            var disk = volume();
            var image = Kernel.IMAGE;
            vm = new Machine(image.code(), RAM + 640, 1, 0, image.entry(), disk);
            vm.disableLanguageServices();
            vm.observer = this;
            settle(vm);
            vm.input("");
            settle(vm);
            int admission = disk.launchCost(path.getBytes(UTF_8));
            spent += Math.min(admission, fuel - spent);
            if (spent >= fuel) throw new IOException("ERR_BUDGET");
            vm.launch(disk, path, RAM, null);
            settle(vm);
            checkTime();
            if (!exited || solution == null) throw new IOException("ERR_NO_SOLUTION");
            return new Answer(solution, null, spent);
        } catch (IOException problem) {
            return new Answer(null, problem.getMessage(), spent);
        } catch (RuntimeException | StackOverflowError | AssertionError problem) {
            return new Answer(null, "ERR_PROGRAM", spent);
        } catch (LinkageError problem) {
            return new Answer(null, "ERR_KERNEL", spent);
        } finally {
            if (vm != null) vm.stop();
        }
    }

    @Override public void output(long handle, String text) {}

    @Override public void exit(long handle, long code, String failure, int pc) {
        exited = true;
        if (error == null && (failure != null || code != 0)) error = "ERR_PROGRAM";
    }
}
