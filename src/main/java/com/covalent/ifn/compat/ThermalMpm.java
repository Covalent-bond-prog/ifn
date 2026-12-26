package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "ifn")
public final class ThermalMpm {
    private ThermalMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        if (!ModList.get().isLoaded("thermal_expansion")) return;
        var machines = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(id -> id.getNamespace().equals("thermal"))
                .filter(id -> id.getPath().startsWith("machine_") || id.getPath().startsWith("dynamo_"))
                .collect(Collectors.toUnmodifiableSet());
        registerMachines(event, machines);
    }

    static void registerMachines(RegisterMpmPackagesEvent event, Set<ResourceLocation> machines) {
        if (machines.isEmpty()) return;
        var d = new DeviceMpm.Devices("thermal", machines);
        var functions = SidedPorts.queries(d);
        functions.add(1, d.query("active", (tile, args) -> {
            var state = tile.getBlockState();
            var property = state.getBlock().getStateDefinition().getProperty("active");
            if (!(property instanceof BooleanProperty active)) throw new IOException("E_MPM_API active");
            return state.getValue(active);
        }));
        d.register(event, functions);
    }
}
