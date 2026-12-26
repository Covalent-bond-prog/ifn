import com.covalent.ifn.loom.ParityRuntime;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class LoomParityChecks {
    private static final int DATA_BYTES = 256;

    private record Example(String name, String source, String expected, long exit, Map<String, String> files) {
        Example(String name, String source, String expected, long exit) {
            this(name, source, expected, exit, Map.of());
        }

        Example(String name, String source, String expected) {
            this(name, source, expected, 0);
        }
    }

    private static String hello() throws IOException {
        String path = "/data/ifn/loomos/rom/os/lib/hello.ls";
        try (var in = LoomParityChecks.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("Missing ROM resource " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<Example> examples() throws IOException {
        return List.of(
                new Example("arithmetic and UTF-8 output", "let x = 6; print x * 7; print \"工厂🧶\";", "42\n工厂🧶\n"),
                new Example("ROM hello.ls", hello(), "12\n"),
                new Example("recursion", """
                        function factorial(n) {
                            if (n <= 1) { return 1; }
                            return n * factorial(n - 1);
                        }
                        print factorial(5);
                        """, "120\n"),
                new Example("typed fn", "fn add(x: int, y: int) -> int { return x + y; } print add(20, 22);", "42\n"),
                new Example("arrow", "const f = (x,y) => x+y; print f(9, 4);", "13\n"),
                new Example("array update and iteration", """
                        let i = 0; const a = [3, 7]; a[i++] += 5;
                        let sum = 0; for (const n of a) { sum += n; }
                        print a[0]; print i; print a.length; print sum;
                        """, "8\n1\n2\n15\n"),
                new Example("independent instances", """
                        class Counter {
                            constructor(start) { this.value = start; }
                            add(n) { this.value += n; }
                        }
                        const a = new Counter(2); const b = new Counter(7);
                        a.add(3); print a.value; print b.value;
                        """, "5\n7\n"),
                new Example("scalar fields and strings", """
                        class Tag {
                            constructor(name) { this.name = name; this.active = true; }
                            size() { return this.name.length; }
                        }
                        const t = new Tag("工🧶");
                        print t.name; print t.active; print 3 + t.size();
                        """, "工🧶\ntrue\n6\n"),
                new Example("method return", """
                        class Meter {
                            constructor(start) { this.total = start; }
                            add(n) { this.total += n; return this.total; }
                        }
                        const meter = new Meter(10);
                        print meter.add(3) + meter.add(2); print meter.total;
                        """, "28\n15\n"),
                new Example("array alias across a call", """
                        function adjust(values, offset) { values[0] += offset; }
                        const a = [3, 7]; const alias = a;
                        adjust(alias, 4); print a[0]; print alias == a;
                        """, "7\ntrue\n"),
                new Example("indexed update across a nested call", """
                        fn twice(n) { return n + n; }
                        const a = [7, 2]; let i = 0;
                        a[i++] += twice(twice(a[i]));
                        print a[0]; print i;
                        """, "15\n1\n"),
                new Example("record", "const obj = {n:3}; obj.n += 1; print obj.n;", "4\n"),
                new Example("byte memory", """
                        const p = vm.alloc(2); vm.writeU8(p + 1, 255);
                        print vm.readU8(p + 1); vm.free(p);
                        """, "255\n"),
                new Example("byte range and freed memory", """
                        const p = vm.alloc(1);
                        try { vm.writeU8(p, 256); } catch (err) { print err; } finally { vm.free(p); }
                        try { print vm.readU8(p); } catch (err) { print err; }
                        """, "E_RANGE\nE_OOB\n"),
                new Example("bounds and finally", """
                        const a = [3, 7];
                        try { a[9] = 0; } catch(err) { print err; } finally { print "end"; }
                        """, "E_OOB\nend\n"),
                new Example("return through nested finally", """
                        function finish(n) {
                            try {
                                try { return n; } finally { n += 1; print n; }
                            } finally { n += 1; print n; }
                        }
                        print finish(40);
                        """, "41\n42\n40\n"),
                new Example("continue and break through finally", """
                        let total = 0;
                        for (let i = 0; i < 5; i++) {
                            try {
                                if (i == 1) { continue; }
                                if (i == 3) { break; }
                                total += i;
                            } finally { print i; }
                        }
                        print total;
                        """, "0\n1\n2\n3\n2\n"),
                new Example("exception across calls", """
                        function divide(n) { return 42 / n; }
                        function solve(n) {
                            try { return divide(n); } finally { print "leaving"; }
                        }
                        try { print solve(0); } catch (err) { print err; }
                        print solve(2);
                        """, "leaving\nE_DIV_ZERO\nleaving\n21\n"),
                new Example("short circuit and side effects", """
                        let i = 0;
                        print 0 && i++; print true || (1 / 0 == 0);
                        print i || i++; print i;
                        """, "0\ntrue\n0\n1\n"),
                new Example("mixed print evaluation order", """
                        function twice(n) { print n; return n * 2; }
                        let i = 3;
                        print "batch " + i++ + "/" + twice(i++) + "=" + (i == 5);
                        try { print "never" + (1 / 0); } catch (err) { print err; }
                        """, "4\nbatch 3/8=true\nE_DIV_ZERO\n"),
                new Example("concatenation and UTF-16 length", """
                        let n = 3; print (2*n) + " cards"; print "中🧶".length;
                        """, "6 cards\n3\n"));
    }

    private static List<Example> compilerExamples() {
        return List.of(
                new Example("module import", """
                        import "counter.ls" as counter;
                        print counter.plus(29);
                        return counter.start;
                        """, "42\n", 13, Map.of("/counter.ls", "let start = 13; fn plus(x) { return x + start; }")),
                new Example("bitwise and unsigned shift", """
                        let packed = (5 << 8) | 7;
                        print packed & 255;
                        print (packed >> 8) ^ 3;
                        print -16 >> 2;
                        return -1 >>> 60;
                        """, "7\n6\n-4\n", 15),
                new Example("vector growth", """
                        let v = vec.new(1);
                        v.push(4); v.push(9);
                        v.set(0, v.get(0) + 3);
                        print v.length;
                        let sum = v.pop() + v.pop();
                        v.free();
                        return sum;
                        """, "2\n", 16),
                new Example("map collision and deletion", """
                        let m = map.new(0);
                        m.set("Aa", 15); m.set("BB", 27);
                        print m.length; print m.delete("Aa"); print m.has("Aa");
                        let result = m.get("BB");
                        m.free();
                        return result;
                        """, "2\ntrue\nfalse\n", 27),
                new Example("UTF-8 codec round trip", """
                        let p = vm.alloc(16);
                        let n = text.encode("A中🧶", p);
                        let s = text.decode(p, n);
                        vm.free(p);
                        print s; print s.length;
                        return n;
                        """, "A中🧶\n4\n", 8),
                new Example("file commit and readback", """
                        let p = vm.alloc(8);
                        let n = text.encode("K0", p);
                        print fs.write("/home/pass.txt", 0, p, n);
                        print fs.commit("/home/pass.txt");
                        vm.writeU8(p, 88);
                        let count = fs.read("/home/pass.txt", 0, p, 8);
                        print text.decode(p, count);
                        return count;
                        """, "2\n0\nK0\n", 2),
                new Example("fault dividing by zero", "let divisor = 0; print 6 / divisor;", "E_DIV_ZERO\n", -5),
                new Example("fault in UTF-8 codec", """
                        let p = vm.alloc(1);
                        vm.writeU8(p, 255);
                        print text.decode(p, 1);
                        """, "E_RANGE\n", -2),
                new Example("fault reading freed memory", """
                        let p = vm.alloc(2);
                        vm.free(p);
                        return vm.readU8(p);
                        """, "E_OOB\n", -1),
                new Example("relative imports, shared dependency", """
                        import "pkg/main" as pkg;
                        import "pkg/state";
                        print pkg.run();
                        return state.count;
                        """, "42\n", 2, Map.of(
                                "/pkg/main.ls", "import 'state'; fn run() { return state.inc() + 40; }",
                                "/pkg/state.ls", "let count=1; fn inc(){ count+=1; return count; }")),
                new Example("named words and U32", """
                        let p = vm.alloc("buf", 8);
                        vm.writeU32(p+4,4294967295);
                        let v = vm.readU32(vm.address("buf")+4);
                        try { vm.alloc("buf", 4); } catch (e) { print e; }
                        vm.free(p);
                        return v;
                        """, "E_ALLOC\n", 4294967295L),
                new Example("Unicode scalar boundaries and comparisons", """
                        let word = "线" + text.fromCodePoint(129526);
                        print word[1] + word[2];
                        print word == "线🧶";
                        print text.slice(word, 0, 1) < word;
                        return text.number(text.decimal(-9001));
                        """, "🧶\ntrue\ntrue\n", -9001),
                new Example("stale vector alias", """
                        let v = vec.new(0);
                        const old = v;
                        v.free();
                        v = vec.new(1);
                        try { old.push(9); } catch(e) { print e == "E_ADDRESS"; }
                        let n = v.length;
                        v.free();
                        return n;
                        """, "true\n", 0),
                new Example("wide integer arithmetic", """
                        const hi: u128 = 340282366920938463463374607431768211455;
                        print io.ubigint(hi) + 1;
                        print 3 * io.i128(-7);
                        try { print hi + 1; } catch(e) { print e; }
                        try { print io.ubigint(0) - 1; } catch(e) { print e; }
                        try { print hi / 0; } catch(e) { print e; }
                        return 42;
                        """, "340282366920938463463374607431768211456\n-21\nE_RANGE\nE_RANGE\nE_DIV_ZERO\n", 42),
                new Example("signed arithmetic boundaries", """
                        let low = -9223372036854775807 - 1;
                        print low;
                        print low / -1;
                        print 9223372036854775807;
                        return low;
                        """, "-9223372036854775808\n-9223372036854775808\n9223372036854775807\n", Long.MIN_VALUE));
    }

    private static BitSet selection(List<Example> examples) {
        String cases = System.getProperty("loom.cases", "").strip();
        BitSet selected = new BitSet();
        if (cases.isEmpty()) selected.set(0, examples.size());
        else for (String token : cases.split(",", -1)) {
            String name = token.strip().toLowerCase(Locale.ROOT);
            if (name.matches("[0-9]+(-[0-9]+)?")) {
                String[] pair = name.split("-");
                int first = Integer.parseInt(pair[0]), last = Integer.parseInt(pair[pair.length - 1]);
                if (first < 1 || last < first || last > examples.size())
                    throw new IllegalArgumentException("Invalid loom.cases index " + token);
                selected.set(first - 1, last);
            } else {
                boolean found = false;
                for (int i = 0; i < examples.size(); i++) {
                    if (name.isEmpty() || !examples.get(i).name.toLowerCase(Locale.ROOT).contains(name)) continue;
                    selected.set(i);
                    found = true;
                }
                if (!found) throw new IllegalArgumentException("Unknown loom.cases filter " + token);
            }
        }
        return selected;
    }

    private static Map<String, String> libraries(Path toolchain) throws IOException {
        var files = new HashMap<String, String>();
        for (String name : List.of("memory.asm", "strings.asm", "collections.asm", "codec.asm"))
            files.put("/" + name, Files.readString(toolchain.resolveSibling("stdlib").resolve(name)));
        return files;
    }

    private static String describe(String output, long exit) {
        return "exit=" + exit + ", stdout=" + output.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static ToolchainMachine.Result execute(String kernel, String program, Example example) {
        try (var machine = new ToolchainMachine(kernel, example.files, Map.of(), 256)) {
            return machine.run(program, 2_000_000);
        }
    }

    private static void compilers(String kernel, String compiler, Map<String, String> libraries, Example example) {
        var data = new HashMap<>(libraries);
        data.putAll(example.files);
        data.put("/input.ls", example.source);
        var volume = GuestDisk.development(Map.of(), data);
        byte[] seedCode = LoomCompiler.compile(volume, "/data/input.ls");
        var seed = execute(kernel, L100Image.encode(seedCode, false, 0, true), example);
        if (seed.exit() != example.exit || !seed.output().equals(example.expected))
            throw new AssertionError("Expected " + describe(example.expected, example.exit)
                    + " but Java seed produced " + describe(seed.output(), seed.exit()));
        String program;
        try (var machine = new ToolchainMachine(kernel, data, Map.of(), 256)) {
            var compilation = machine.run(compiler, 1_000_000_000L);
            if (compilation.exit() != 0)
                throw new AssertionError("Guest compilation failed with " + describe(compilation.output(), compilation.exit()));
            program = machine.file("/bin/output.exl");
        }
        var guest = execute(kernel, program, example);
        if (example.name.equals("ROM hello.ls")) {
            L100Image.decode(program, false);
            for (int grant : new int[]{1, 2, 256}) {
                var t = new GuestTerminal(new GuestDisk(Map.of("/os/kernel.lvm", kernel, "/bin/rom.exl", program), null), grant);
                t.boot();
                runHello(t, "/bin/rom.exl", 1);
            }
        }
        if (guest.exit() != seed.exit() || !guest.output().equals(seed.output()))
            throw new AssertionError("Java seed produced " + describe(seed.output(), seed.exit())
                    + " but self-hosted compiler produced " + describe(guest.output(), guest.exit()));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1 && args.length != 3)
            throw new IllegalArgumentException("LoomParityChecks DISK [LSC-3.EXL TOOLCHAIN]");
        var boot = GuestDisk.mount(Path.of(args[0]));
        String kernel = boot.source("/os/kernel.lvm");
        var examples = new ArrayList<>(examples());
        boolean bootstrap = args.length == 3;
        if (bootstrap) examples.addAll(compilerExamples());
        String compiler = bootstrap ? Files.readString(Path.of(args[1])) : null;
        Map<String, String> libraries = bootstrap ? libraries(Path.of(args[2])) : Map.of();
        BitSet selected = selection(examples);

        var failures = new AssertionError("LS output parity failed");
        for (int i = selected.nextSetBit(0); i >= 0; i = selected.nextSetBit(i + 1)) {
            Example example = examples.get(i);
            String label = "[" + (i + 1) + "] " + example.name;
            try {
                if (bootstrap) {
                    compilers(kernel, compiler, libraries, example);
                    System.out.println("PASS " + label);
                } else {
                    String reference = ParityRuntime.execute(example.source, DATA_BYTES);
                    if (!reference.equals(example.expected))
                        throw new AssertionError("Expected " + example.expected + " but interpreter printed " + reference);
                    String result = nativeOutput(example.source);
                    if (!result.equals(reference))
                        throw new AssertionError("Interpreter printed " + reference + " but L100 printed " + result);
                }
            } catch (Exception | AssertionError e) {
                System.err.println("FAIL " + label + " " + e);
                failures.addSuppressed(new AssertionError(label, e));
            }
        }
        if (failures.getSuppressed().length != 0) throw failures;
        if (bootstrap) {
            System.out.println("Seed and self-hosted stdout and exits matched for " + selected.cardinality() + " LS programs");
            if (selected.cardinality() == examples.size()) diagnostics(kernel, compiler, libraries);
        }
        else {
            System.out.println("Interpreter and L100 stdout matched for " + selected.cardinality() + " LS programs");
            terminal(boot, hello());
        }
    }

    private static void diagnostics(String kernel, String compiler, Map<String, String> libraries) {
        var data = new HashMap<>(libraries);
        data.put("/cycle.ls", "import 'input';");
        List<String> invalid = List.of("return 1 + ;", "let bad = 9223372036854775808;", "print 'unfinished;",
                "return missing;", "const n=1; n++;", "return true;", "break;", "try {}", "import 'cycle';",
                "fn f(a){return a;} f();", "fn f(a){return a;} f(1); f(true);", "const a=[2]; a.length=7;",
                "let p=vm.alloc(1); vm.writeU8(p, true);", "map.new(0).get(5);", "let v=vec.new(0); v.pop(1);",
                "let true=1;", "fn f(n){if(n){return 7;}} f(0);", "if(true) let x=1; return x;");
        for (String source : invalid) {
            data.put("/input.ls", source);
            try {
                LoomCompiler.compile(GuestDisk.development(Map.of(), data), "/data/input.ls");
                throw new AssertionError("Seed accepted " + source);
            } catch (IllegalArgumentException expected) {
                if (!expected.getMessage().startsWith("E_LS")) throw expected;
            }
            try (var m = new ToolchainMachine(kernel, data, Map.of(), 256)) {
                var result = m.run(compiler, 100_000_000);
                if (result.exit() != 1 || !result.output().equals("line 1\n"))
                    throw new AssertionError("Guest diagnostic for " + source + " was " + result);
                try {
                    m.file("/bin/output.exl");
                    throw new AssertionError("Published invalid program " + source);
                } catch (IllegalArgumentException expected) {
                    if (!"E_NOENT".equals(expected.getMessage())) throw expected;
                }
            }
        }
        data.put("/input.ls", "print readLine();");
        try (var m = new ToolchainMachine(kernel, data, Map.of(), 256)) {
            if (m.run(compiler, 100_000_000).exit() != 0) throw new AssertionError("Guest readLine compilation");
            var disk = new GuestDisk(Map.of("/os/kernel.lvm", kernel, "/bin/echo.exl", m.file("/bin/output.exl")), null);
            var t = new GuestTerminal(disk, 2);
            t.boot();
            GuestTerminalChecks.command(t, "run /bin/echo.exl", "PID 1\nstdin 1");
            GuestTerminalChecks.command(t, "send 1 中国🧶", "中国🧶\nexit 1 = 0");
        }
        System.out.println(invalid.size() + " invalid programs rejected and self-hosted stdin passed");
    }

    private static void terminal(GuestDisk boot, String source) {
        String kernel = boot.source("/os/kernel.lvm");
        String path = "/bin/rom.exl";
        var disk = new GuestDisk(Map.of("/os/kernel.lvm", kernel, "/bin/answer.lvm", boot.source("/bin/answer.lvm")),
                Map.of("/hello.ls", source));
        byte[] code = LoomCompiler.compile(source);
        String image = L100Image.encode(code, false, 0);
        for (int grant : new int[]{1, 2, 256}) {
            var t = new GuestTerminal(disk, grant);
            t.boot();
            GuestTerminalChecks.command(t, "check /data/hello.ls", "OK");
            GuestTerminalChecks.command(t, "lsc /data/hello.ls -o " + path, "OK");
            GuestTerminalChecks.command(t, "cat " + path, image);
            runHello(t, "/data/hello.ls", 1);
            runHello(t, path, 2);
            var detached = new GuestTerminal(new GuestDisk(Map.of("/os/kernel.lvm", kernel, path, image), null), grant);
            detached.boot();
            runHello(detached, path, 1);
        }
        System.out.printf("ROM hello.ls ran from source and from %d B EXL (%d B code) at 1, 2 and 256 CU/t%n",
                image.length(), code.length);
    }

    private static void runHello(GuestTerminal t, String path, int pid) {
        String result = t.send("run " + path);
        for (int i = 0; i < 8 && !result.contains("exit "); i++) result += t.send("step");
        String expected = "PID " + pid + "\n12\nexit " + pid + " = 0\n";
        if (!result.replace("loom:/$ ", "").equals(expected)) throw new AssertionError(path + " output " + result);
        GuestTerminalChecks.command(t, "meminfo", "RAM 2048 B | free 768 B | terminal 640 B");
    }

    private static String nativeOutput(String source) throws CharacterCodingException {
        String executable = L100Image.encode(LoomCompiler.compile(source), false, 0);
        var image = L100Image.decode(executable, false);
        var cpu = new Cpu(image.code(), false, DATA_BYTES, image.entry());
        var output = new StringBuilder();
        var utf8 = StandardCharsets.UTF_8.newDecoder();
        int remaining = 200_000;
        while (remaining > 0) {
            int grant = Math.min(remaining, 7);
            int event = cpu.run(grant);
            if (cpu.spent < 1 || cpu.spent > grant) throw new AssertionError("Invalid CU charge " + cpu.spent);
            remaining -= cpu.spent;
            if (event == Cpu.BUDGET || event == Cpu.YIELD) continue;
            if (event != Cpu.SVC) throw new AssertionError("L100 fault " + event + " at PC " + cpu.pc);
            if (cpu.detail == 0) {
                if (cpu.r[1] != 0) throw new AssertionError("Unexpected exit " + cpu.r[1]);
                return output.toString();
            }
            if (cpu.detail != 1) throw new AssertionError("Unexpected SVC " + cpu.detail + " at PC " + cpu.pc);
            long address = cpu.r[1], length = cpu.r[2];
            if (length < 1 || length > 120 || address < cpu.base || address > cpu.base + cpu.ram.length - length)
                throw new AssertionError("Invalid stdout buffer " + address + " length " + length + " at PC " + cpu.pc);
            output.append(utf8.decode(ByteBuffer.wrap(cpu.ram, (int) address - cpu.base, (int) length)));
            cpu.r[1] = length;
        }
        throw new AssertionError("L100 instruction limit at PC " + cpu.pc);
    }
}
