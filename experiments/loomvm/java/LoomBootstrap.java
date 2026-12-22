import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LoomBootstrap {
    private static final String OUTPUT = "/bin/output.exl";
    private static final int GRANT = 256;
    private static final long LIMIT = 20_000_000_000L;
    private final String kernel, source;
    private final Map<String, String> standard = new TreeMap<>();
    private final Map<String, String> dependencies = new TreeMap<>();
    private final Path directory, metrics;

    private LoomBootstrap(Path disk, Path toolchain, Path directory) throws IOException {
        this.directory = directory;
        kernel = Files.readString(disk.resolve("os/kernel.lvm"), StandardCharsets.US_ASCII);
        L100Image.decode(kernel, true);
        source = Files.readString(toolchain.resolve("lsc.ls"));
        var lib = toolchain.resolve("../../../src/main/resources/data/ifn/loomos/rom/os/lib/std").normalize();
        if (Files.isDirectory(lib)) try (var modules = Files.newDirectoryStream(lib, "*.ls")) {
            for (Path module : modules) standard.put("/os/lib/std/" + module.getFileName(), Files.readString(module));
        }
        try (var paths = Files.list(toolchain)) {
            for (Path file : paths.sorted().toList()) {
                String name = file.getFileName().toString();
                if (name.endsWith(".ls") && !name.equals("lsc.ls"))
                    dependencies.put("/" + name, Files.readString(file));
            }
        }
        for (String name : List.of("memory.asm", "strings.asm", "collections.asm", "codec.asm"))
            dependencies.put("/" + name, Files.readString(toolchain.resolveSibling("stdlib").resolve(name)));
        Files.createDirectories(directory);
        metrics = directory.resolve("metrics.tsv");
        Files.writeString(metrics, "phase\tmachine\tram_bytes\tprivate_bytes\tgrant_cu_per_tick\ttotal_cu"
                + "\tsampled_peak_bytes\timage_bytes\tcode_bytes\texit\telapsed_ms\n");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private Map<String, String> inputs(String program) {
        var data = new HashMap<>(dependencies);
        data.put("/input.ls", program);
        return data;
    }

    private void record(String phase, int grant, ToolchainMachine.Result result, String image, long start) throws IOException {
        int bytes = image == null ? 0 : L100Image.decode(image, false, true).code().length;
        long elapsed = (System.nanoTime() - start) / 1_000_000;
        String machine = result == null ? "Java seed\tNA\tNA\tNA\tNA\tNA"
                : "L100 K0\t" + Machine.DEVELOPMENT_RAM + "\t" + Cpu.DEVELOPMENT_DATA + "\t" + grant
                + "\t" + result.cu() + "\t" + result.peakBytes();
        String row = phase + "\t" + machine + "\t" + (image == null ? 0 : image.length()) + "\t" + bytes + "\t"
                + (result == null ? "OK" : result.exit()) + "\t" + elapsed;
        Files.writeString(metrics, row + "\n", StandardOpenOption.APPEND);
        System.out.println(row);
    }

    private void save(String name, String image) throws IOException {
        Path target = directory.resolve(name + ".exl");
        Path temp = Files.createTempFile(directory, name, ".tmp");
        try {
            Files.writeString(temp, image, StandardCharsets.US_ASCII);
            try { Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException fallback) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private String seed() throws IOException {
        long start = System.nanoTime();
        var disk = GuestDisk.development(Map.of(), inputs(source));
        byte[] code = LoomCompiler.compile(disk, "/data/input.ls");
        String image = L100Image.encode(code, false, 0, true);
        record("lsc-1", 0, null, image, start);
        return image;
    }

    private String compile(String phase, String compiler, String program, int grant) throws IOException {
        return generate(phase, compiler, inputs(program), grant);
    }

    private String generate(String phase, String executable, Map<String, String> data, int grant) throws IOException {
        long start = System.nanoTime();
        try (var m = new ToolchainMachine(kernel, data, standard, grant)) {
            var result = m.run(executable, LIMIT);
            String image = result.exit() == 0 ? m.file(OUTPUT) : null;
            record(phase, grant, result, image, start);
            require(result.exit() == 0, phase + " failed " + result);
            return image;
        }
    }

    private static void same(String a, String b, String phase) {
        if (a.equals(b)) return;
        int n = 0;
        while (n < a.length() && n < b.length() && a.charAt(n) == b.charAt(n)) n++;
        throw new AssertionError(phase + " changed LVM1 byte " + n + " (lengths " + a.length() + ", " + b.length() + ")");
    }

    private static void execute(ToolchainMachine m, String image, int expected) {
        var result = m.run(image, LIMIT);
        require(result.exit() == expected && result.output().isEmpty(), "Expected " + expected + ", got " + result);
    }

    private static final String PREPARE = """
            fn reserve(path, count, buf) {
                let offset = 0;
                while (offset < count) {
                    let amount = count - offset;
                    if (amount > 120) { amount = 120; }
                    if (fs.write(path, offset, buf, amount) != amount) { return -1; }
                    offset += amount;
                }
                return fs.commit(path);
            }

            let block = vm.alloc(120);
            let size = 0;
            while (true) {
                let n = fs.read("/data/previous.exl", size, block, 120);
                if (n < 0) { return -2; }
                if (n == 0) { break; }
                if (fs.write("/bin/output.exl", size, block, n) != n) { return -3; }
                size += n;
            }
            if (fs.commit("/bin/output.exl") != 0) { return -4; }
            if (fs.read("/data/full", 0, block, 1) == 1) {
                let left = 1048576 - size - text.size("/bin/output.exl") - 4 * text.size("/home/a");
                let part = left / 4;
                if (reserve("/home/a", part, block) != 0) { return -5; }
                if (reserve("/home/b", part, block) != 0) { return -6; }
                if (reserve("/home/c", part, block) != 0) { return -7; }
                if (reserve("/home/d", left - 3 * part, block) != 0) { return -8; }
                if (fs.write("/home/limit", 0, block, 1) != 1) { return -9; }
                if (fs.commit("/home/limit") != -5) { return -10; }
            }
            return 0;
            """;

    private static void interrupted(ToolchainMachine m, String compiler, boolean atCommit) {
        try { m.run(compiler, atCommit ? LIMIT : 1024, atCommit); }
        catch (AssertionError failure) {
            if (failure.getSuppressed().length == 0 && failure.getMessage().startsWith(
                    atCommit ? "cancelled before commit" : "CU limit 1024 ")) return;
            throw failure;
        }
        throw new AssertionError("Expected interrupted compilation");
    }

    private void rollback(String compiler, String previous, String prepare) {
        for (String test : List.of("syntax", "cancel", "memory", "volume")) {
            var data = inputs(test.equals("syntax") ? "let n = 6;\nreturn n * ;\n" : PREPARE);
            data.put("/previous.exl", previous);
            if (test.equals("volume")) data.put("/full", "1");
            int ram = test.equals("memory") ? 32_768 : Machine.DEVELOPMENT_RAM;
            try (var m = new ToolchainMachine(kernel, data, Map.of(), GRANT, ram)) {
                execute(m, prepare, 0);
                same(previous, m.file(OUTPUT), "Prior output");
                if (test.equals("cancel")) {
                    interrupted(m, compiler, false);
                    same(previous, m.file(OUTPUT), "CU interruption");
                    interrupted(m, compiler, true);
                } else {
                    var result = m.run(compiler, LIMIT);
                    switch (test) {
                        case "syntax" -> require(result.exit() == 2 && result.output().matches("(?s).*\\bline\\s+2\\b.*"),
                                "Missing syntax diagnostic on line 2 " + result);
                        case "memory" -> require(result.exit() == -4 && result.output().equals("E_NO_MEMORY\n"),
                                "Missing low-memory failure " + result);
                        case "volume" -> require(result.exit() == -7 && result.output().equals("E_WRITE\n"),
                                "Missing full-volume write failure " + result);
                    }
                    System.out.println(test + " rollback " + result);
                }
                same(previous, m.file(OUTPUT), test);
                execute(m, m.file(OUTPUT), 48);
                if (test.equals("cancel")) {
                    var retry = m.run(compiler, LIMIT);
                    require(retry.exit() == 0, "Retry after cancellation failed " + retry);
                    same(prepare, m.file(OUTPUT), "Retry after cancellation");
                }
            }
        }
    }

    private void assembler(String second, String third) throws IOException {
        String las = dependencies.get("/las.ls");
        require(las != null, "Missing toolchain/las.ls");
        String fromSecond = compile("las-2", second, las, GRANT);
        String fromThird = compile("las-3", third, las, GRANT);
        same(fromSecond, fromThird, "Standalone assemblers");
        String branch = """
                ADDI r1,r0,36
                ADDI r2,r0,42
                loop:
                    ADDI r1,r1,2
                    BNE r1,r2,loop
                    BEQ r1,r2,done
                    ADDI r1,r0,-1
                done:
                    SVC 0
                """;
        String image = generate("las-branch", fromThird, Map.of("/input.asm", branch), GRANT);
        try (var detached = new ToolchainMachine(kernel, Map.of(), Map.of(), GRANT)) {
            execute(detached, image, 42);
        }
        save("las-2", fromSecond);
        save("las-3", fromThird);
    }

    private void independent(String compiler) throws IOException {
        String first = compile("sample-42", compiler, "return 6 * 7;\n", GRANT);
        String second = compile("sample-48", compiler, "return 6 * 8;\n", GRANT);
        String wideSource = """
                const hi: u128 = 340282366920938463463374607431768211455;
                const lo: i128 = -170141183460469231731687303715884105728;
                if (hi / io.u128("18446744073709551616") != io.u128(18446744073709551615)) { return 1; }
                if (lo >= 0 || text.decimal(lo + 1) != "-170141183460469231731687303715884105727") { return 2; }
                let n = io.ubigint(hi);
                n += 1;
                if (n * 2 != 2 * n || n % 10 != 6 || n <= 10) { return 3; }
                if (io.bigint("-5") - 4 != -9) { return 4; }
                if (io.bigint(0)) { return 8; }
                if (!hi) { return 8; }
                let checks = 0;
                try { let a = hi + 1; } catch (e) { if (e == "E_RANGE") { checks += 10; } }
                try { let b = lo - 1; } catch (e) { if (e == "E_RANGE") { checks += 10; } }
                try { let c = io.ubigint(-1); } catch (e) { if (e == "E_RANGE") { checks += 10; } }
                try { let d = n / 0; } catch (e) { if (e == "E_DIV_ZERO") { checks += 12; } }
                return checks;
                """;
        String wide = compile("wide-io",compiler,wideSource,GRANT);
        String report = compile("mpm-html", compiler, """
                import "/os/lib/mpm/html.mpm" as html;
                import "@1" as git;
                git.init("/home");
                if (html.heading("A&B") != "<h1>A&amp;B</h1>") { return 1; }
                try { html.row("invalid"); } catch (e) { return 42; }
                return 2;
                """, GRANT);
        try (var detached = new ToolchainMachine(kernel, Map.of(), Map.of(), GRANT)) {
            execute(detached, first, 42);
            execute(detached, second, 48);
            execute(detached, report, 42);
            execute(detached, wide, 42);
        }
        if (!standard.isEmpty()) {
            String program = compile("system-bindings",compiler,"""
                    import "std/time" as clock;
                    import "std/fs" as files;
                    const n: u128 = 18446744073709551616;
                    io "from" to "to" with "minecraft:sand" x n timeout 777;
                    if (files.read("/home/value") == "READY") { return clock.tick(); }
                    return -1;
                    """, GRANT);
            var api = new GuestMpm(new com.covalent.ifn.loom.mpm.MpmCatalog(List.of()));
            api.bindSystem(Map.of(
                    "std/io.move", new com.covalent.ifn.loom.mpm.MpmCatalog.Export("move","move",4,8,true,false,(disk,args) -> {
                        require(args.equals(List.of("from","to","minecraft:sand","18446744073709551616")),"wide move " + args);
                        return "";
                    }),
                    "std/io.poll", new com.covalent.ifn.loom.mpm.MpmCatalog.Export("poll","poll",1,16,true,false,(disk,args) -> {
                        require(args.equals(List.of("777")),"wide timeout");
                        return "1";
                    }),
                    "std/time.tick", new com.covalent.ifn.loom.mpm.MpmCatalog.Export("tick","tick",0,4,false,false,(disk,args) -> "42"),
                    "std/fs.read", new com.covalent.ifn.loom.mpm.MpmCatalog.Export("read","read",1,4,false,false,(disk,args) -> disk.read(args.getFirst()))));
            try (var detached = new ToolchainMachine(kernel, Map.of(), Map.of("/home/value", "READY"), GRANT,
                    Machine.DEVELOPMENT_RAM, api)) { execute(detached,program,42); }
        }
        String prepare = compile("rollback-helper", compiler, PREPARE, GRANT);
        require(prepare.length() > second.length(), "Volume test requires replacement growth");
        rollback(compiler, second, prepare);
    }

    private void run(Path extra) throws IOException {
        String first = seed();
        String second = compile("lsc-2", first, source, GRANT);
        if (Boolean.getBoolean("loom.quick")) {
            save("lsc-1", first);
            save("lsc-2", second);
            System.out.println("Quick run finished at stage 2. Stage 3 and acceptance tests skipped.");
            return;
        }
        String third = compile("lsc-3", second, source, GRANT);
        same(second, third, "Stages 2 and 3");
        same(third, compile("lsc-3-replay", second, source, 137), "Alternate CU grant");
        independent(third);
        assembler(second, third);
        save("lsc-1", first);
        save("lsc-2", second);
        save("lsc-3", third);
        System.out.println("K0 stage 2/3 fixed point, alternate grant, standalone assembler, detached execution and rollback checks passed");
        if (extra != null) {
            String image = compile("program", third, Files.readString(extra), GRANT);
            save("program", image);
            System.out.println("Wrote " + directory.resolve("program.exl"));
        }
    }

    private void utilities(Path compiler, Path sources, List<String> names) throws IOException {
        String third = Files.readString(compiler, StandardCharsets.US_ASCII);
        for (String name : names) {
            String program = Files.readString(sources.resolve(name + ".ls"));
            String image = compile(name, third, program, GRANT);
            L100Image.decode(image, false);
            var boot = new TreeMap<>(standard);
            boot.put("/home/" + name + ".ls", program);
            byte[] code = LoomCompiler.compile(new GuestDisk(boot, null), "/home/" + name + ".ls");
            LoomUtilsChecks.verify(kernel, image, name);
            LoomUtilsChecks.verify(kernel, L100Image.encode(code, false, 0), name);
            save(name, image);
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length >= 7 && args[0].equals("--utils")) {
            new LoomBootstrap(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]))
                    .utilities(Path.of(args[4]), Path.of(args[5]), List.of(args).subList(6, args.length));
            return;
        }
        if (args.length < 3 || args.length > 4)
            throw new IllegalArgumentException("LoomBootstrap DISK TOOLCHAIN OUTPUT [SOURCE]");
        new LoomBootstrap(Path.of(args[0]), Path.of(args[1]), Path.of(args[2]))
                .run(args.length == 4 ? Path.of(args[3]) : null);
    }
}
