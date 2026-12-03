package com.covalent.ifn.loom;

import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import java.io.IOException;

final class ScriptEnergy {
    private static final boolean HAS_OP = ModList.get().isLoaded("brandonscore");

    private interface Operation {
        long apply(long amount, boolean simulate);
    }

    private record Face(Operation extract, Operation receive) {}

    static long move(Level level, ScriptJobs.Job.Port from, ScriptJobs.Job.Port to, long requested)
            throws IOException {
        var source = face(level, from, true);
        var dest = face(level, to, false);
        long offered = source.extract.apply(requested, true);
        if (offered == 0) return 0;
        long fit = dest.receive.apply(offered, true);
        if (fit == 0) return 0;
        long taken = source.extract.apply(fit, false);
        if (taken == 0) return 0;
        long accepted = dest.receive.apply(taken, false);
        if (accepted < taken) source.receive.apply(taken - accepted, false);
        return accepted;
    }

    private static Face face(Level level, ScriptJobs.Job.Port port, boolean extract) throws IOException {
        var fe = level.getCapability(Capabilities.EnergyStorage.BLOCK, port.pos(), port.side());
        if (HAS_OP) {
            var wide = Op.face(level, port, fe, extract);
            if (wide != null) return wide;
        }
        if (fe == null) throw new IOException("E_NO_ENERGY_PORT");
        return new Face(
                (amount, simulate) -> fe.extractEnergy((int) Math.min(amount, Integer.MAX_VALUE), simulate),
                (amount, simulate) -> fe.receiveEnergy((int) Math.min(amount, Integer.MAX_VALUE), simulate));
    }

    private static final class Op {
        static Face face(Level level, ScriptJobs.Job.Port port, IEnergyStorage fe, boolean extract) {
            var op = level.getCapability(com.brandon3055.brandonscore.capability.CapabilityOP.BLOCK,
                    port.pos(), port.side());
            if (op == null && fe instanceof com.brandon3055.brandonscore.api.power.IOPStorage wide) op = wide;
            if (op == null || (extract ? !op.canExtract() : !op.canReceive()) && fe != null) return null;
            return new Face(op::extractOP, op::receiveOP);
        }
    }

    private ScriptEnergy() {}
}
