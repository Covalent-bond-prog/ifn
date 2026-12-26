package com.covalent.ifn.workshop;

import java.math.BigInteger;
import java.util.Map;
import java.util.function.ToLongFunction;

public final class WorkshopMath {
    public static final BigInteger U64 = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
    private static final int VECTOR_BITS = 5;
    public static BigInteger lanes(int available) {
        if (available < 0) throw new IllegalArgumentException();
        int levels = available;
        if (levels == 0) return BigInteger.ZERO;
        if (levels >= 65 - VECTOR_BITS) return U64;
        return BigInteger.ONE.shiftLeft(VECTOR_BITS + levels - 1);
    }
    public static int charge(BigInteger runs) {
        if (runs.signum() < 0 || runs.compareTo(U64) > 0) throw new IllegalArgumentException();
        if (runs.signum() == 0) return 0;
        return 1 + Math.max(0, runs.subtract(BigInteger.ONE).bitLength() - VECTOR_BITS);
    }
    public static <K> long fit(long requested, BigInteger remaining, Map<K,Long> inputs, Map<? extends K,Long> outputs,
            ToLongFunction<K> available, ToLongFunction<K> pending) {
        if (requested <= 0 || remaining.signum() <= 0 || inputs.isEmpty() || outputs.isEmpty()) return 0;
        long count = remaining.min(BigInteger.valueOf(requested)).longValueExact();
        for (var e : inputs.entrySet()) {
            if (e.getValue() <= 0) return 0;
            count = Math.min(count, available.applyAsLong(e.getKey()) / e.getValue());
        }
        for (var e : outputs.entrySet()) {
            long held = pending.applyAsLong(e.getKey());
            if (held < 0 || e.getValue() <= 0) return 0;
            count = Math.min(count, (Long.MAX_VALUE - held) / e.getValue());
        }
        return Math.max(0, count);
    }
    private WorkshopMath() {}
}
