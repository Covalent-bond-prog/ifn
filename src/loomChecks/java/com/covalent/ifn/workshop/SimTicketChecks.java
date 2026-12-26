package com.covalent.ifn.workshop;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class SimTicketChecks {
    public static void run() {
        throughput();
        quantities();
        maximumRows();
        solutions();
        grades();
        lifetime();
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new AssertionError(reason);
    }

    private static void invalid(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Invalid workshop argument accepted");
        } catch (IllegalArgumentException expected) {}
    }

    private static void throughput() {
        var max = new BigInteger("18446744073709551615");
        check(WorkshopMath.U64.equals(max) && WorkshopMath.lanes(Integer.MAX_VALUE).equals(max), "Unsigned saturation");
        check(WorkshopMath.lanes(0).signum() == 0 && WorkshopMath.charge(BigInteger.ZERO) == 0, "Idle budget");
        var previous = BigInteger.ZERO;
        for (int cu = 1; cu <= 60; cu++) {
            var limit = cu == 60 ? max : BigInteger.ONE.shiftLeft(cu + 4);
            check(WorkshopMath.lanes(cu).equals(limit) && WorkshopMath.charge(limit) == cu
                    && WorkshopMath.charge(previous.add(BigInteger.ONE)) == cu, "CU boundary " + cu);
            previous = limit;
        }
        invalid(() -> WorkshopMath.lanes(-1));
        invalid(() -> WorkshopMath.charge(BigInteger.valueOf(-1)));
        invalid(() -> WorkshopMath.charge(max.add(BigInteger.ONE)));

        var inputs = Map.of("a", 2L, "b", 3L);
        var outputs = Map.of("product", 4L, "container", 1L);
        check(WorkshopMath.fit(Long.MAX_VALUE, max, inputs, outputs, k -> Long.MAX_VALUE, k -> 3L)
                == Long.MAX_VALUE / 4, "Product would overflow a signed AE2 counter");
        check(WorkshopMath.fit(20, max, inputs, outputs, k -> k.equals("b") ? 14 : 50, k -> 0) == 4, "Scarcest input");
        check(WorkshopMath.fit(20, max, inputs, outputs, k -> 60, k -> k.equals("container") ? Long.MAX_VALUE - 2 : 0)
                == 2, "Container return space");
        check(WorkshopMath.fit(20, BigInteger.ONE, inputs, outputs, k -> 60, k -> 0) == 1, "Remaining lanes");
        check(WorkshopMath.fit(3, max, inputs, outputs, k -> 60, k -> 0) == 3, "Request cap");
        check(WorkshopMath.fit(20, max, inputs, outputs, k -> 60, k -> -1) == 0
                && WorkshopMath.fit(20, max, Map.of("a", 0L), outputs, k -> 60, k -> 0) == 0
                && WorkshopMath.fit(20, max, inputs, Map.of("product", 0L), k -> 60, k -> 0) == 0, "Invalid counters");
    }

    private static SimTicket.Material row(long quantity, boolean hard) {
        return new SimTicket.Material(hard ? "test:press" : "test:ore", BigInteger.valueOf(quantity), hard);
    }

    private static SimTicket ticket(long quantity) {
        return new SimTicket(10, 1, List.of(row(quantity, false)));
    }

    private static void quantities() {
        invalid(() -> new SimTicket(0, 0, List.of(row(1, false))));
        invalid(() -> new SimTicket(0, 1, List.of()));
        invalid(() -> new SimTicket(0, 1, Collections.nCopies(82, row(1, false))));
        invalid(() -> ticket(0));
        invalid(() -> ticket(-1));
        var limit = BigInteger.ONE.shiftLeft(128);
        invalid(() -> new SimTicket(0, 1, List.of(new SimTicket.Material("test:ore", limit, false))));
        var max = limit.subtract(BigInteger.ONE);
        var wide = new SimTicket(10, Long.MAX_VALUE, List.of(row(1, true), new SimTicket.Material("test:ore", max, false)));
        var data = wide.data();
        check(wide.batch() == Long.MAX_VALUE && wide.id().equals(data.get("id"))
                && Long.toString(Long.MAX_VALUE).equals(data.get("batch")) && "2".equals(data.get("size"))
                && "test:press".equals(data.get("item0")) && "1".equals(data.get("hard0")) && "0".equals(data.get("hard1"))
                && max.toString().equals(data.get("qty1")) && "1".equals(data.get("target0"))
                && "1000000".equals(data.get("target1")) && "8000008".equals(data.get("baselineSteps")),
                "U128 material quantities and bounded targets");
        var rounded = new SimTicket(0, 1, List.of(row(1_000_001, false), row(3, true)));
        check("2".equals(rounded.data().get("scale")) && "500001".equals(rounded.data().get("target0"))
                && "2".equals(rounded.data().get("target1")) && "3".equals(rounded.data().get("qty1")),
                "Round each target up without changing material quantities");
        check(ticket(1).budget() == 36 && wide.budget() == 40, "Verification budget per row");
        var full = new SimTicket(10, 1, Collections.nCopies(81, row(1_000_000, false)));
        check(full.budget() == 356 && full.baseline() == 648_000_000L, "Maximum tensor size");
        accept(full, "1000000,0,0,0,".repeat(80) + "1000000,0,0,0", 648_000_000L, 0, 40);
    }

    private static void maximumRows() {
        var max = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE);
        var rows = new java.util.ArrayList<SimTicket.Material>();
        for (int i = 0; i < 81; i++) rows.add(new SimTicket.Material("test:row" + i, max, false));
        String exact = "1000000,0,0,0";
        String full = (exact + ",").repeat(80) + exact;
        String invalidLast = (exact + ",").repeat(80) + "1000000,0,0,1000001";
        String dangling = (exact + ",").repeat(80) + "999997,0,0,1";
        for (int i = 0; i < rows.size(); i++) {
            var soft = rows.get(i);
            rows.set(i, new SimTicket.Material(soft.item(), max, true));
            var ticket = new SimTicket(10, Long.MAX_VALUE, rows);
            rows.set(i, soft);
            check("1000000".equals(ticket.data().get("target" + i))
                    && max.toString().equals(ticket.data().get("qty" + i)), "Scaled hard row " + i);
            reject(ticket, invalidLast, "ERR_SOLUTION");
            reject(ticket, dangling, "ERR_TOPOLOGY");
            reject(ticket, (exact + ",").repeat(i) + "999999,0,0,0" + ("," + exact).repeat(80 - i),
                    "ERR_CONSERVATION_VIOLATION");
            accept(ticket, full, 648_000_000L, 0, 40);
            check("ERR_REPLAY".equals(ticket.commit(ticket.id(), full, 60)) && ticket.ready(60)
                    && "accepted".equals(ticket.status()), "Replay after settlement at row " + i);
        }

        var threshold = new SimTicket(10, Long.MAX_VALUE, rows);
        reject(threshold, "1000000,".repeat(323) + "0", "ERR_FIT");
        String low = "0,200000,0,0,".repeat(80);
        reject(threshold, low + "3,199999,0,0", "ERR_FIT");
        accept(threshold, low + "0,200000,0,0", 437_400_000L, 16_200_000L, 30);
        String high = "0,237500,0,0,".repeat(80);
        accept(new SimTicket(10, Long.MAX_VALUE, rows), high + "0,237500,0,0", 337_162_500L, 4_050_000L, 21);
        accept(new SimTicket(10, Long.MAX_VALUE, rows), high + "3,237499,0,0", 337_162_521L, 4_050_001L, 30);
    }

    private static void reject(SimTicket ticket, String csv, String expected) {
        var result = ticket.commit(ticket.id(), csv, 15);
        check(expected.equals(result) && ticket.grade() == null && !ticket.ready(20_000), "Expected " + expected + ", got " + result);
    }

    private static void solutions() {
        var single = ticket(3);
        reject(single, null, "ERR_SOLUTION");
        for (String csv : List.of("", "3,0,0", "3,0,0,0,", "3,0,0,0,0", "3,,0,0", "3,0,0,", "3, 0,0,0",
                "-1,1,0,0", "+3,0,0,0", "3.0,0,0,0", "1000001,0,0,0", "00000003,0,0,0", "0".repeat(4097)))
            reject(single, csv, "ERR_SOLUTION");
        reject(single, "0,0,0,1", "ERR_TOPOLOGY");
        reject(single, "0,0,0,0", "ERR_FIT");
        accept(single, "3,0,0,0", 24, 0, 40);

        var mixed = new SimTicket(10, 1, List.of(row(90, false), row(10, true)));
        reject(mixed, "87,0,0,1,6,0,0,0", "ERR_CONSERVATION_VIOLATION");
        accept(mixed, "87,0,0,1,7,0,0,0", 768, 0, 39);
        var opposite = new SimTicket(10, 1, List.of(row(10, false), row(10, false)));
        reject(opposite, "13,0,0,0,7,0,0,0", "ERR_FIT");
    }

    private static void accept(SimTicket ticket, String csv, long cost, long residual, int ticks) {
        var result = ticket.commit(ticket.id(), csv, 20);
        check("OK".equals(result) && new SimTicket.Grade(cost, residual, ticks).equals(ticket.grade()),
                "Incorrect grade " + result + " " + ticket.grade());
        check(!ticket.ready(19 + ticks) && ticket.ready(20 + ticks), "Settlement time " + ticks);
    }

    private static void grades() {
        accept(ticket(8), "1,0,1,0", 31, 0, 20);
        accept(ticket(8), "0,2,0,0", 30, 0, 19);
        var pair = List.of(row(3, false), row(3, true));
        accept(new SimTicket(10, 1, pair), "3,0,0,0,3,0,0,0", 48, 0, 40);
        accept(new SimTicket(10, 1, pair), "0,0,0,1,0,0,0,0", 16, 0, 14);

        accept(ticket(100), "0,1,13,0", 374, 5, 19);
        accept(ticket(100), "0,6,10,0", 392, 6, 30);
        accept(ticket(100), "0,20,0,0", 540, 20, 30);
        accept(ticket(100), "0,30,0,0", 690, 20, 35);
        reject(ticket(100), "79,0,0,0", "ERR_FIT");
        reject(ticket(100), "121,0,0,0", "ERR_FIT");
    }

    private static void lifetime() {
        var live = ticket(8);
        var other = ticket(8);
        String csv = "0,2,0,0";
        long deadline = live.deadline();
        check(deadline == 1210 && Long.toString(deadline).equals(live.data().get("deadline")), "Ticket deadline");
        check("ERR_TICKET".equals(live.commit(other.id(), csv, 10)) && live.grade() == null, "Foreign ticket");
        check("OK".equals(live.commit(live.id(), csv, deadline - 1)), "Last valid tick");
        check("ERR_REPLAY".equals(live.commit(live.id(), "8,0,0,0", deadline - 1)), "Repeated submission");
        live.fallback("ERR_EXPIRED", deadline);
        check(live.grade().equals(new SimTicket.Grade(30, 0, 19)) && !live.ready(deadline + 17)
                && live.ready(deadline + 18), "Accepted work may finish after its submission deadline");

        check("ERR_EXPIRED".equals(other.commit(other.id(), csv, deadline)) && "ERR_EXPIRED".equals(other.status())
                && other.grade().equals(new SimTicket.Grade(64, 0, 40)), "Deadline starts the fallback");
        other.fallback("ERR_FIT", deadline + 10);
        check("ERR_EXPIRED".equals(other.commit(other.id(), csv, deadline + 20))
                && other.grade().equals(new SimTicket.Grade(64, 0, 40)) && !other.ready(deadline + 39)
                && other.ready(deadline + 40), "Fallback must be final and charged exactly once");

        long end = Long.MAX_VALUE;
        var late = new SimTicket(end - SimTicket.TTL, 1, List.of(row(8, false)));
        check("OK".equals(late.commit(late.id(), csv, end - 1)) && !late.ready(end - 1) && late.ready(end),
                "Settlement tick overflow");
        var failed = ticket(8);
        failed.fallback("ERR_BUDGET", end - 1);
        check(!failed.ready(end - 1) && failed.ready(end) && "ERR_REPLAY".equals(failed.commit(failed.id(), csv, end)),
                "Fallback tick overflow or replay");
    }
}
