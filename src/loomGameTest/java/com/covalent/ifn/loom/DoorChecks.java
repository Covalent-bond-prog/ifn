package com.covalent.ifn.loom;

import com.covalent.ifn.workshop.WorkshopDoor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import static com.covalent.ifn.registry.IfnBlocks.*;

final class DoorChecks {
    private DoorChecks() {}

    static void place(GameTestHelper test, BlockPos pos, WorkshopDoor door, boolean right) {
        var level = test.getLevel();
        var state = door.defaultBlockState().setValue(WorkshopDoor.FACING, Direction.NORTH)
                .setValue(WorkshopDoor.HINGE, right ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
        level.setBlock(pos,state,2);
        level.setBlock(pos.above(),state.setValue(WorkshopDoor.HALF,DoubleBlockHalf.UPPER),2);
    }

    static void expect(GameTestHelper test, BlockPos pos, boolean open) {
        var level = test.getLevel();
        for (var p : java.util.List.of(pos, pos.above()))
            test.assertTrue(level.getBlockState(p).getValue(WorkshopDoor.OPEN)==open, "Door at "+p+" expected open="+open);
    }

    static void use(GameTestHelper test, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        var level = test.getLevel();
        var hit = new net.minecraft.world.phys.BlockHitResult(pos.getCenter(),Direction.NORTH,pos,false);
        level.getBlockState(pos).useWithoutItem(level,player,hit);
    }

    static void run(GameTestHelper test) {
        var level = test.getLevel();
        var a = test.makeMockPlayer(GameType.CREATIVE);
        var b = test.makeMockPlayer(GameType.SURVIVAL);
        var watcher = test.makeMockPlayer(GameType.SPECTATOR);
        var left = test.absolutePos(new BlockPos(3,2,3));
        var right = left.east();
        var glass = left.east(3);
        var sealed = left.east(5);
        var manual = left.east(7);
        for (var p : java.util.List.of(left,right,glass,sealed,manual)) {
            level.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
            var type = p.equals(sealed) ? SEALED_DOOR : p.equals(glass) || p.equals(manual) ? GLASS_DOOR : SHIELDED_DOOR;
            place(test,p,(WorkshopDoor)type.get(),p.equals(right));
        }
        for (var p : java.util.List.of(left.above(),glass,sealed,manual)) use(test,p,a);
        expect(test,left,true);
        expect(test,right,true);
        for (var p : java.util.List.of(left.above(),sealed,manual)) level.getBlockState(p).entityInside(level,p,a);
        level.getBlockState(glass).entityInside(level,glass,watcher);
        test.runAtTickTime(5,() -> {
            use(test,manual,a);
            use(test,manual,a);
            level.setBlockAndUpdate(sealed.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(9,() -> level.getBlockState(right).entityInside(level,right,b));
        test.runAtTickTime(16,() -> {
            for (var p : java.util.List.of(left,right,glass,sealed,manual)) expect(test,p,true);
            level.getBlockState(glass).entityInside(level,glass,a);
        });
        test.runAtTickTime(25,() -> {
            expect(test,left,false);
            expect(test,right,false);
            expect(test,glass,true);
            expect(test,sealed,true);
            level.removeBlock(sealed.north(),false);
            expect(test,sealed,false);
            level.getBlockState(manual).entityInside(level,manual,a);
            level.removeBlock(manual,false);
            level.setBlockAndUpdate(manual,Blocks.STONE.defaultBlockState());
        });
        test.runAtTickTime(42,() -> {
            expect(test,glass,false);
            test.assertTrue(level.getBlockState(manual).is(Blocks.STONE),"Old timer touched a replacement");
            System.out.println("IFN_DOORS_OK pair=true follow=true manual=true powered=true spectator=true replaced=true");
            test.succeed();
        });
    }
}
