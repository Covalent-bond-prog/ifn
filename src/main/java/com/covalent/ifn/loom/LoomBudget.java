package com.covalent.ifn.loom;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid="ifn")
public final class LoomBudget {
    private static final Map<MinecraftServer,LoomBudget> SERVERS = new IdentityHashMap<>();
    private static final int WINDOW = 20;
    private record Sample(int tick, Map<Object,Long> used) {}
    private final Sample[] history = new Sample[WINDOW + 1];

    private Map<Object,Long> current(int tick) {
        int index = Math.floorMod(tick, history.length);
        var sample = history[index];
        if (sample == null || sample.tick != tick) {
            sample = new Sample(tick, new IdentityHashMap<>());
            history[index] = sample;
        }
        return sample.used;
    }

    static long peak(MinecraftServer server, List<LoomCompute.Source> sources) {
        var budget = SERVERS.get(server);
        if (budget == null) return 0;
        long peak = 0;
        for (var sample : budget.history) {
            if (sample == null) continue;
            int age = server.getTickCount() - sample.tick;
            if (age < 1 || age > WINDOW) continue;
            long sum = 0;
            for (var source : sources)
                sum += Math.min(source.cuPerTick(), sample.used.getOrDefault(source.hardware(), 0L));
            peak = Math.max(peak, sum);
        }
        return peak;
    }

    public static int spend(MinecraftServer server, List<LoomCompute.Source> sources, int request) {
        var budget = SERVERS.computeIfAbsent(server, ignored -> new LoomBudget());
        var used = budget.current(server.getTickCount());
        int remaining = request;
        for (var source : sources) {
            long spent = used.getOrDefault(source.hardware(),0L);
            int take = (int)Math.min(remaining,Math.max(0L,source.cuPerTick()-spent));
            if (take > 0) used.put(source.hardware(),spent+take);
            remaining -= take;
            if (remaining==0) break;
        }
        return request-remaining;
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { SERVERS.remove(event.getServer()); }

    private LoomBudget() {}
}
