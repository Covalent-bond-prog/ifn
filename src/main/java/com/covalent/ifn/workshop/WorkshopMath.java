package com.covalent.ifn.workshop;

import java.math.BigInteger;
import java.util.Map;
import java.util.function.ToLongFunction;

public final class WorkshopMath {
    public static final BigInteger U64 = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
    public static BigInteger capacity(int cu, int bits) {
        if (cu < 0 || bits < 1 || bits > 8) throw new IllegalArgumentException();
        return BigInteger.ONE.shiftLeft(Math.min(64, Math.min(cu, 64) * bits)).subtract(BigInteger.ONE);
    }
    public static int cost(BigInteger runs, int bits) {
        if (runs.signum() < 0 || runs.compareTo(U64) > 0 || bits < 1 || bits > 8) throw new IllegalArgumentException();
        return (runs.bitLength()+bits-1)/bits;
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
