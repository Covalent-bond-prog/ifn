package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "ifn")
public final class ProductionMpm {
    private static final Set<String> CAPACITORS = Set.of("capacitor_lv", "capacitor_mv", "capacitor_hv");
    private static final Set<String> BARRELS = Set.of("wooden_barrel", "metal_barrel");
    private static final Set<String> IE_PORTS = Set.of("crate", "reinforced_crate", "cloche", "fluid_pump",
            "coke_oven", "blast_furnace", "advanced_blast_furnace", "alloy_smelter", "arc_furnace", "assembler",
            "auto_workbench", "bottling_machine", "crusher", "diesel_generator", "fermenter", "metal_press",
            "mixer", "refinery", "sawmill", "silo", "squeezer", "tank");
    private static final Set<String> ORI_MACHINES = Set.of("assembler_block", "atomic_forge_block", "centrifuge_block",
            "cooler_block", "foundry_block", "fragment_forge_block", "powered_furnace_block", "pulverizer_block",
            "refinery_block", "tainted_refinery_block");
    private static final Set<String> SIDES = Set.of("none", "input", "output");
    private static final Set<String> INPUTS = Set.of("fill_left_to_right", "fill_evenly", "sided");
    private ProductionMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        if (ModList.get().isLoaded("immersiveengineering")) {
            var blocks = registered("immersiveengineering", CAPACITORS, BARRELS, IE_PORTS);
            if (!blocks.isEmpty()) immersive(event, blocks);
        }
        if (ModList.get().isLoaded("oritech")) {
            var blocks = registered("oritech", ORI_MACHINES);
            if (!blocks.isEmpty()) oritech(event, blocks);
        }
    }

    @SafeVarargs
    private static Set<ResourceLocation> registered(String mod, Set<String>... names) {
        return Arrays.stream(names).flatMap(Set::stream).map(name -> ResourceLocation.fromNamespaceAndPath(mod, name))
                .filter(BuiltInRegistries.BLOCK::containsKey).collect(Collectors.toUnmodifiableSet());
    }

    private static void immersive(RegisterMpmPackagesEvent event, Set<ResourceLocation> blocks) {
        var d = new DeviceMpm.Devices("immersive_engineering", blocks);
        var functions = SidedPorts.queries(d);
        functions.add(d.query("side", 2, ProductionMpm::side));
        functions.add(d.function("set_side", 3, true, ProductionMpm::side));
        d.register(event, functions);
    }

    private static void oritech(RegisterMpmPackagesEvent event, Set<ResourceLocation> blocks) {
        var d = new DeviceMpm.Devices("oritech", blocks);
        var functions = SidedPorts.queries(d);
        functions.add(d.query("active", (tile, args) -> {
            if (invoke(tile, "isActivelyWorking") instanceof Boolean value) return value;
            throw new IOException("E_MPM_API active");
        }));
        functions.add(d.query("progress", (tile, args) -> {
            if (!(invoke(tile, "getProgress") instanceof Number n)) throw new IOException("E_MPM_API progress");
            double fraction = n.doubleValue();
            return Double.isFinite(fraction) ? Math.round(Math.clamp(fraction, 0, 1) * 10_000) : 0L;
        }));
        functions.add(d.query("inputs", (tile, args) -> inputCount(tile)));
        functions.add(d.query("input", (tile, args) -> mode(invoke(tile, "getInventoryInputMode"), INPUTS)));
        functions.add(d.function("set_input", 2, true, (tile, args) -> {
            if (inputCount(tile) < 2) throw new IOException("E_SINGLE_INPUT");
            return select(tile, "getInventoryInputMode", "cycleInputMode", INPUTS, args.get(1), null);
        }));
        d.register(event, functions);
    }

    private static long inputCount(BlockEntity tile) throws IOException {
        var slots = invoke(tile, "getSlotAssignments");
        if (slots == null || !(invoke(slots, "inputCount") instanceof Integer n)) throw new IOException("E_MPM_API inputs");
        return n;
    }

    private static String side(BlockEntity tile, List<String> args) throws IOException {
        var block = DeviceMpm.blockId(tile).getPath();
        var side = Direction.byName(args.get(1));
        if (side == null) throw new IOException("E_SIDE");
        if (BARRELS.contains(block)) {
            if (side.getAxis() != Direction.Axis.Y) throw new IOException("E_SIDE");
        } else if (!CAPACITORS.contains(block)) throw new IOException("E_MPM_DEVICE side");
        if (args.size() == 2) return mode(invoke(tile, "getSideConfig", side), SIDES);
        return select(tile, "getSideConfig", "toggleSide", SIDES, args.get(2), side);
    }

    private static String mode(Object value, Set<String> supported) throws IOException {
        if (value instanceof Enum<?> e) {
            String name = e.name().toLowerCase(Locale.ROOT);
            if (supported.contains(name) && e.getDeclaringClass().getEnumConstants().length == 3) return name;
        }
        throw new IOException("E_MPM_API mode");
    }

    private static String select(BlockEntity tile, String getter, String cycle, Set<String> modes, String wanted,
                                 Direction side) throws IOException {
        if (!modes.contains(wanted)) throw new IOException("E_MODE");
        Object[] read = side == null ? new Object[0] : new Object[]{side};
        for (int i = 0; i < 3; i++) {
            if (mode(invoke(tile, getter, read), modes).equals(wanted)) {
                if (i != 0) tile.getLevel().invalidateCapabilities(tile.getBlockPos());
                return wanted;
            }
            if (i == 2) break;
            if (side == null) invoke(tile, cycle);
            else if (!Boolean.TRUE.equals(invoke(tile, cycle, side, null))) break;
        }
        throw new IOException("E_MPM_API " + cycle);
    }

    private static Object invoke(Object target, String name, Object... args) throws IOException {
        try {
            Method method = switch (args.length) {
                case 0 -> target.getClass().getMethod(name);
                case 1 -> target.getClass().getMethod(name, Direction.class);
                case 2 -> target.getClass().getMethod(name, Direction.class, Player.class);
                default -> throw new IllegalArgumentException(name);
            };
            return method.invoke(target, args);
        } catch (ReflectiveOperationException | LinkageError problem) {
            throw new IOException("E_MPM_API " + name, problem);
        }
    }
}
