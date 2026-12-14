package com.covalent.ifn.block;

import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public class NetworkRouterBlock extends AEBaseEntityBlock<NetworkRouterBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private final int capacity;
    private final boolean wireless;
    private final boolean overloaded;

    public NetworkRouterBlock(int capacity) {
        this(capacity, false, false);
    }

    public NetworkRouterBlock(int capacity, boolean wireless, boolean overloaded) {
        super(BlockBehaviour.Properties.of().strength(3.5F, 8.0F).sound(SoundType.METAL));
        this.capacity = capacity;
        this.wireless = wireless;
        this.overloaded = overloaded;
    }

    public int capacity() { return capacity; }
    public boolean wireless() { return wireless; }
    public boolean overloaded() { return overloaded; }

    @Override
    public appeng.api.orientation.IOrientationStrategy getOrientationStrategy() {
        return appeng.api.orientation.OrientationStrategies.horizontalFacing();
    }

    public void bindBlockEntity() {
        setBlockEntity(NetworkRouterBlockEntity.class, IfnBlockEntities.NETWORK_ROUTER.get(), null, (world, pos, state, router) -> router.serverTick());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (com.covalent.ifn.Wrench.is(stack) || stack.getItem() instanceof appeng.api.implementations.items.IMemoryCard)
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (level.getBlockEntity(pos) instanceof NetworkRouterBlockEntity router) {
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                appeng.menu.MenuOpener.open(com.covalent.ifn.menu.RouterMenu.TYPE, serverPlayer,
                        appeng.menu.locator.MenuLocators.forBlockEntity(router));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
}
