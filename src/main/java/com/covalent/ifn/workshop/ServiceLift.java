package com.covalent.ifn.workshop;

import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ServiceLift extends Block {
    public ServiceLift() { super(Properties.of().strength(4).lightLevel(s -> 12)); }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level world, BlockPos p, Player player, BlockHitResult hit) {
        if (world instanceof ServerLevel level && !player.isPassenger() && !player.isSpectator()) {
            int dy = player.isShiftKeyDown() ? -8 : 8;
            var to = p.above(dy);
            if (!level.getBlockState(to).is(this) || !level.getBlockState(to.below()).is(IfnBlocks.WORKSHOP_FLOOR.get())
                    || !level.getBlockState(to.above()).isAir() || !level.getBlockState(to.above(2)).isAir()) return InteractionResult.FAIL;
            for (var pad : new BlockPos[]{p,to}) for (int i=0;i<24;i++) {
                double angle=i*Math.PI/12;
                level.sendParticles(ParticleTypes.END_ROD,pad.getX()+.5+.66*Math.sin(angle),
                        pad.getY()+1.1,pad.getZ()+.5+.66*Math.cos(angle),0,0,1,0,.08);
            }
            player.teleportTo(to.getX()+.5,to.getY()+1,to.getZ()+.5);
            player.resetFallDistance();
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
