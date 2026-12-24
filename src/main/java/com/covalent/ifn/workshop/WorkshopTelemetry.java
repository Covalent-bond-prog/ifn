package com.covalent.ifn.workshop;

import com.covalent.ifn.display.DisplayFrame;
import java.util.WeakHashMap;

public final class WorkshopTelemetry {
    private record Snapshot(int slot, long revision, long until, DisplayFrame frame) {}
    private static final WeakHashMap<WorkshopController, Snapshot> LAST = new WeakHashMap<>();
    private WorkshopTelemetry() {}

    static void update(WorkshopSimulation.Pending job, String state) {
        var source = job.source;
        var c = source.controller();
        var ticket = job.ticket;
        var grade = ticket.grade();
        String item = source.pattern().getOutputs().getFirst().what().getId().toString();
        var frame = new DisplayFrame(c.kind().name(), item, state, ticket.batch(), ticket.baseline(),
                grade == null ? 0 : grade.cost(), grade == null ? 0 : grade.residual(),
                grade == null ? 0 : grade.ticks(), ticket.startTick(), "");
        LAST.put(c, new Snapshot(source.slot(), source.revision(), Long.MAX_VALUE, frame));
    }

    public static DisplayFrame current(WorkshopController c) {
        var previous = LAST.get(c);
        long now = c.getLevel().getGameTime();
        if (previous != null && previous.until > now && previous.revision == c.revision(previous.slot))
            return previous.frame;
        var inv = c.getInternalInventory();
        int slot = 0;
        String item = "";
        for (int i = c.kind() == WorkshopBlock.Kind.PROCESSING ? 1 : 0; i < inv.size(); i++) {
            var p = WorkshopRecipe.decode(c, inv.getStackInSlot(i));
            if (p == null || p.getOutputs().isEmpty()) continue;
            item = p.getOutputs().getFirst().what().getId().toString();
            slot = i;
            break;
        }
        var frame = new DisplayFrame(c.kind().name(), item, item.isEmpty() ? "idle" : "ready", 0,0,0,0,0,0,"");
        LAST.put(c, new Snapshot(slot, c.revision(slot), now + 20, frame));
        return frame;
    }
}
