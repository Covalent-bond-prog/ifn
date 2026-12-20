import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

final class LoomSeedChecks {
    private LoomSeedChecks() {}

    static void check() {
        run(false, """
                const v = vec.new(0);
                const alias = v;
                v.push(2);
                v.push(4);
                alias.set(1, v.get(1) * 10);
                let result = alias.pop() + v.get(0);
                print v.length;
                v.free();
                try { return alias.length; } catch (err) { print err; }
                return result;
                """, "1\nE_ADDRESS\n", 42);
        run(false, """
                const m = map.new(0);
                m.set("ab", 42);
                const key = "a" + "b";
                if (!m.has(key)) return -1;
                let result = m.get(key);
                print m.delete(key);
                print m.has("ab");
                print m.length;
                m.free();
                return result;
                """, "true\nfalse\n0\n", 42);
        run(true, """
                fn label(n) { return "工厂" + n; }
                class Batch {
                    constructor() { this.items = vec.new(0); this.index = map.new(0); }
                    add(n) { this.index.set(label(n), this.items.length); this.items.push(n); }
                    find(key) { return this.items.get(this.index.get(key)); }
                }
                const batch = new Batch();
                for (let i = 0; i < 128; i++) batch.add(i);
                print batch.index.length;
                const answer = batch.find("工厂42");
                batch.items.free();
                batch.index.free();
                return answer;
                """, "128\n", 42);
        run(true, """
                fn suffix(n) { return n + "🧶"; }
                let names = ["A"];
                let i = 0;
                names[i++] += suffix(42);
                let s = names[0] + true;
                print s;
                print s == "A42🧶true";
                print "A42🧶true" !== s;
                print (s > "A") && (s >= "A42🧶true") && (s < "B") && (s <= "A42🧶true");
                print i + "/" + s.length + "/" + s[3] + s[4] + s[5] + s[-1] + s[99];
                print (false + s) === ("false" + s);
                return text.number(text.slice(s, 1, 3));
                """, "A42🧶true\ntrue\nfalse\ntrue\n1/9/🧶t\ntrue\n", 42);
        run(false, """
                const p = vm.alloc(8);
                const n = text.encode("a中🧶", p);
                try { text.encode("xx", p + 7); } catch (err) { print err; }
                let copy = text.decode(p, n);
                vm.writeU8(p, 255);
                try { text.decode(p, 1); } catch (err) { print err; }
                vm.free(p);
                print copy;
                return n;
                """, "E_OOB\nE_RANGE\na中🧶\n", 8);
        run(false, """
                for (let i = 0; i < 100; i++) print "value=" + 42 + "/" + true;
                """, "value=42/true\n".repeat(100), 0);
        for (String source : List.of("vec.new('1');", "map.new(1).push(0);", "vec.new(1).set('a',1);",
                "map.new(1).get(1);", "map.new(1).set('a',true);", "let s='a';s[0]='b';",
                "text.decode('a',1);", "text.encode('b','p');", "print 'x'-'y';")) reject(source);
        byte[] small = LoomCompiler.compile("return text.size('a');");
        if (small.length >= L100Assembler.assemble(LoomStrings.assembly()).length
                || !Arrays.equals(small, LoomCompiler.compile("return text.size('a');")))
            throw new AssertionError("Runtime pruning or reproducibility");
    }

    private static void reject(String source) {
        try { LoomCompiler.compile(source); }
        catch (IllegalArgumentException error) {
            if (error.getMessage().startsWith("E_LS")) return;
            throw error;
        }
        throw new AssertionError("Accepted " + source);
    }

    private static void run(boolean development, String source, String expected, long exit) {
        byte[] code = development
                ? LoomCompiler.compile(GuestDisk.development(Map.of("/test.ls", source), null), "/test.ls")
                : LoomCompiler.compile(source);
        var cpu = new Cpu(code, false, development ? Cpu.DEVELOPMENT_DATA : 256, 0, development);
        var output = new StringBuilder();
        for (int i = 0; i < 2_000_000; i++) {
            int event = cpu.run(3);
            if (event == Cpu.BUDGET) continue;
            if (event != Cpu.SVC) throw new AssertionError("Seed fault " + event + " at " + cpu.pc);
            if (cpu.detail == 0) {
                if (cpu.r[1] != exit || !expected.contentEquals(output))
                    throw new AssertionError("Exit " + cpu.r[1] + " with output " + output + " for " + source);
                return;
            }
            if (cpu.detail != 1 || cpu.r[2] < 1 || cpu.r[2] > Machine.LINE_BYTES)
                throw new AssertionError("Unexpected syscall " + cpu.detail);
            output.append(new String(cpu.ram, (int) cpu.r[1] - cpu.base, (int) cpu.r[2], StandardCharsets.UTF_8));
            cpu.r[1] = cpu.r[2];
        }
        throw new AssertionError("Seed execution timed out");
    }
}
