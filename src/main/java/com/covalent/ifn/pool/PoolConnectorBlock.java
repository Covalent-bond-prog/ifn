package com.covalent.ifn.pool;

import appeng.block.AEBaseEntityBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class PoolConnectorBlock extends AEBaseEntityBlock<PoolConnectorBlockEntity> {

    private final int poolBudget;

    public PoolConnectorBlock(int poolBudget) {
        super(BlockBehaviour.Properties.of()
                .strength(3.5F, 8.0F)
                .sound(SoundType.METAL));
        this.poolBudget = poolBudget;
    }

    @Override
    public appeng.api.orientation.IOrientationStrategy getOrientationStrategy() {
        return appeng.api.orientation.OrientationStrategies.horizontalFacing();
    }

    public int poolBudget() {
        return poolBudget;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                               BlockPos pos, Player player, InteractionHand hand,
                                               BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PoolConnectorBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (com.covalent.ifn.Wrench.is(stack)) return super.useItemOn(stack, state, level, pos, player, hand, hit);

        if (player.isShiftKeyDown() && isAe2MemoryCard(stack)) {
            if (!level.isClientSide) {
                writeConnectorPos(stack, pos, be.poolBudget(), level.dimension().location().toString(), be.connectorId());
                stack.set(com.covalent.ifn.registry.IfnAttachments.CARD_MAC.get(), com.covalent.ifn.net.NetworkIdentity.mac(be));
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(
                                com.covalent.ifn.IfnText.text(player, "pool.ifn.recorded_pool_connector_at") + pos.toShortString()),
                        true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("gui.ifn.pool.state." + be.statusKey()),
                        true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            var menu = be.overload()
                    ? com.covalent.ifn.registry.IfnMenus.POOL_CONNECTOR_OVERLOAD.get()
                    : com.covalent.ifn.registry.IfnMenus.POOL_CONNECTOR.get();
            appeng.menu.MenuOpener.open(menu, sp, appeng.menu.locator.MenuLocators.forBlockEntity(be));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private static boolean isAe2MemoryCard(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(stack.getItem()).toString().equals("ae2:memory_card");
    }

    static void writeConnectorPos(ItemStack card, BlockPos pos, int poolBudget, String dimension, java.util.UUID id) {
        appeng.items.tools.MemoryCardItem.clearCard(card);
        card.set(appeng.api.ids.AEComponents.EXPORTED_SETTINGS_SOURCE,
                net.minecraft.network.chat.Component.translatable(poolBudget > 16
                        ? "block.ifn.pool_connector_overload" : "block.ifn.pool_connector"));
        CompoundTag existing = card.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        existing.putIntArray("pool_connector_pos", new int[]{pos.getX(), pos.getY(), pos.getZ()});
        existing.putInt("pool_connector_budget", poolBudget);
        existing.putString("pool_connector_dimension", dimension);
        existing.putUUID("pool_connector_id", id);
        card.set(DataComponents.CUSTOM_DATA, CustomData.of(existing));
    }
    public static void clearConnectorData(ItemStack card) {
        var data = card.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains("pool_connector_pos")) return;
        var tag = data.copyTag();
        tag.remove("pool_connector_pos");
        tag.remove("pool_connector_budget");
        tag.remove("pool_connector_dimension");
        tag.remove("pool_connector_id");
        if (tag.isEmpty()) card.remove(DataComponents.CUSTOM_DATA);
        else card.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

}
