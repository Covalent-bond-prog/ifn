package com.covalent.ifn.loom.k0;

import com.covalent.ifn.workshop.SimTicket;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class SolverWorkerChecks {
    private static final String API = "/os/lib/std/solver.ls";
    private static final String SCRIPT = "/home/solver.ls";
    private static final String HEAD = "import \"std/solver\" as solver; let id = solver.next(); ";
    private static final String SUBMIT = "solver.commit(id, solver.read(id, \"target0\"));";
    private static final int FUEL = 131_072;

    private static String resource(String path) throws IOException {
        try (var input = SolverWorkerChecks.class.getResourceAsStream("/data/ifn/loomos/rom" + path)) {
            if (input == null) throw new IOException(path);
            return new String(input.readAllBytes(), UTF_8);
        }
    }

    private static SolverWorker.Answer execute(String source, String value, int fuel) throws Exception {
        var files = Map.of(SCRIPT, HEAD + source, API, resource(API));
        return SolverWorker.submit(files, SCRIPT, Map.of("id","test", "target0",value), fuel).get(5, TimeUnit.SECONDS);
    }

    private static void failed(String error, SolverWorker.Answer answer) {
        if (answer == null || !error.equals(answer.error()) || answer.solution() != null)
            throw new AssertionError(error + " expected, got " + answer);
    }

    private static void solved(String expected, SolverWorker.Answer answer) {
        if (!expected.equals(answer.solution()) || answer.error() != null || answer.spent() <= 0)
            throw new AssertionError("Incorrect solver output " + answer);
    }

    public static void run() throws Exception {
        String raw = "  17,\u5de5\u5382\ud83e\uddf6\n";
        var files = new HashMap<>(Map.of(SCRIPT, HEAD + """
                if (solver.read(id,"missing") != "") { exit(1); }
                if (solver.commit(id,solver.read(id,"target0")) != "QUEUED") { exit(2); }
                """, API, resource(API)));
        var data = new HashMap<>(Map.of("id","test", "target0",raw));
        var submitted = SolverWorker.submit(files, SCRIPT, data, FUEL);
        files.clear();
        data.clear();
        solved(raw, submitted.get(5, TimeUnit.SECONDS));
        var source = execute(SUBMIT, raw, FUEL);
        solved(raw, source);
        solved(raw, execute(SUBMIT, raw, source.spent()));
        failed("ERR_BUDGET", execute(SUBMIT, raw, source.spent() - 1));
        var image = L100Image.encode(LoomCompiler.compile(HEADLESS), false, 0);
        String executable = "/home/solver.exl";
        solved(raw, SolverWorker.submit(Map.of(executable, image), executable,
                Map.of("id","test","target0",raw), FUEL).get(5, TimeUnit.SECONDS));
        failed("ERR_NO_SOLUTION", execute("exit(0);", "", FUEL));
        failed("ERR_TICKET", execute("solver.commit(\"old\", \"x\");", "", FUEL));
        failed("ERR_TICKET", execute("solver.read(\"old\", \"target0\");" + SUBMIT, "", FUEL));
        failed("ERR_DUPLICATE", execute(SUBMIT + SUBMIT, "", FUEL));
        solved("1".repeat(4096), execute(SUBMIT, "1".repeat(4096), FUEL));
        failed("ERR_SOLUTION_SIZE", execute(SUBMIT, "\u5de5".repeat(1366), FUEL));
        failed("ERR_PROGRAM", execute(SUBMIT + "exit(1);", "", FUEL));
        failed("ERR_BLOCKED", execute("print(readLine());", "", FUEL));
        failed("ERR_PROGRAM", execute("mpm.call(\"std/time.tick\");" + SUBMIT, "", FUEL));
        var limited = execute(SUBMIT + "while (true) {}", "ignored", FUEL);
        failed("ERR_BUDGET", limited);
        if (limited.spent() != FUEL) throw new AssertionError("Fuel accounting");
        solved("read-only", execute("""
                let p = vm.alloc(8);
                fs.write("/home/probe.ls",0,p,1);
                if (fs.commit("/home/probe.ls") != -3) { exit(1); }
                if (fs.read("/home/probe.ls",0,p,1) != -2) { exit(2); }
                solver.commit(id,"read-only");
                """, "", FUEL));
        var sample = Map.of("id","test", "size","2", "target0","33", "target1","33");
        for (String name : new String[]{"greedy", "descent"}) {
            String path = "/os/lib/" + name + ".ls";
            var programs = Map.of(API, resource(API), path, resource(path));
            var answer = SolverWorker.submit(programs, path, sample, FUEL).get(5, TimeUnit.SECONDS);
            solved(name.equals("greedy") ? "1,1,4,0,1,1,4,0" : "0,0,0,11,0,0,0,0", answer);
        }
        maximumRows();
        queueRecovery();
    }

    private static void maximumRows() throws Exception {
        var max = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE);
        var rows = new ArrayList<SimTicket.Material>();
        for (int i = 0; i < 81; i++) rows.add(new SimTicket.Material("test:row" + i, max, true));
        int fuel = (32 + 4 * rows.size()) * 4096;
        for (String name : new String[]{"greedy", "descent"}) {
            String path = "/os/lib/" + name + ".ls";
            var files = Map.of(API, resource(API), path, resource(path));
            var ticket = new SimTicket(10, Long.MAX_VALUE, rows);
            var data = ticket.data();
            var answer = SolverWorker.submit(files, path, data, fuel).get(5, TimeUnit.SECONDS);
            if (answer.error() != null || answer.spent() <= 0 || answer.spent() > fuel)
                throw new AssertionError("Maximum ticket " + name + " " + answer);
            int needed = answer.spent();
            var shortfall = SolverWorker.submit(files, path, data, needed - 1).get(5, TimeUnit.SECONDS);
            failed("ERR_BUDGET", shortfall);
            if (shortfall.spent() != needed - 1) throw new AssertionError("Incorrect failed solve charge");
            var retry = SolverWorker.submit(files, path, data, needed).get(5, TimeUnit.SECONDS);
            if (!answer.equals(retry)) throw new AssertionError("Non-deterministic retry for " + name);
            var expected = name.equals("greedy") ? new SimTicket.Grade(266_143_239L, 0, 17)
                    : new SimTicket.Grade(216_619_398L, 0, 14);
            if (!"OK".equals(ticket.commit(ticket.id(), retry.solution(), 20)) || !expected.equals(ticket.grade()))
                throw new AssertionError("Maximum ticket failed verification " + name + " " + ticket.grade());
        }
    }

    private static void queueRecovery() throws Exception {
        var caller = Thread.currentThread();
        int workers = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 2);
        var started = new CountDownLatch(workers);
        var release = new CountDownLatch(1);
        var gates = new ArrayList<CompletableFuture<Void>>();
        var waiting = new ArrayList<CompletableFuture<SolverWorker.Answer>>();
        var files = Map.of(SCRIPT, HEAD + SUBMIT, API, resource(API));
        var data = Map.of("id", "test", "target0", "recovered");
        CompletableFuture<SolverWorker.Answer> replacement;
        try {
            for (int i = 0; i < 8 && gates.size() < workers; i++) {
                var gate = SolverWorker.submit(Map.of(SCRIPT, "while (true) {}"), SCRIPT, data, FUEL).thenRun(() -> {
                    if (Thread.currentThread() == caller) return;
                    started.countDown();
                    try {
                        if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Queue gate timed out");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(interrupted);
                    }
                });
                if (!gate.isDone()) gates.add(gate);
            }
            if (!started.await(5, TimeUnit.SECONDS)) throw new AssertionError("Solver workers did not start");
            for (int i = 0; i < 16; i++) waiting.add(SolverWorker.submit(files, SCRIPT, data, FUEL));
            if (waiting.stream().anyMatch(CompletableFuture::isDone)) throw new AssertionError("Premature queue rejection");
            failed("ERR_BUSY", SolverWorker.submit(files, SCRIPT, data, FUEL).getNow(null));
            if (!waiting.get(7).cancel(false)) throw new AssertionError("Queued cancellation failed");
            replacement = SolverWorker.submit(files, SCRIPT, data, FUEL);
            if (replacement.isDone()) throw new AssertionError("Cancellation failed to release a slot");
            failed("ERR_BUSY", SolverWorker.submit(files, SCRIPT, data, FUEL).getNow(null));
        } finally {
            waiting.forEach(task -> task.cancel(false));
            release.countDown();
        }
        for (var gate : gates) gate.get(5, TimeUnit.SECONDS);
        solved("recovered", replacement.get(5, TimeUnit.SECONDS));
        solved("fresh", execute(SUBMIT, "fresh", FUEL));
    }

    private static final String HEADLESS = """
            let id = mpm.call("std/solver.next");
            let value = mpm.call("std/solver.read",id,"target0");
            mpm.call("std/solver.commit",id,value);
            """;

    public static void main(String[] args) throws Exception { run(); }
}
