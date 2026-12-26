package com.covalent.ifn.workshop;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.covalent.ifn.Wrench;
import com.covalent.ifn.registry.IfnBlockEntities;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public final class RackBlock extends AEBaseEntityBlock<RackBlockEntity> {
    public RackBlock() { super(Properties.of().strength(4, 12).sound(SoundType.METAL).noOcclusion()); }
    @Override public IOrientationStrategy getOrientationStrategy() { return OrientationStrategies.horizontalFacing(); }
    public void bind() { setBlockEntity(RackBlockEntity.class, IfnBlockEntities.RACK.get(), null, null); }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("tooltip.ifn.rack.capacity", RackBlockEntity.UNITS, RackSwitchItem.UNITS,
                RackBlockEntity.UNITS / RackSwitchItem.UNITS).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tooltip.ifn.rack.front").withStyle(ChatFormatting.GRAY));
    }

    static int row(BlockHitResult hit) {
        double y = hit.getLocation().y - hit.getBlockPos().getY();
        return Math.clamp((int) (y * RackBlockEntity.UNITS), 0, RackBlockEntity.UNITS - 1);
    }
    private static boolean front(BlockState state, BlockHitResult hit) {
        return state.getValue(BlockStateProperties.HORIZONTAL_FACING) == hit.getDirection();
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!front(state, hit) || Wrench.is(stack) || RackBlockEntity.height(stack) == 0)
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (!level.isClientSide && player.mayBuild() && !player.isSpectator() && level.getBlockEntity(pos) instanceof RackBlockEntity rack) {
            int unit = rack.mount(row(hit), stack);
            if (unit < 0) {
                player.displayClientMessage(Component.translatable("gui.ifn.rack.full", RackBlockEntity.height(stack)), true);
            } else {
                player.displayClientMessage(Component.translatable(rack.running(unit) ? "gui.ifn.rack.live" : "gui.ifn.rack.off",
                        unit + 1, stack.getHoverName()), true);
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .35F, 1.45F);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!front(state, hit) || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RackBlockEntity rack) {
            int unit = rack.anchor(row(hit));
            var stack = rack.getInternalInventory().getStackInSlot(unit);
            if (stack.isEmpty()) player.displayClientMessage(Component.translatable("gui.ifn.rack.empty", unit + 1), true);
            else if (player.isShiftKeyDown() || !player.mayBuild() || player.isSpectator()) {
                player.displayClientMessage(Component.translatable(rack.running(unit) ? "gui.ifn.rack.live" : "gui.ifn.rack.off",
                        unit + 1, stack.getHoverName()), true);
            } else {
                var out = rack.eject(unit);
                if (!player.addItem(out)) player.drop(out, false);
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, .35F, 1.45F);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
