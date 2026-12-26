package com.covalent.ifn.workshop;

import java.math.BigInteger;
import java.util.*;

public final class SimTicket {
    static final int MAX_ROWS = 81;
    static final int TTL = 1200;
    private static final int BASE_TICKS = 40;
    private static final int MAX_WEIGHT = 1_000_000;
    private static final BigInteger LIMIT = BigInteger.valueOf(MAX_WEIGHT);
    public record Material(String item, BigInteger quantity, boolean hard, boolean fluid) {
        public Material(String item, BigInteger quantity, boolean hard) { this(item,quantity,hard,false); }
    }
    public record Grade(long cost, long residual, int ticks) {}

    private final String id = UUID.randomUUID().toString();
    private final long batch, deadline, total;
    private final long[] targets;
    private final boolean[] hard;
    private final Map<String,String> data;
    private Grade grade;
    private long due;
    private String status = "pending";

    public SimTicket(long now, long batch, List<Material> materials) {
        if (batch <= 0 || materials.isEmpty() || materials.size() > MAX_ROWS) throw new IllegalArgumentException();
        this.batch = batch;
        deadline = Math.addExact(now, TTL);
        var max = BigInteger.ZERO;
        for (var row : materials) {
            if (row.quantity.signum() <= 0 || row.quantity.bitLength() > 128) throw new IllegalArgumentException();
            max = max.max(row.quantity);
        }
        var scale = max.subtract(BigInteger.ONE).divide(LIMIT).add(BigInteger.ONE);
        targets = new long[materials.size()];
        hard = new boolean[targets.length];
        var fields = new HashMap<String,String>();
        long sum = 0;
        for (int i = 0; i < targets.length; i++) {
            var row = materials.get(i);
            targets[i] = row.quantity.subtract(BigInteger.ONE).divide(scale).longValueExact() + 1;
            hard[i] = row.hard || row.fluid;
            sum += targets[i];
            fields.put("item" + i, row.item);
            fields.put("unit" + i, row.fluid ? "mB" : "item");
            fields.put("qty" + i, row.quantity.toString());
            fields.put("target" + i, Long.toString(targets[i]));
            fields.put("hard" + i, hard[i] ? "1" : "0");
        }
        total = sum;
        fields.put("id", id);
        fields.put("size", Integer.toString(targets.length));
        fields.put("scale", scale.toString());
        fields.put("batch", Long.toString(batch));
        fields.put("seed", Integer.toString(id.hashCode() & Integer.MAX_VALUE));
        fields.put("deadline", Long.toString(deadline));
        fields.put("baselineSteps", Long.toString(baseline()));
        fields.put("threshold", "80");
        fields.put("high", "95");
        fields.put("ops", "1@8,4@15,7@23,3+3@16");
        data = Map.copyOf(fields);
    }

    public String id() { return id; }
    public Map<String,String> data() { return data; }
    public long baseline() { return total * 8; }
    public long batch() { return batch; }
    public long deadline() { return deadline; }
    long startTick() { return grade == null ? 0 : due - grade.ticks(); }
    public Grade grade() { return grade; }
    public String status() { return status; }
    public boolean ready(long now) { return grade != null && now >= due; }
    int budget() { return 32 + 4 * targets.length; }

    public String commit(String ticketId, String solution, long now) {
        if (!id.equals(ticketId)) return "ERR_TICKET";
        if (grade != null) return status.equals("ERR_EXPIRED") ? status : "ERR_REPLAY";
        if (now >= deadline) {
            fallback("ERR_EXPIRED", now);
            return status;
        }
        if (solution == null || solution.isEmpty() || solution.length() > 4096) return status = "ERR_SOLUTION";
        long cost = 0, error = 0, carry = 0;
        int pos = 0;
        for (int i = 0; i < targets.length; i++) {
            long predicted = carry;
            carry = 0;
            for (int j = 0; j < 4; j++) {
                int weight = 0, start = pos;
                while (pos < solution.length() && solution.charAt(pos) != ',') {
                    int digit = solution.charAt(pos++) - '0';
                    if (digit < 0 || digit > 9 || pos - start > 7) return status = "ERR_SOLUTION";
                    weight = weight * 10 + digit;
                }
                if (start == pos || weight > MAX_WEIGHT || (pos == solution.length()) != (i == targets.length - 1 && j == 3))
                    return status = "ERR_SOLUTION";
                pos++;
                switch (j) {
                    case 0 -> { predicted += weight; cost += 8L * weight; }
                    case 1 -> { predicted += 4L * weight; cost += 15L * weight; }
                    case 2 -> { predicted += 7L * weight; cost += 23L * weight; }
                    case 3 -> { carry = 3L * weight; predicted += carry; cost += 16L * weight; }
                }
            }
            if (hard[i] && targets[i] != predicted) return status = "ERR_CONSERVATION_VIOLATION";
            error += Math.abs(targets[i] - predicted);
        }
        if (carry != 0) return status = "ERR_TOPOLOGY";
        if (error * 5 > total) return status = "ERR_FIT";
        cost += 12 * error;
        int ticks = (int)Math.ceilDiv(BASE_TICKS * cost, baseline());
        if (error * 20 > total) ticks = Math.max(30, ticks);
        grade = new Grade(cost, error, ticks);
        due = Math.min(now, Long.MAX_VALUE - ticks) + ticks;
        status = "accepted";
        return "OK";
    }

    void fallback(String reason, long now) {
        if (grade != null) return;
        grade = new Grade(baseline(), 0, BASE_TICKS);
        due = Math.min(now, Long.MAX_VALUE - BASE_TICKS) + BASE_TICKS;
        status = reason;
    }

    String detail() {
        String text = id + " batch=" + batch + " base=" + baseline();
        if (grade == null) return text + " deadline=" + deadline;
        return text + " cost=" + grade.cost + " L1=" + grade.residual + " ticks=" + grade.ticks;
    }

    List<String> rows() {
        var rows = new ArrayList<String>(targets.length);
        for (int i = 0; i < targets.length; i++)
            rows.add("x" + i + (hard[i] ? "! " : " ") + data.get("item" + i) + " ×" + targets[i]
                    + ("mB".equals(data.get("unit" + i)) ? " (" + data.get("qty" + i) + " mB)" : ""));
        return List.copyOf(rows);
    }
}
