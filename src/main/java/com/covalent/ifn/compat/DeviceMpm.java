package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.MpmPackage;
import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

@EventBusSubscriber(modid = "ifn")
public final class DeviceMpm {
    private static final ResourceLocation ROUTER = ResourceLocation.parse("modularrouters:modular_router");
    private static final ResourceLocation CHAMBER = ResourceLocation.parse("hostilenetworks:sim_chamber");
    private static final ResourceLocation FABRICATOR = ResourceLocation.parse("hostilenetworks:loot_fabricator");

    private DeviceMpm() {}

    @SubscribeEvent
    public static void register(RegisterMpmPackagesEvent event) {
        if (ModList.get().isLoaded(ROUTER.getNamespace())) {
            var router = new Devices("modular_routers", Set.of(ROUTER));
            router.register(event, List.of(
                    router.query("item", (tile, args) -> item(stack(tile, 0))),
                    router.query("count", (tile, args) -> (long) stack(tile, 0).getCount()),
                    router.query("full", getter("isBufferFull")),
                    router.query("modules", getter("getModuleCount")),
                    router.query("interval", getter("getTickRate")),
                    router.query("batch", getter("getItemsPerTick")),
                    router.query("eco", getter("getEcoMode")),
                    router.query("redstone", getter("getRedstoneBehaviour")),
                    router.query("energy", (tile, args) -> (long) energy(tile).getEnergyStored()),
                    router.query("capacity", (tile, args) -> (long) energy(tile).getMaxEnergyStored())));
        }
        if (ModList.get().isLoaded(CHAMBER.getNamespace())) {
            var neural = new Devices("hostile_neural", Set.of(CHAMBER, FABRICATOR));
            neural.register(event, List.of(
                    neural.query("kind", (tile, args) -> blockId(tile).getPath()),
                    neural.query("slots", (tile, args) -> (long) items(tile).getSlots()),
                    neural.query("item", 2, (tile, args) -> item(stack(tile, slot(args.get(1))))),
                    neural.query("count", 2, (tile, args) -> (long) stack(tile, slot(args.get(1))).getCount()),
                    neural.query("energy", (tile, args) -> (long) energy(tile).getEnergyStored()),
                    neural.query("capacity", (tile, args) -> (long) energy(tile).getMaxEnergyStored()),
                    neural.query("runtime", getter("getRuntime")),
                    neural.query("redstone", getter("getRedstoneState")),
                    neural.query("failure", chamber(getter("getFailState"))),
                    neural.query("mode", chamber(getter("getSimMode")))));
        }
    }

    @FunctionalInterface
    interface Probe {
        Object read(BlockEntity tile, List<String> args) throws IOException;
    }

    record Devices(String id, Set<ResourceLocation> blocks) {
        void register(RegisterMpmPackagesEvent event, List<MpmPackage.Function> functions) {
            blocks.forEach(event::device);
            event.register(new MpmPackage(id, "1.0.0", "mpm.ifn." + id, Map.of(), functions));
        }

        MpmPackage.Function query(String name, Probe probe) {
            return query(name, 1, probe);
        }

        MpmPackage.Function query(String name, int arity, Probe probe) {
            return function(name, arity, false, probe);
        }

        MpmPackage.Function function(String name, int arity, boolean write, Probe probe) {
            return new MpmPackage.Function(name, "mpm.ifn." + id + "." + name, arity, write ? 16 : 4, write, true,
                    (context, args) -> {
                        var tile = context.device(args.getFirst());
                        if (!blocks.contains(blockId(tile))) throw new IOException("E_MPM_DEVICE " + id);
                        if (!tile.hasLevel() || tile.isRemoved()) throw new IOException("E_DEVICE_OFFLINE");
                        return probe.read(tile, args);
                    });
        }
    }

    static ResourceLocation blockId(BlockEntity tile) {
        return BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
    }

    private static Probe chamber(Probe probe) {
        return (tile, args) -> {
            if (!CHAMBER.equals(blockId(tile))) throw new IOException("E_MPM_DEVICE sim_chamber");
            return probe.read(tile, args);
        };
    }

    private static Probe getter(String name) {
        var methods = new ClassValue<Optional<Method>>() {
            @Override protected Optional<Method> computeValue(Class<?> type) {
                try {
                    return Optional.of(type.getMethod(name));
                } catch (NoSuchMethodException | LinkageError e) {
                    return Optional.empty();
                }
            }
        };
        return (tile, args) -> {
            try {
                var method = methods.get(tile.getClass()).orElseThrow(() -> new IOException("E_MPM_API " + name));
                return switch (method.invoke(tile)) {
                    case Integer value -> value.longValue();
                    case Boolean value -> value;
                    case Enum<?> value -> value.name().toLowerCase(Locale.ROOT);
                    case null, default -> throw new IOException("E_MPM_API " + name);
                };
            } catch (ReflectiveOperationException | LinkageError e) {
                throw new IOException("E_MPM_API " + name, e);
            }
        };
    }

    private static IEnergyStorage energy(BlockEntity tile) throws IOException {
        var energy = tile.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, tile.getBlockPos(), null);
        if (energy == null) throw new IOException("E_MPM_API energy");
        return energy;
    }

    private static IItemHandler items(BlockEntity tile) throws IOException {
        var items = tile.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), null);
        if (items == null) throw new IOException("E_MPM_API items");
        return items;
    }

    private static int slot(String value) throws IOException {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw new IOException("E_SLOT", ex);
        }
    }

    private static ItemStack stack(BlockEntity tile, int index) throws IOException {
        var inventory = items(tile);
        if (index < 0 || index >= inventory.getSlots()) throw new IOException("E_SLOT");
        return inventory.getStackInSlot(index);
    }

    static String item(ItemStack stack) {
        return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
