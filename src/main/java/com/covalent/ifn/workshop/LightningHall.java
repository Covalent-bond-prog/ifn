package com.covalent.ifn.workshop;

import com.covalent.ifn.api.workshop.WorkshopRegistry;
import com.covalent.ifn.api.workshop.WorkshopRoom;
import com.covalent.ifn.api.workshop.WorkshopType;
import com.covalent.ifn.factory.FactoryShape;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.sequence.SequenceBlock;
import com.covalent.ifn.sequence.SequenceMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import static com.covalent.ifn.api.workshop.WorkshopMaterials.*;

public final class LightningHall {
    public static final int WIDTH = 20, DEPTH = 28, HEIGHT = 16;
    private LightningHall() {}

    static boolean station(BlockEntity device) {
        return device instanceof SequenceMachine machine && machine.kind() == SequenceBlock.Kind.LIGHTNING;
    }

    static WorkshopType type() {
        return WorkshopType.builder(WorkshopRegistry.LIGHTNING_PROCESSING, IfnBlocks.LIGHTNING_PROCESSING_CONTROLLER.get(),
                        SHIELDED, REINFORCED)
                .ceiling(SHIELDED)
                .minimum(WIDTH-4, WIDTH-4, HEIGHT-2).maximum(DEPTH-4, DEPTH-4, HEIGHT-2)
                .devices(LightningHall::station)
                .validate((level, room) -> Math.min(room.width(), room.depth()) == WIDTH-4
                        && Math.max(room.width(), room.depth()) == DEPTH-4 && !room.devices().isEmpty())
                .build();
    }

    static boolean soundproof(Level level, FactoryShape shape, WorkshopRoom room) {
        int jacket = room.type().walls().size();
        int x0 = room.min().getX() - jacket, x1 = room.max().getX() + jacket;
        int z0 = room.min().getZ() - jacket, z1 = room.max().getZ() + jacket;
        var floor = shape.floorMin();
        if (x0 < floor.getX() || x1 >= floor.getX()+shape.floorSide()
                || z0 < floor.getZ() || z1 >= floor.getZ()+shape.floorSide()) return false;
        for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++)
            if (!level.hasChunk(x,z)) return false;

        int lid = room.max().getY()+2;
        var p = new BlockPos.MutableBlockPos();
        for (int y=room.min().getY(); y<lid; y++) {
            for (int x=x0; x<=x1; x++) {
                boolean corner = x==x0 || x==x1;
                if (!sealed(level,p.set(x,y,z0),Direction.Axis.Z,corner)
                        || !sealed(level,p.set(x,y,z1),Direction.Axis.Z,corner)) return false;
            }
            for (int z=z0+1; z<z1; z++) if (!sealed(level,p.set(x0,y,z),Direction.Axis.X,false)
                    || !sealed(level,p.set(x1,y,z),Direction.Axis.X,false)) return false;
        }
        for (int x=x0; x<=x1; x++) for (int z=z0; z<=z1; z++)
            if (!SOUNDPROOF.equals(WorkshopRegistry.wall(level.getBlockState(p.set(x,lid,z)).getBlock()))) return false;
        return true;
    }

    private static boolean sealed(Level level, BlockPos pos, Direction.Axis axis, boolean corner) {
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof WorkshopDoor)) return SOUNDPROOF.equals(WorkshopRegistry.wall(state.getBlock()));
        return !corner && !state.getValue(WorkshopDoor.OPEN) && WorkshopLayout.matches(level,pos,SOUNDPROOF,axis);
    }
}
