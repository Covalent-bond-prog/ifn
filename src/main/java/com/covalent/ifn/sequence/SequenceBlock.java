package com.covalent.ifn.sequence;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class SequenceBlock extends AEBaseEntityBlock<SequenceMachine> {
    public enum Kind {
        BASIC(2, 20, 60, 32, 2),
        CERTUS(4, 20, 60, 64, 4),
        FLUIX(6, 20, 100, 128, 8),
        OVERLOAD(36, 0, 0, 0, 16),
        LIGHTNING(36, 0, 0, 0, 16),
        FRAME(0, 0, 0, 0, 0),
        SUPPLY(0, 0, 0, 0, 0),
        PIGMEE(1, 0, 0, 512, 64),
        UNIVERSAL(32, 20, 100, 256, 32);

        public final int faces, step, assembly, cost, maxParallel;

        Kind(int faces, int step, int assembly, int cost, int maxParallel) {
            this.faces = faces;
            this.step = step;
            this.assembly = assembly;
            this.cost = cost;
            this.maxParallel = maxParallel;
        }

        public boolean matrix(){return this==OVERLOAD || this==FRAME || this==SUPPLY;}
        public int lightningCost(boolean assembly) {
            return (this == LIGHTNING ? 2 : 1) * (assembly ? 3 : 1);
        }
        public boolean lightning(){return this==OVERLOAD || this==LIGHTNING;}
        public boolean logical(){return matrix() || this==LIGHTNING || this==UNIVERSAL;}
    }
    public final Kind kind;
    public SequenceBlock(Kind kind) {super(Properties.of().strength(4).sound(SoundType.METAL));this.kind=kind;}
    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    public void bind() {setBlockEntity(SequenceMachine.class,IfnBlockEntities.SEQUENCE.get(),null,(world,pos,state,m)->m.tick());}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(!level.isClientSide && level.getBlockEntity(pos) instanceof SequenceMachine m) {
            var core=m.controller();
            if(core==null) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.ifn.sequence.incomplete"),true);
            else MenuOpener.open(SequenceMenu.TYPE,player,MenuLocators.forBlockEntity(core));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
