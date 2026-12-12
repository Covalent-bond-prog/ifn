package com.covalent.ifn.sequence;

public final class SequenceBatchChecks {
    public static void run() {
        int copies = SequenceBatch.firstMultiplier(128, 32, 0, 8);
        if (copies != 4) throw new AssertionError("First delivery lost the requested parallelism");
        int required = 32 * copies;
        long remaining = 128;
        while (remaining > 0) {
            int moved = SequenceBatch.accepted(1, remaining, required, true);
            if (moved != 1) throw new AssertionError("Low-bandwidth partial delivery");
            remaining -= moved;
            required -= moved;
        }
        if (required != 0) throw new AssertionError("Incomplete step");
        if (SequenceBatch.firstMultiplier(Long.MAX_VALUE, 64, 0, 16) != 16
                || SequenceBatch.firstMultiplier(128, 32, 2, 8) != 2
                || SequenceBatch.accepted(128, 128, 64, false) != 64)
            throw new AssertionError("Machine or physical port limit");
        try {
            SequenceBatch.accepted(1, Long.MAX_VALUE, 1024, true);
            throw new AssertionError("Oversized scripted step accepted");
        } catch (IllegalArgumentException expected) {
            if (!"E_SEQUENCE_BATCH".equals(expected.getMessage())) throw expected;
        }
    }
}
