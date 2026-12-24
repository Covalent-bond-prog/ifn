package com.covalent.ifn.workshop;

import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class WorkshopRayLight extends Block implements EntityBlock {
    public static final int RANGE = 16;

    public WorkshopRayLight() {
        super(Properties.of().strength(3, 8).sound(SoundType.GLASS).lightLevel(state -> 15));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Emitter(pos, state);
    }

    public static float trace(BlockGetter world, BlockPos lamp) {
        var cursor = lamp.mutable();
        for (int i = 1; i <= RANGE; i++) {
            cursor.move(Direction.DOWN);
            if (cursor.getY() < world.getMinBuildHeight()) break;
            var state = world.getBlockState(cursor);
            if (state.isAir()) continue;
            var shape = state.getCollisionShape(world, cursor);
            double top = shape.max(Direction.Axis.Y, .5, .5);
            if (Double.isFinite(top)) return Math.max(0, i - (float)top);
        }
        return -RANGE;
    }

    public static final class Emitter extends BlockEntity {
        private long lastFrame = Long.MIN_VALUE;
        private float length;

        public Emitter(BlockPos pos, BlockState state) {
            super(IfnBlockEntities.WORKSHOP_RAY_LIGHT.get(), pos, state);
        }

        public float beamLength() {
            if (level == null) return 0;
            if (lastFrame != level.getGameTime()) {
                lastFrame = level.getGameTime();
                length = trace(level, worldPosition);
            }
            return length;
        }
    }
}
