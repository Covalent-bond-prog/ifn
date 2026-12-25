package com.covalent.ifn.workshop;

import net.minecraft.world.level.block.entity.BlockEntity;

public interface RecipeSource {
    void ifn$bind(BlockEntity device,String operation);
}
