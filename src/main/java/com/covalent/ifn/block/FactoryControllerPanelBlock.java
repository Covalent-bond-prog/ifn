package com.covalent.ifn.block;

import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.factory.FactoryCoverBlock;
import com.covalent.ifn.factory.FactoryPattern;
import com.covalent.ifn.factory.FactoryShape;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class FactoryControllerPanelBlock extends FactoryCoverBlock implements EntityBlock {

    private static final String UUID_KEY = "ifn_machine";

    public FactoryControllerPanelBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!level.isClientSide && !state.is(next.getBlock()) && state.getValue(FORMED)) {
            FactoryMultiblock.dissolveAround(level, pos);
        }
        super.onRemove(state, level, pos, next, moved);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FactoryControllerPanelBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof FactoryControllerPanelBlockEntity panel) {
                panel.serverTick();
            }
        };
    }


    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof FactoryControllerPanelBlockEntity panel)) {
            return;
        }

        UUID fromItem = readUuid(stack);
        if (fromItem != null) {
            panel.adopt(fromItem, true);
            return;
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (level.getBlockEntity(pos.relative(dir)) instanceof FactoryControllerPanelBlockEntity other
                    && other.master() && other.machine() != null) {
                panel.adopt(other.machine(), false);
                return;
            }
        }
        panel.adopt(UUID.randomUUID(), true);
        if (placer instanceof Player owner && level instanceof net.minecraft.server.level.ServerLevel serverLevel)
            com.covalent.ifn.loom.LoomMachine.recordOwner(serverLevel, panel.machine(), owner.getUUID());
    }


    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>(super.getDrops(state, params));
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FactoryControllerPanelBlockEntity panel
                && panel.master() && panel.machine() != null) {
            for (ItemStack drop : drops) {
                if (drop.is(this.asItem())) {
                    writeUuid(drop, panel.machine());
                }
            }
        }
        return drops;
    }


    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return report(level, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        ItemInteractionResult result = report(level, pos, player);
        return result == ItemInteractionResult.SUCCESS ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    private ItemInteractionResult report(Level level, BlockPos pos, Player player) {
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        FactoryControllerPanelBlockEntity master = FactoryMultiblock.masterPanel(level, pos);
        FactoryMultiblock.refresh(level, master != null ? master.getBlockPos() : pos);

        if (!(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.SUCCESS;
        }
        if (level.getBlockState(pos).getValue(FORMED)) {
            net.minecraft.world.level.block.entity.BlockEntity router = findRouter(level, master);
            if (router instanceof FactoryRouterBlockEntity terminalHost) {
                appeng.menu.MenuOpener.open(com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE, serverPlayer,
                        appeng.menu.locator.MenuLocators.forBlockEntity(terminalHost));
                return ItemInteractionResult.SUCCESS;
            }
            serverPlayer.sendSystemMessage(Component.literal(com.covalent.ifn.loom.LoomFault.OFFLINE.code + "  " + com.covalent.ifn.IfnText.text(serverPlayer, "factory.ifn.missing_router"))
                    .withStyle(ChatFormatting.RED));
            return ItemInteractionResult.SUCCESS;
        }

        FactoryPattern.Result result = FactoryPattern.validate(level, pos, serverPlayer);
        serverPlayer.sendSystemMessage(Component.literal(com.covalent.ifn.loom.LoomFault.OFFLINE.code + "  " + com.covalent.ifn.IfnText.text(serverPlayer, "factory.ifn.ifn_factory_incomplete"))
                .withStyle(ChatFormatting.RED));
        if (result.problems().isEmpty()) {
            serverPlayer.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(serverPlayer, "factory.ifn.checking_structure")).withStyle(ChatFormatting.GRAY));
        }
        for (String problem : result.problems()) {
            serverPlayer.sendSystemMessage(Component.literal("  - " + problem).withStyle(ChatFormatting.GRAY));
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static net.minecraft.world.level.block.entity.BlockEntity findRouter(Level level,
                                                                                FactoryControllerPanelBlockEntity master) {
        if (master == null || master.shape() == null) {
            return null;
        }
        FactoryShape shape = master.shape();
        java.util.List<net.minecraft.core.BlockPos> parts =
                com.covalent.ifn.factory.FactoryPattern.parts(shape.origin(), shape.rotation());
        for (int index : new int[]{0, 3}) {
            if (index >= parts.size()) {
                continue;
            }
            net.minecraft.core.BlockPos part = parts.get(index);
            if (level.getBlockState(part).getBlock() instanceof FactoryRouterBlock) {
                net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(part);
                if (be != null) {
                    return be;
                }
            }
        }
        return null;
    }


    public static void writeUuid(ItemStack stack, UUID id) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(UUID_KEY, id.toString()));
    }

    public static UUID readUuid(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(UUID_KEY)) {
            return null;
        }
        try {
            return UUID.fromString(tag.getString(UUID_KEY));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
