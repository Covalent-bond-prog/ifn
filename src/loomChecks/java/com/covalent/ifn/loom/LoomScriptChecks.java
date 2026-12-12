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
        com.covalent.ifn.sequence.SequenceBatchChecks.run();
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
