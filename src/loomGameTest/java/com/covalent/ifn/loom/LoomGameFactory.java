package com.covalent.ifn.loom;

import appeng.api.orientation.IOrientationStrategy;
import com.covalent.ifn.block.*;
import com.covalent.ifn.factory.*;
import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.storage.FactoryVolumes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.util.List;
import static com.covalent.ifn.registry.IfnBlocks.*;

public final class LoomGameFactory {
    private LoomGameFactory() {}

    public static ItemStack formatDisk(GameTestHelper test) throws IOException {
        var disk = IfnItems.FACTORY_DISK_16K.get().getDefaultInstance();
        var id = FactoryDiskItem.ensureId(disk);
        test.assertTrue(FactoryVolumes.format(FactoryVolumes.image(test.getLevel().getServer(),id), ((FactoryDiskItem)disk.getItem()).capacity()), "Format factory disk");
        return disk;
    }

    public static void supplyPower(LoomMachine factory) {
        var input = FactoryPattern.parts(factory.router().getBlockPos(), 0).get(1);
        var hatch = (EnergyHatchBlockEntity) factory.router().getLevel().getBlockEntity(input);
        factory.panel().power().receive(hatch, 100_000, false);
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
