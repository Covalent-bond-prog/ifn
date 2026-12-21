package com.covalent.ifn.compat;

import com.covalent.ifn.api.mpm.MpmPackage;
import com.covalent.ifn.api.mpm.RegisterMpmPackagesEvent;
import com.covalent.ifn.loom.MpmRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

@EventBusSubscriber(modid = "ifn")
public final class ThermalChecks {
    public static final String FIXTURE = "ifn_thermal_fixture";

    private ThermalChecks() {}

    @SubscribeEvent
    public static void fixture(RegisterCapabilitiesEvent event) {
        var energy = new java.util.WeakHashMap<BarrelBlockEntity, EnergyStorage>();
        var tanks = new java.util.WeakHashMap<BarrelBlockEntity, FluidTank>();
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BlockEntityType.BARREL,
                (tile, side) -> side == Direction.UP && tile.getPersistentData().getBoolean(FIXTURE)
                        ? energy.computeIfAbsent(tile, k -> new EnergyStorage(500, 100, 100, 125)) : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, BlockEntityType.BARREL,
                (tile, side) -> side == Direction.DOWN && tile.getPersistentData().getBoolean(FIXTURE)
                        ? tanks.computeIfAbsent(tile, k -> {
                            var tank = new FluidTank(2000);
                            tank.setFluid(new FluidStack(Fluids.WATER, 750));
                            return tank;
                        }) : null);
    }

    public static void verify(GameTestHelper test, BlockPos pos) throws IOException {
        var registration = new RegisterMpmPackagesEvent();
        ThermalMpm.registerMachines(registration, Set.of());
        test.assertTrue(registration.packages().isEmpty() && registration.devices().isEmpty(), "No matching Thermal blocks");
        ThermalMpm.registerMachines(registration, Set.of(ResourceLocation.parse("minecraft:barrel")));
        test.getLevel().setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity) test.getLevel().getBlockEntity(pos);
        barrel.getPersistentData().putBoolean(FIXTURE, true);
        barrel.setItem(0, new ItemStack(Items.COAL, 19));
        var target = new Target(registration.packages().getFirst(), barrel);
        test.assertTrue(target.read("type").equals("minecraft:barrel") && target.read("slots", "north").equals(27L), "Thermal fixture");
        test.assertTrue(target.read("energy", "up").equals(125L) && target.read("capacity", "up").equals(500L), "Thermal FE port");
        test.assertTrue(target.read("item", "south", "0").equals("minecraft:coal")
                && target.read("count", "south", "0").equals(19L)
                && target.read("item", "south", "26").equals(""), "Thermal item handler");
        test.assertTrue(target.read("tanks", "down").equals(1L) && target.read("amount", "down", "0").equals(750L)
                && target.read("tank_capacity", "down", "0").equals(2000L)
                && target.read("fluid", "down", "0").equals("minecraft:water"), "Thermal fluid handler");
        target.expect("E_MPM_API active", "active");
        target.expect("E_SIDE", "energy", "rear");
        target.expect("E_NO_PORT", "energy", "down");
        target.expect("E_NO_PORT", "tanks", "up");
        for (String index : List.of("-1", "27", "overflow", "9223372036854775807"))
            target.expect("E_SLOT", "count", "up", index);
        target.expect("E_TANK", "amount", "down", "1");
        test.assertTrue(barrel.getItem(0).getCount() == 19, "Thermal read-only inventory");
        barrel.clearContent();
        test.getLevel().removeBlock(pos, false);
    }

    private record Target(MpmPackage pkg, BarrelBlockEntity barrel) {
        Object read(String name, String... params) throws IOException {
            var function = pkg.functions().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
            var args = new ArrayList<>(List.of("192.168.0.43"));
            args.addAll(List.of(params));
            return MpmRegistry.invoke(function, false, ip -> barrel, args);
        }

        void expect(String error, String name, String... params) throws IOException {
            try {
                read(name, params);
                throw new AssertionError("Expected " + error);
            } catch (IOException ex) {
                if (!error.equals(ex.getMessage())) throw ex;
            }
        }
    }
}
