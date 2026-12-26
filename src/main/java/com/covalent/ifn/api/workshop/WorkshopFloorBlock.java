package com.covalent.ifn.api.workshop;

import com.covalent.ifn.block.FactoryFloorBlock;
import java.util.Objects;

public class WorkshopFloorBlock extends FactoryFloorBlock {
    private final WorkshopMaterials.Floor material;
    public WorkshopFloorBlock(Properties properties, WorkshopMaterials.Floor material) {
        super(properties);
        this.material = Objects.requireNonNull(material);
    }
    public WorkshopMaterials.Floor material() { return material; }
}
