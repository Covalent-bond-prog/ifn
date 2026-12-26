package com.covalent.ifn.workshop;

import appeng.block.AEBaseEntityBlock;
import appeng.blockentity.AEBaseBlockEntity;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class CollectorBlock extends AEBaseEntityBlock<CollectorBlock.Device> {
    public CollectorBlock() { super(Properties.of().strength(4)); }
    public void bind() { setBlockEntity(Device.class, IfnBlockEntities.COLLECTOR.get(),null,null); }
    public static final class Device extends AEBaseBlockEntity implements IFactoryDevice {
        public Device(BlockPos pos, BlockState state) { super(IfnBlockEntities.COLLECTOR.get(),pos,state); }
        public boolean needsFactoryAddress() { return true; }
        public String factoryDeviceName() { return getBlockState().getBlock().getName().getString(); }
    }
}
