package com.covalent.ifn.block;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class NetworkSwitchBlock extends AEBaseEntityBlock<NetworkSwitchBlockEntity> {
    public static final int UPLINK_CAPACITY = 32;

    public NetworkSwitchBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    public void bindBlockEntity() {
        setBlockEntity(NetworkSwitchBlockEntity.class, IfnBlockEntities.NETWORK_SWITCH.get(), null, null);
    }
}
