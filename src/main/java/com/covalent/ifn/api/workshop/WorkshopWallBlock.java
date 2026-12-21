package com.covalent.ifn.api.workshop;

import java.util.Objects;
import net.minecraft.world.level.block.Block;

public class WorkshopWallBlock extends Block {
    private final WorkshopMaterials.Wall material;
    public WorkshopWallBlock(Properties properties, WorkshopMaterials.Wall material) {
        super(properties);
        this.material = Objects.requireNonNull(material);
    }
    public WorkshopMaterials.Wall material() { return material; }
}
