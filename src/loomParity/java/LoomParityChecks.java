import com.covalent.ifn.loom.ParityRuntime;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class LoomParityChecks {
    private static final int DATA_BYTES = 256;

    private record Example(String name, String source, String expected) {}

    private static String hello() throws IOException {
        String path = "/data/ifn/loomos/rom/os/lib/hello.ls";
        try (var in = LoomParityChecks.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException("Missing ROM resource " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static void main(String[] args) throws IOException {
        var examples = List.of(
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

        var failures = new AssertionError("LS output parity failed");
        for (var example : examples) {
            try {
                String reference = ParityRuntime.execute(example.source, DATA_BYTES);
                if (!reference.equals(example.expected))
                    throw new AssertionError("Expected " + example.expected + " but interpreter printed " + reference);
                String result = nativeOutput(example.source);
                if (!result.equals(reference))
                    throw new AssertionError("Interpreter printed " + reference + " but L100 printed " + result);
            } catch (Exception | AssertionError e) {
                failures.addSuppressed(new AssertionError(example.name, e));
            }
        }
        if (failures.getSuppressed().length != 0) throw failures;
        System.out.println("Interpreter and L100 stdout matched for " + examples.size() + " LS programs");
        terminal(GuestDisk.mount(Path.of(args[0])), hello());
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
