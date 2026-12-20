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
    }
}
