package com.covalent.ifn.loom;

import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import com.covalent.ifn.api.workshop.WorkshopRegistry;
import com.covalent.ifn.builder.WorkshopPlan;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnItems;
import com.covalent.ifn.sequence.SequenceBlock.Kind;
import com.covalent.ifn.sequence.SequenceMachine;
import com.covalent.ifn.workshop.WorkshopBlock;
import com.covalent.ifn.workshop.WorkshopController;
import com.covalent.ifn.workshop.WorkshopDoor;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import static com.covalent.ifn.registry.IfnBlocks.*;

final class LightningHallChecks {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static void build(Level level, WorkshopPlan plan) {
        for (var step : plan.steps()) {
            if (level.getBlockState(step.pos()).is(step.state().getBlock())) continue;
            level.setBlock(step.pos(), step.state(), step.door() ? FLAGS : Block.UPDATE_ALL);
            if (step.door()) level.setBlock(step.upper(), step.upperState(), FLAGS);
        }
    }

    private static BlockPos find(WorkshopPlan plan, Block block) {
        return plan.steps().stream().filter(step -> step.state().is(block)).findFirst().orElseThrow().pos();
    }

    private static void thunder(GameTestHelper test, WorkshopController hall) {
        var level = test.getLevel();
        var state = hall.getBlockState();
        var ticker = ((WorkshopBlock)state.getBlock()).getTicker(level,state,IfnBlockEntities.WORKSHOP.get());
        int[] calls = {0};
        Consumer<PlayLevelSoundEvent.AtPosition> mute = event -> {
            if (event.getLevel()==level && event.getSound().value()==SoundEvents.LIGHTNING_BOLT_THUNDER) {
                calls[0]++;
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class,mute);
        try {
            ticker.tick(level,hall.getBlockPos(),state,hall);
            ticker.tick(level,hall.getBlockPos(),state,hall);
            test.assertTrue(calls[0]==1,"Bare hall must emit one rate-limited thunder event");
        } finally {
            NeoForge.EVENT_BUS.unregister(mute);
        }
    }

    static void run(GameTestHelper test) throws IOException {
        if (!LIGHTNING) {
            test.assertTrue(LIGHTNING_PROCESSING_CONTROLLER == null && !SEQUENCE.containsKey(Kind.LIGHTNING)
                    && WorkshopPlan.names().stream().noneMatch(id -> id.startsWith("lightning"))
                    && !WorkshopRegistry.types().containsKey(WorkshopRegistry.LIGHTNING_PROCESSING), "AE2LT optional content leaked");
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var root = test.absolutePos(new BlockPos(2,2,2));
        var host = LoomGameFactory.build(test,root);
        var panel = host.panel();
        Runnable refresh = () -> FactoryMultiblock.refresh(level,panel.getBlockPos());
        for (int x=0; x<48; x++) for (int z=0; z<48; z++)
            if (x>=4 || z>=4) level.setBlock(root.offset(x,-1,z),FACTORY_FLOOR.get().defaultBlockState(),FLAGS);
        var network = WorkshopChecks.room(level,root.east(5),NETWORK_ROOM_CONTROLLER.get(),SHIELDED_WALL.get());
        var cards = network.getInternalInventory();
        for (int n=0; n<2; n++) cards.setItemDirect(n,IfnItems.RANGE_CARD.get().getDefaultInstance());
        var unit = root.offset(25,0,7);
        var normal = WorkshopPlan.create("lightning",unit,Direction.NORTH);
        var quiet = WorkshopPlan.create("lightning_quiet",unit.north(),Direction.NORTH);
        build(level,normal);
        var control = find(normal,LIGHTNING_PROCESSING_CONTROLLER.get());
        var hall = (WorkshopController)level.getBlockEntity(control);
        refresh.run();
        test.assertTrue(panel.formed() && hall.panel() == null,"Lightning hall exceeds two-card height");
        cards.setItemDirect(2,IfnItems.RANGE_CARD.get().getDefaultInstance());
        refresh.run();
        test.assertTrue(hall.panel() == panel && !hall.lightningSoundproof(),"Bare lightning hall");
        var room = panel.shape().layout().at(control);
        test.assertTrue(room.width()==16 && room.depth()==24 && room.height()==14 && room.devices().size()==4,
                "Lightning hall usable space or station count");
        thunder(test,hall);
        for (var pos : room.devices()) level.removeBlock(pos,false);
        refresh.run();
        test.assertTrue(hall.panel()==null,"Hall without lightning stations");
        build(level,normal);
        refresh.run();
        test.assertTrue(hall.panel()==panel,"Reinstalled lightning stations");
        var roof = find(normal,WORKSHOP_RAY_LIGHT.get());
        level.setBlock(roof,Blocks.AIR.defaultBlockState(),FLAGS);
        refresh.run();
        test.assertTrue(hall.panel()==null,"Open inner ceiling accepted");
        level.setBlock(roof,WORKSHOP_RAY_LIGHT.get().defaultBlockState(),FLAGS);
        build(level,quiet);
        refresh.run();
        test.assertTrue(hall.panel()==panel && hall.lightningSoundproof(),"Jacket upgrade must preserve hall wiring");
        var door = quiet.steps().stream().filter(WorkshopPlan.Step::door).findFirst().orElseThrow();
        level.setBlock(door.pos(),door.state().setValue(WorkshopDoor.OPEN,true),FLAGS);
        test.assertTrue(!hall.lightningSoundproof(),"Open outer door still suppresses thunder");
        level.setBlock(door.pos(),door.state(),FLAGS);
        for (var gap : new BlockPos[]{quiet.minCorner().above(4),quiet.minCorner().above(8).south(4),
                quiet.maxCorner().west(10).north(15)}) {
            var state = level.getBlockState(gap);
            level.setBlock(gap,Blocks.AIR.defaultBlockState(),FLAGS);
            refresh.run();
            test.assertTrue(hall.panel()==panel && !hall.lightningSoundproof(),"Leaking jacket at "+gap);
            level.setBlock(gap,state,FLAGS);
            test.assertTrue(hall.lightningSoundproof(),"Restored jacket at "+gap);
        }
        var drive = (DriveBlockEntity)level.getBlockEntity(find(normal,AEBlocks.DRIVE.block()));
        var power = find(normal,AEBlocks.ENERGY_ACCEPTOR.block()).north();
        level.setBlockAndUpdate(power,AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        var center = drive.getBlockPos().west(2).above(4);
        level.setBlockAndUpdate(center.below(2),FACTORY_CABLE.get().defaultBlockState());
        for (int x=-1; x<=1; x++) for (int y=-1; y<=1; y++) for (int z=-1; z<=1; z++) {
            int d = Math.abs(x)+Math.abs(y)+Math.abs(z);
            var kind = d==0 ? Kind.OVERLOAD : d==2 ? Kind.SUPPLY : Kind.FRAME;
            level.setBlockAndUpdate(center.offset(x,y,z),SEQUENCE.get(kind).get().defaultBlockState());
        }
        refresh.run();
        panel.invalidateBus();
        panel.bus();
        test.runAtTickTime(140, () -> {
            var core = (SequenceMachine)level.getBlockEntity(center);
            var grid = drive.getMainNode().getGrid();
            test.assertTrue(grid!=null && drive.getMainNode().isActive() && core.ready() && core.getMainNode().getGrid()==grid,
                    "Missing live matrix on hall grid");
            test.assertTrue(hall.lightningSoundproof() && !hall.lightningReady(core)
                    && panel.shape().layout().at(control).devices().equals(room.devices()),"Matrix mistaken for a station");
            for (var pos : room.devices()) {
                var machine = (SequenceMachine)level.getBlockEntity(pos);
                test.assertTrue(machine.ready() && machine.getMainNode().getGrid()==grid && panel.bus().locallyAddressable(pos),
                        "Station missing grid, factory address or workshop at "+pos);
            }
            var machine = (SequenceMachine)level.getBlockEntity(room.devices().getFirst());
            try {
                LightningChecks.station(test, machine, drive, core);
            } catch (Exception failure) {
                throw new IllegalStateException("Lightning production test",failure);
            }
            System.out.println("IFN_LIGHTNING_HALL_OK stations=4 bare=20x28x16 quiet=22x30x17 door=ok roof=ok");
            test.succeed();
        });
    }
}
