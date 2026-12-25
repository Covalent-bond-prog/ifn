package com.covalent.ifn.loom;

import com.covalent.ifn.api.workshop.WorkshopRegistry;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.factory.FactoryMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.List;
import static com.covalent.ifn.registry.IfnBlocks.*;

final class HallChecks {
    private record Hall(BlockPos floor, int width, int depth, int height, Block controller, Block... walls) {
        BlockPos control() { return floor.offset(walls.length, 1, walls.length); }
        BlockPos centerTile() { return floor.offset(width / 2, height - 1, depth / 2); }
        BlockPos rim() { return floor.offset(0, height - 1, depth / 2); }
        BlockPos upperWall() { return floor.offset(width / 2, height - 2, walls.length - 1); }
        BlockPos display() { return centerTile().below(); }
        Block inner() { return walls[walls.length - 1]; }

        void build(Level level) {
            for (int x = 0; x < width; x++) for (int z = 0; z < depth; z++) {
                var pos = floor.offset(x, 0, z);
                place(level, pos, WORKSHOP_FLOOR.get());
                int ring = Math.min(Math.min(x, width - 1 - x), Math.min(z, depth - 1 - z));
                if (ring < walls.length) {
                    for (int y = 1; y < height; y++) place(level, pos.above(y), walls[ring]);
                } else {
                    place(level, pos.above(height - 1), inner());
                }
            }
            place(level, centerTile(), WORKSHOP_GRID_LIGHT.get());
            place(level, centerTile().east(), RADIATOR.get());
            place(level, control(), controller);
            if (height == 32) place(level, display(), DISPLAY_HUB.get());
        }

        void check(GameTestHelper test, FactoryControllerPanelBlockEntity panel, boolean formed, String reason) {
            var actual = WorkshopRegistry.at(test.getLevel(), panel.getBlockPos(), control());
            test.assertTrue(actual.isPresent() == formed, reason + " " + controller + " at " + control());
            if (!formed) return;
            var room = actual.orElseThrow();
            test.assertTrue(room.width() == width - 2 * walls.length && room.depth() == depth - 2 * walls.length
                    && room.height() == height - 2 && !room.contains(centerTile()), "Usable hall dimensions " + controller);
            if (height == 32) test.assertTrue(room.devices().contains(display()), "High display missed " + controller);
        }
    }

    private static void place(Level level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    static void run(GameTestHelper test, FactoryControllerPanelBlockEntity panel, BlockPos root) {
        var level = test.getLevel();
        var halls = List.of(
                new Hall(root.offset(11, -1, 1), 32, 32, 32, SIMULATED_CRAFTING_CONTROLLER.get(),
                        REINFORCED_WALL.get(), SHIELDED_WALL.get()),
                new Hall(root.offset(47, -1, 1), 32, 32, 32, SIMULATED_PROCESSING_CONTROLLER.get(),
                        REINFORCED_WALL.get(), SOUNDPROOF_WALL.get(), SHIELDED_WALL.get()),
                new Hall(root.offset(11, -1, 36), 16, 8, 8, CRAFTING_WORKSHOP_CONTROLLER.get(),
                        SHIELDED_WALL.get(), SOUNDPROOF_WALL.get()),
                new Hall(root.offset(32, -1, 36), 8, 16, 8, CRAFTING_WORKSHOP_CONTROLLER.get(),
                        SHIELDED_WALL.get(), SOUNDPROOF_WALL.get()));
        WorkshopChecks.equipment(level,root.offset(67,0,45));
        halls.forEach(hall -> hall.build(level));
        var atLimit = halls.getFirst().floor().offset(6, 16, 6);
        var aboveLimit = atLimit.above();
        for (var pos : List.of(atLimit, aboveLimit)) {
            place(level, pos.west(), Blocks.DISPENSER);
            place(level, pos, Blocks.BARREL);
        }
        Runnable refresh = () -> FactoryMultiblock.refresh(level, panel.getBlockPos());
        refresh.run();
        halls.forEach(hall -> hall.check(test, panel, true, "Enclosed hall"));
        test.assertTrue(panel.shape().height() == 16 && panel.bus().memberAt(atLimit)==null
                && panel.bus().memberAt(aboveLimit) == null, "Tall displays must not extend the factory LAN");

        for (var hall : halls) place(level, hall.centerTile(), Blocks.AIR);
        refresh.run();
        halls.forEach(hall -> hall.check(test, panel, false, "Roof gap accepted"));
        for (var hall : halls) {
            place(level, hall.centerTile(), hall.inner());
            place(level, hall.rim(), WORKSHOP_GRID_LIGHT.get());
        }
        refresh.run();
        halls.forEach(hall -> hall.check(test, panel, false, "Fixture on outer rim accepted"));
        for (var hall : halls) {
            place(level, hall.rim(), hall.walls()[0]);
            place(level, hall.upperWall(), Blocks.AIR);
        }
        refresh.run();
        halls.forEach(hall -> hall.check(test, panel, false, "Upper wall gap accepted"));
        for (var hall : halls) place(level, hall.upperWall(), hall.inner());
        refresh.run();
        halls.forEach(hall -> hall.check(test, panel, true, "Restored wall and roof"));
        System.out.println("IFN_HALLS_OK simulation=32x32x32 processing=32x32x32 sequence=16x8x8+8x16x8 LAN=16");
    }
}
