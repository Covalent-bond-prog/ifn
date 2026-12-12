package com.covalent.ifn.pool;

import java.util.List;
import java.util.stream.IntStream;

public final class PoolEthernetChecks {
    public static void run() {
        for (int ports = 1; ports <= 10; ports++) {
            var row = IntStream.range(0, ports).boxed().toList();
            expect(PoolEthernet.contiguous(row, port -> List.of(port - 1, port + 1)) == (ports >= 2 && ports <= 9));
        }
        expect(!PoolEthernet.contiguous(List.of(0, 1, 3), port -> List.of(port - 1, port + 1)));
        expect(PoolEthernet.contiguous(List.of(0, 2, 3, 1), port -> port == 0 ? List.of(1, 2, 3) : List.of(0)));
    }

    private static void expect(boolean valid) {
        if (!valid) throw new AssertionError("Ethernet port grouping");
    }
}
