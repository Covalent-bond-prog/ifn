package com.covalent.ifn.factory;

import net.minecraft.core.BlockPos;

public record FactoryShape(BlockPos origin, int rotation, int floorSide, BlockPos floorMin,
                           com.covalent.ifn.workshop.WorkshopLayout layout) {
    public int height() { return layout.height(); }
}
