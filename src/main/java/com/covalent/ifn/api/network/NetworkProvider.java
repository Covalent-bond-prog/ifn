package com.covalent.ifn.api.network;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface NetworkProvider {
    Supply supply(Level level, BlockPos pos, BlockState state);

    record Supply(long routes, int channels, Set<Direction> outputs) {
        public static final Supply OFFLINE = new Supply(0, 0, Set.of());
        public Supply {
            if (routes < 0 || channels < 0) throw new IllegalArgumentException("Negative factory network capacity");
            outputs = Set.copyOf(outputs);
        }
        public static Supply allSides(long routes, int channels) {
            return new Supply(routes, channels, EnumSet.allOf(Direction.class));
        }
    }
}
