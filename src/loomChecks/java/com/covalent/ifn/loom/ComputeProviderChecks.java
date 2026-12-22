package com.covalent.ifn.loom;

import com.covalent.ifn.api.compute.ComputeProvider;
import java.util.*;

final class ComputeProviderChecks {
    static void run() {
        var seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        var sources = new ArrayList<LoomCompute.Source>();
        var issues = new HashSet<String>();
        var nativeCpu = new LoomCompute.Source(new Object(), "ae2", "ae2", 1024, 4096, 1);
        if (nativeCpu.cuPerTick() != 2 || nativeCpu.totalCuPerTick() != 8)
            throw new AssertionError("Native storage to CU conversion changed");
        sources.add(nativeCpu);
        var policy = new LoomCompute.Policy(List.of("pool", "ae2"), true);
        LoomCompute.addExternal(() -> 0, seen, sources, issues);
        LoomCompute.addExternal(() -> -1, seen, sources, issues);
        LoomCompute.addExternal(() -> { throw new IllegalStateException(); }, seen, sources, issues);
        if (issues.size() != 2 || !new LoomCompute.Inventory(sources, issues).select(policy).equals(List.of(nativeCpu)))
            throw new AssertionError("Unavailable providers blocked fallback");

        ComputeProvider shared = () -> 7;
        LoomCompute.addExternal(shared, seen, sources, issues);
        LoomCompute.addExternal(shared, seen, sources, issues);
        var selected = new LoomCompute.Inventory(sources, issues).select(policy);
        if (selected.size() != 1 || selected.getFirst().totalCuPerTick() != 7)
            throw new AssertionError("Duplicate or misreported provider");
        var secondFactory = new ArrayList<LoomCompute.Source>();
        seen.clear();
        LoomCompute.addExternal(shared, seen, secondFactory, issues);
        var budget = new LoomBudget();
        if (budget.spend(5, selected, 5) != 5 || budget.spend(5, secondFactory, 7) != 2
                || budget.spend(6, secondFactory, 9) != 7)
            throw new AssertionError("Factories must share a per-tick hardware budget");
        reservations(nativeCpu, selected.getFirst(), secondFactory.getFirst());
    }

    private static void reservations(LoomCompute.Source board, LoomCompute.Source pool, LoomCompute.Source peer) {
        var budget = new LoomBudget();
        var local = List.of(board, pool);
        var shared = List.of(peer);
        if (budget.trySpend(7, List.of(board, pool, peer), 10, () -> {
            throw new AssertionError("A short reservation must never draw power");
        }) || budget.spend(7, local, 10) != 9) throw new AssertionError("Partial reservation leaked CU");
        if (budget.spend(8, shared, 1) != 1 || budget.trySpend(8, local, 5, () -> {
            if (budget.spend(8, shared, 7) != 3) throw new AssertionError("Unprotected in-flight reservation");
            return false;
        }) || budget.spend(8, shared, 7) != 3 || budget.spend(8, local, 7) != 2)
            throw new AssertionError("Rollback must preserve earlier and reentrant draws on shared hardware");
        var failure = new IllegalStateException("Energy service unavailable");
        try {
            budget.trySpend(9, local, 9, () -> { throw failure; });
            throw new AssertionError("Commit failure swallowed");
        } catch (IllegalStateException expected) {
            if (expected != failure) throw expected;
        }
        if (!budget.trySpend(9, local, 6, () -> true) || budget.spend(9, shared, 7) != 3
                || budget.spend(9, local, 9) != 0 || budget.spend(10, local, 9) != 9)
            throw new AssertionError("Failed or committed reservation billed incorrectly");
        if (budget.trySpend(11, local, -1, () -> true) || !budget.trySpend(11, List.of(), 0, () -> true)
                || budget.trySpend(11, List.of(), 0, () -> false))
            throw new AssertionError("Invalid or zero-cost reservation");
    }
}
