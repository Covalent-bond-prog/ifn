package com.covalent.ifn.loom;

import appeng.api.orientation.IOrientationStrategy;
import appeng.core.definitions.AEBlocks;
import com.covalent.ifn.block.*;
import com.covalent.ifn.factory.*;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.storage.FactoryVolumes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import static com.covalent.ifn.registry.IfnBlocks.*;

public final class LoomGameFactory {
    private LoomGameFactory() {}

    public static ItemStack formatDisk(GameTestHelper test) throws IOException {
        var disk = IfnItems.FACTORY_DISK_16K.get().getDefaultInstance();
        var id = FactoryDiskItem.ensureId(disk);
        test.assertTrue(FactoryVolumes.format(FactoryVolumes.image(test.getLevel().getServer(),id), ((FactoryDiskItem)disk.getItem()).capacity()), "Format factory disk");
        return disk;
    }

    static void battery(net.minecraft.world.level.Level level,BlockPos pos) {
        level.setBlockAndUpdate(pos, AEBlocks.DENSE_ENERGY_CELL.block().defaultBlockState());
        var cell=(appeng.blockentity.networking.EnergyCellBlockEntity)level.getBlockEntity(pos);
        cell.injectAEPower(1_600_000,appeng.api.config.Actionable.MODULATE);
    }

    public static void supplyPower(LoomMachine factory) {
        var input = FactoryPattern.parts(factory.router().getBlockPos(), 0).get(1);
        var hatch = (EnergyHatchBlockEntity) factory.router().getLevel().getBlockEntity(input);
        factory.panel().power().receive(hatch, 100_000, false);
    }

    static LoomMachine shellHost(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = build(test, test.absolutePos(new BlockPos(2, 2, 2)));
        host.memorySlot().cardInventory().setItemDirect(0, IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        var player = FakePlayerFactory.getMinecraft(level);
        var router = host.router().getBlockPos();
        player.setPos(router.getCenter());
        var user = player.getUUID();
        LoomMachine.recordOwner(level, host.panel().machine(), user);
        LoomLogin.set(host, player, UUID.randomUUID().toString());

        var drive = router.north();
        level.setBlockAndUpdate(drive, AEBlocks.DRIVE.block().defaultBlockState());
        LoomGameFactory.battery(level,drive.above());
        level.setBlockAndUpdate(drive.east(), AEBlocks.CRAFTING_STORAGE_64K.block().defaultBlockState());
        level.setBlockAndUpdate(drive.west(), ROOT_CONTROLLER_UNIT.get().defaultBlockState());
        var authority = (RootControllerUnitBlockEntity) level.getBlockEntity(drive.west());
        int ip = authority.subnet() + 2;
        for (var pos : List.of(drive, router, drive.east(), drive.above())) {
            var device = level.getBlockEntity(pos);
            long mac = com.covalent.ifn.net.NetworkIdentity.mac(device);
            test.assertTrue(authority.lease(mac, ip), "Utility test lease");
            device.setData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS,
                    new DeviceAddress(ip, authority.prefixLength(), authority.gatewayOf(ip), mac));
            ip++;
        }
        return host;
    }

    public static LoomMachine build(GameTestHelper test, BlockPos origin) throws IOException {
        var level = test.getLevel();
        for (int x=0; x<4; x++) for (int z=0; z<4; z++)
            level.setBlockAndUpdate(origin.offset(x,-1,z), FACTORY_FLOOR.get().defaultBlockState());
        var parts = List.of(FACTORY_ROUTER_L3, ENERGY_INPUT_HATCH_L6, ENERGY_OUTPUT_HATCH, FACTORY_DHCP,
                FACTORY_CASING, FACTORY_DRIVE, MEMORY_SLOT, FACTORY_CASING,
                FACTORY_CASING, FACTORY_CONTROLLER_PANEL, FACTORY_CONTROLLER_PANEL, FACTORY_CASING,
                FACTORY_CASING, FACTORY_CASING, FACTORY_CASING, FACTORY_CASING);
        var positions = FactoryPattern.parts(origin, 0);
        for (int i=0; i<parts.size(); i++) {
            var state = parts.get(i).get().defaultBlockState();
            if (i==5 || i==6) state = IOrientationStrategy.get(state).setFacing(state, Direction.SOUTH);
            level.setBlockAndUpdate(positions.get(i), state);
        }
        FactoryMultiblock.refresh(level, positions.get(9));
        var machine = LoomMachine.at((FactoryRouterBlockEntity)level.getBlockEntity(origin));
        test.assertTrue(machine.status().fault()==LoomFault.POWER, "Expected an unpowered factory");
        supplyPower(machine);
        test.assertTrue(machine.status().fault()==LoomFault.NO_BOOT, "Missing A");
        var disk = formatDisk(test);
        machine.drive().getInternalInventory().setItemDirect(0, disk);
        test.assertTrue(machine.status().fault()==LoomFault.RAM && machine.memory()==1024 && machine.memorySlot().ioPerTick()==0, "Board-only RAM");
        var card = IfnItems.MEMORY_CARD_1K.get().getDefaultInstance();
        machine.memorySlot().cardInventory().setItemDirect(0,card);
        test.assertTrue(machine.status().ready() && machine.memory()==2048 && machine.compute().total()==2, "Cold boot");
        machine.drive().getInternalInventory().setItemDirect(1,disk.copy());
        test.assertTrue(machine.status().fault()==LoomFault.DUPLICATE, "Duplicate A/B");
        machine.drive().getInternalInventory().setItemDirect(1,ItemStack.EMPTY);
        machine.drive().getInternalInventory().setItemDirect(0,ItemStack.EMPTY);
        test.assertTrue(machine.status().fault()==LoomFault.NO_BOOT, "Hot unplug A");
        machine.drive().getInternalInventory().setItemDirect(0,disk);
        test.assertTrue(machine.status().ready() && machine.memorySlot().ioPerTick()==1, "Remount A");
        return machine;
    }
}
