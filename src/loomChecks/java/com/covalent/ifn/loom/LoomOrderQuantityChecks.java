package com.covalent.ifn.loom;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;

public final class LoomOrderQuantityChecks {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
        com.covalent.ifn.net.NetworkAddressChecks.run();
        com.covalent.ifn.client.Ipv4FieldChecks.run();
        com.covalent.ifn.pool.PoolEthernetChecks.run();
        LoomResetChecks.run();
        LoomVolumeChecks.run();
        com.covalent.ifn.loom.k0.ShellProgramChecks.run();
        ComputeProviderChecks.run();
        com.covalent.ifn.workshop.SimTicketChecks.run();
        com.covalent.ifn.loom.k0.SolverWorkerChecks.run();
        LoomHardwareChecks.run();

        String source = """
                import "std/pattern_provider" as pp
                import "std/sequence" as sq
                fn run(o: pp.Order) -> Int {
                    let m = bind("type:minecraft:barrel").one()
                    io o.input to m.input with "minecraft:stone" x 4294967296
                    wait(m.output.count("minecraft:stone") >= 9223372036854775807, 200)
                    sq.put(m, "alpha", "minecraft:stone", 128)
                    sq.take(m, "beta", "minecraft:glass", 9223372036854775807)
                    return 1
                }
                step publish {
                    pp.requires(run, "minecraft:stone", 9223372036854775807)
                    pp.provide("minecraft:glass", false, run)
                }
                """;
        var module = LoomProgram.compile(source);
        for (String newline : List.of("\r\n", "\r")) {
            String imported = "\uFEFF" + source.replace("\n", newline);
            if (!module.equals(LoomProgram.compile(imported))) throw new AssertionError("Published module changed with BOM or CR");
            try {
                LoomProgram.compile(imported.replace("4294967296", "0"));
                throw new AssertionError("Accepted zero count in imported script");
            } catch (IOException expected) {
                if (!expected.getMessage().startsWith("LoomScript line 5 ")) throw expected;
            }
        }
        var ops = module.functions().get("run");
        if (ops.get(1).count() != 4294967296L || ops.get(2).count() != Long.MAX_VALUE
                || ops.get(3).count() != 128 || ops.get(4).count() != Long.MAX_VALUE
                || !module.exports().getFirst().inputs().containsValue(Long.MAX_VALUE))
            throw new AssertionError("Published order quantity was truncated");
        for (String invalid : List.of("0", "-1", "9223372036854775808")) {
            try {
                LoomProgram.compile(source.replace("4294967296", invalid));
                throw new AssertionError("Accepted quantity " + invalid);
            } catch (IOException expected) {
                if (!expected.getMessage().contains("LoomScript line")) throw expected;
            }
        }
    }
}
