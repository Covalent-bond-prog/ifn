package com.covalent.ifn.loom;

import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.*;

public final class LoomBenchmark implements LoomScript.Runtime {
    private static final int TERMS = 32768;
    private static final long SCALE = 1_000_000_000_000L;
    private static final LoomScript PI = new LoomScript("""
            let pi = 0;
            for (let i=0; i<n; i++) {
                pi += scale / (4*i+1) - scale / (4*i+3);
            }
            print pi * 4;
            """);
    private static final Map<String,Object> INPUT = Map.of("n", (long)TERMS, "scale", SCALE);
    private static final long EXPECTED = reference();
    private long steps;
    private long result;
    private static long reference() {
        long total = 0;
        for (int i=0; i<TERMS; i++) total += SCALE/(4*i+1) - SCALE/(4*i+3);
        if (Math.abs(4.0*total/SCALE - Math.PI) > 0.00002) throw new AssertionError(total);
        return total * 4;
    }
    public void step() { steps++; }
    public void print(String value) { result = Long.parseLong(value); }
    public long tick() { return steps; }
    public void allocate(int bytes) {}
    public Object library(String name) { throw new AssertionError(name); }
    public Object io(String op, Object src, Object dst, String item, long count, long timeout) { throw new AssertionError(op); }

    private static long runOnce() {
        var runtime = new LoomBenchmark();
        PI.run(runtime, INPUT);
        if (runtime.steps != 10L*TERMS+5) throw new AssertionError("Step count changed " + runtime.steps);
        if (runtime.result != EXPECTED) throw new AssertionError(runtime.result);
        return runtime.steps;
    }

    public static void main(String[] args) throws Exception {
        for (int i=0; i<48; i++) runOnce();
        var bean = ManagementFactory.getThreadMXBean();
        var memory = bean instanceof com.sun.management.ThreadMXBean b && b.isThreadAllocatedMemoryEnabled() ? b : null;
        long[] nanos = new long[31];
        long startBytes = memory == null ? 0 : memory.getCurrentThreadAllocatedBytes();
        long steps = 0;
        for (int i=0; i<nanos.length; i++) {
            long start = System.nanoTime();
            steps = runOnce();
            nanos[i] = System.nanoTime() - start;
        }
        long bytes = memory == null ? -1 : (memory.getCurrentThreadAllocatedBytes()-startBytes)/nanos.length;
        Arrays.sort(nanos);
        System.out.printf(Locale.ROOT,"IFN_PI result=%.12f steps=%d median=%.3f ms p95=%.3f ms allocated=%d B/run%n",
                EXPECTED/(double)SCALE,steps,nanos[15]/1e6,nanos[29]/1e6,bytes);
        for (int workers : new int[]{1,4}) {
            try (var pool = Executors.newFixedThreadPool(workers)) {
                var calls = Collections.<Callable<Long>>nCopies(32, LoomBenchmark::runOnce);
                pool.invokeAll(calls);
                long[] batches = new long[5];
                for (int i=0; i<batches.length; i++) {
                    long start = System.nanoTime();
                    for (var result : pool.invokeAll(calls)) if (result.get()!=steps) throw new AssertionError();
                    batches[i] = System.nanoTime()-start;
                }
                Arrays.sort(batches);
                System.out.printf(Locale.ROOT,"IFN_BATCH workers=%d scripts/s=%.1f%n",workers,32e9/batches[2]);
            }
        }
    }
}
