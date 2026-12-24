package com.covalent.ifn.loom;

import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.sequence.SequenceBlock;
import com.covalent.ifn.sequence.SequenceMachine;
import com.covalent.ifn.workshop.WorkshopController;
import com.covalent.ifn.workshop.WorkshopMenu;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class SequenceWorkshopChecks {
    static void run(GameTestHelper test, WorkshopController pool, Runnable refresh) {
        var level = test.getLevel();
        var pos = pool.getBlockPos().south();
        var state = IfnBlocks.SEQUENCE.get(SequenceBlock.Kind.BASIC).get().defaultBlockState();
        var first = (MolecularAssemblerBlockEntity) level.getBlockEntity(pool.getBlockPos().east());
        var second = pool.getBlockPos().east(2);
        var cards = first.getUpgrades();
        for (int i = 0; i < 4; i++) cards.setItemDirect(i, AEItems.SPEED_CARD.stack());
        level.setBlockAndUpdate(pos, state);
        refresh.run();
        var machine = (SequenceMachine) level.getBlockEntity(pos);
        test.assertTrue(machine.parallelLimit() == 4, "Two molecular assemblers must add two copies");
        var player = FakePlayerFactory.getMinecraft(level);
        var menu = new WorkshopMenu(WorkshopMenu.TYPE, 20, player.getInventory(), pool);
        try {
            test.assertTrue(menu.formed && menu.powered && menu.devices == 2 && menu.sequenceMachines == 1
                    && menu.parallelBonus == 2 && menu.speedBonus == 100, "Separate assembly pool and machine counts");
        } finally {
            menu.removed(player);
        }

        machine.configure(0);
        machine.configure(1);
        machine.selectBatch(4);
        var copper = new ItemStack(Items.COPPER_INGOT, 5);
        machine.receiveEnergy(127, false);
        test.assertTrue(machine.insert(1, copper, false).getCount() == 5, "Require FE for every copy");
        machine.receiveEnergy(257, false);
        test.assertTrue(machine.insert(1, copper, true).getCount() == 1 && machine.getEnergyStored() == 384
                && machine.insert(1, copper, false).getCount() == 1 && machine.remainingTicks() == 10
                && machine.getEnergyStored() == 256, "Charge the first accelerated input exactly once");

        var saved = new CompoundTag();
        machine.saveAdditional(saved, level.registryAccess());
        level.removeBlock(pos, false);
        level.removeBlock(second, false);
        level.setBlockAndUpdate(pos, state);
        machine = (SequenceMachine) level.getBlockEntity(pos);
        machine.loadTag(saved, level.registryAccess());
        refresh.run();
        machine.tick();
        test.assertTrue(machine.parallelLimit() == 3 && machine.displayedBatch() == 4 && machine.remainingTicks() == 10,
                "Reloaded batch must pause without losing copies when a molecular assembler is removed");
        level.setBlockAndUpdate(second, AEBlocks.MOLECULAR_ASSEMBLER.block().defaultBlockState());
        refresh.run();
        for (int i = 0; i < 10; i++) machine.tick();
        test.assertTrue(machine.insert(2, new ItemStack(Items.REDSTONE, 4), false).isEmpty()
                && machine.remainingTicks() == 10 && machine.getEnergyStored() == 128, "Resume the exact paid batch");
        for (int i = 0; i < 10; i++) machine.tick();
        test.assertTrue(machine.remainingTicks() == 30 && machine.getEnergyStored() == 0, "Charge final assembly per copy");
        for (int i = 0; i < 30; i++) machine.tick();
        var result = machine.extract(1, 64, false);
        test.assertTrue(result.is(Items.LIGHTNING_ROD) && result.getCount() == 4 && machine.extract(1, 64, false).isEmpty(),
                "Four complete lightning rods with no duplicate output");
        for (int i = 0; i < 4; i++) cards.setItemDirect(i, ItemStack.EMPTY);
        level.removeBlock(pos, false);
        refresh.run();
        test.assertTrue(pool.panel().shape().layout().at(pool.getBlockPos()).devices().size() == 2, "Restore the pool");
        System.out.println("IFN_SEQUENCE_WORKSHOP_OK copies=4 ticks=10+10+30 FE=384 resume=ok");
    }
}
