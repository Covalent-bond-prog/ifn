package com.covalent.ifn.factory;

import net.minecraft.core.BlockPos;

public record FactoryShape(BlockPos origin, int rotation, int floorSide, BlockPos floorMin) {
}
