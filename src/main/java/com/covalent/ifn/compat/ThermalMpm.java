package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;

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
        d.register(event, List.of(
                d.query("type", (tile, args) -> DeviceMpm.blockId(tile).toString()),
                d.query("active", (tile, args) -> {
                    var state = tile.getBlockState();
                    var property = state.getBlock().getStateDefinition().getProperty("active");
                    if (!(property instanceof BooleanProperty active)) throw new IOException("E_MPM_API active");
                    return state.getValue(active);
                }),
                d.query("energy", 2, (tile, args) -> (long) port(tile, args, Capabilities.EnergyStorage.BLOCK).getEnergyStored()),
                d.query("capacity", 2, (tile, args) -> (long) port(tile, args, Capabilities.EnergyStorage.BLOCK).getMaxEnergyStored()),
                d.query("slots", 2, (tile, args) -> (long) port(tile, args, Capabilities.ItemHandler.BLOCK).getSlots()),
                d.query("item", 3, (tile, args) -> DeviceMpm.item(stack(tile, args))),
                d.query("count", 3, (tile, args) -> (long) stack(tile, args).getCount()),
                d.query("tanks", 2, (tile, args) -> (long) port(tile, args, Capabilities.FluidHandler.BLOCK).getTanks()),
                d.query("fluid", 3, (tile, args) -> {
                    var fluid = fluid(tile, args);
                    return fluid.isEmpty() ? "" : BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString();
                }),
                d.query("amount", 3, (tile, args) -> (long) fluid(tile, args).getAmount()),
                d.query("tank_capacity", 3, (tile, args) -> {
                    var handler = port(tile, args, Capabilities.FluidHandler.BLOCK);
                    return (long) handler.getTankCapacity(index(args, handler.getTanks(), "E_TANK"));
                })));
    }

    private static <T> T port(BlockEntity tile, List<String> args, BlockCapability<T, Direction> capability) throws IOException {
        var side = Direction.byName(args.get(1));
        if (side == null) throw new IOException("E_SIDE");
        var handler = tile.getLevel().getCapability(capability, tile.getBlockPos(), side);
        if (handler == null) throw new IOException("E_NO_PORT");
        return handler;
    }

    private static int index(List<String> args, int limit, String error) throws IOException {
        try {
            int index = Integer.parseInt(args.get(2));
            if (index >= 0 && index < limit) return index;
        } catch (NumberFormatException ignored) {}
        throw new IOException(error);
    }

    private static ItemStack stack(BlockEntity tile, List<String> args) throws IOException {
        var handler = port(tile, args, Capabilities.ItemHandler.BLOCK);
        return handler.getStackInSlot(index(args, handler.getSlots(), "E_SLOT"));
    }

    private static FluidStack fluid(BlockEntity tile, List<String> args) throws IOException {
        var handler = port(tile, args, Capabilities.FluidHandler.BLOCK);
        return handler.getFluidInTank(index(args, handler.getTanks(), "E_TANK"));
    }
}
