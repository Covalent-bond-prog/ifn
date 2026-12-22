package com.covalent.ifn.loom;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class LoomScriptChecks implements LoomScript.Runtime {
    private final List<String> output = new ArrayList<>();
    private int steps;

    @Override
    public void step() {
        if (++steps > 10000) throw new AssertionError("Program failed to yield a result");
    }

    @Override
    public long tick() {
        return steps;
    }

    @Override
    public void print(String text) {
        output.add(text);
    }

    @Override
    public void allocate(int bytes) {}

    @Override
    public Object library(String name) {
        throw new AssertionError(name);
    }

    @Override
    public Object io(String op, Object from, Object to, String item, long count, long timeout) {
        output.add(op + " " + from + " " + to + " " + item + " " + count + " " + timeout);
        return count;
    }

    private void expect(String source, String... expected) {
        steps = 0;
        output.clear();
        new LoomScript(source).run(this, Map.of("vm", new ScriptMemory(512, () -> 0)));
        if (!output.equals(List.of(expected))) throw new AssertionError(output);
    }

    public static void main(String[] args) throws Exception {
        var checks = new LoomScriptChecks();
        checks.expect("\uFEFFconst label = \"工厂🧶\uFEFF\";\r\nprint label;\rprint 42;", "工厂🧶\uFEFF", "42");
        try {
            new LoomScript("\uFEFFprint 1;\r\nprint 2;\rlet = 3;");
            throw new AssertionError("Accepted malformed LoomScript");
        } catch (LoomScript.Fault expected) {
            if (!expected.getMessage().startsWith("LoomScript line 3 ")) throw expected;
        }
        checks.expect("""
                const max: u128 = 340282366920938463463374607431768211455;
                const extra = io.ubigint(max) + 1;
                print extra; print io.bigint("-7") * 6;
                try { print max + 1; } catch(e) { print e; }
                io "feed" to "sink" with "test" x extra % 10;
                """, "340282366920938463463374607431768211456", "-42", "E_RANGE", "io feed sink test 6 200");
        com.covalent.ifn.sequence.SequenceBatchChecks.run();
        checks.expect("""
                let n=3; print (4*n+1) * 2; print 12 / (2*3); print (9%4) + (6-2);
                print (2*n) + " cards"; print "x" + (3*4); print (9223372036854775807+1)*1;
                let i=0; try { print "bad" * i++; } catch (e) { print e; } print i;
                try { print (2*3)/(3-3); } catch (e) { print e; }
                try { print 5%0; } catch (e) { print e; }
                const v=5; try { v+=1; } catch (e) { print e; }
                { let v=7; print v; } print v;
                """, "26", "2", "5", "6 cards", "x12", "-9223372036854775808", "E_INTEGER", "1",
                "E_DIV_ZERO", "E_DIV_ZERO", "E_CONST v", "7", "5");
        try (var in =
                LoomScriptChecks.class.getResourceAsStream(
                        "/data/ifn/loomos/rom/os/lib/hello.ls")) {
            checks.expect(new String(in.readAllBytes(), StandardCharsets.UTF_8), "12");
        }
        checks.expect(
                """
                let i = 0; const a = [3, 7]; a[i++] += 5;
                let n = 0; for (let j=0; j<6; j++) { if(j==1){continue;} if(j==3){break;} n+=j; }
                const f = (x,y) => x+y;
                print f(a[0],n); print i;
                try { a[9] = 0; } catch(err) { print err; } finally { print "end"; }
                """,
                "10",
                "1",
                "E_OOB",
                "end");
        checks.expect(
                """
                const p = vm.alloc(2);const q = vm.alloc("named",3);vm.writeU8(q+2,255);
                print vm.readU8(vm.address("named")+2);vm.free(p);
                try { vm.readU8(p); } catch(err){print err;}
                try { vm.writeU8(q+3,1); } catch(err){print err;}
                """,
                "255",
                "E_OOB",
                "E_OOB");
        checks.expect(
                """
                io "source" to "dest" with "minecraft:iron_ingot" x 2 timeout 20;
                supply "dest" with "minecraft:iron_ingot" x 3;
                craft "minecraft:glass" x 4;
                io "source" to "dest" with "minecraft:sand" x 9223372036854775807;
                supply "dest" with "minecraft:glass" x 4294967296;
                craft "minecraft:glass" x 4097;
                """,
                "io source dest minecraft:iron_ingot 2 20",
                "supply null dest minecraft:iron_ingot 3 200",
                "craft null null minecraft:glass 4 200",
                "io source dest minecraft:sand 9223372036854775807 200",
                "supply null dest minecraft:glass 4294967296 200",
                "craft null null minecraft:glass 4097 200");
    }
}
