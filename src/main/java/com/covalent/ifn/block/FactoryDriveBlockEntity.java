package com.covalent.ifn.block;

import appeng.blockentity.storage.DriveBlockEntity;
import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class FactoryDriveBlockEntity extends DriveBlockEntity implements IFactoryDevice {

    public FactoryDriveBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.FACTORY_DRIVE.get(), pos, state);
    }

    @Override
    public String factoryDeviceName() {
        return this.getBlockState().getBlock().getName().getString();
    }

    @Override
    public boolean needsFactoryAddress() {
        return true;
    }
}
