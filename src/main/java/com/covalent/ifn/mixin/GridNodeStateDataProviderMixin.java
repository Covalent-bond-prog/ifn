package com.covalent.ifn.mixin;

import appeng.api.integrations.igtooltip.TooltipBuilder;
import appeng.api.integrations.igtooltip.TooltipContext;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider;
import appeng.me.GridNode;
import appeng.me.helpers.IGridConnectedBlockEntity;
import com.covalent.ifn.block.FactoryCableBlock;
import com.covalent.ifn.block.FactoryCableBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryPartBlock;
import com.covalent.ifn.net.NetInfoBuilder;
import com.covalent.ifn.registry.IfnBlocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GridNodeStateDataProvider.class)
public abstract class GridNodeStateDataProviderMixin {

    @Inject(method = "provideServerData", at = @At("HEAD"), cancellable = true)
    private void ifn$provide(Player player, BlockEntity be, CompoundTag data, CallbackInfo ci) {
        if (be.getBlockState().getBlock() == IfnBlocks.FACTORY_DHCP.get()) {
            data.putBoolean("ifnFactoryModule", true);
            ci.cancel();
            return;
        }
        if (be.getBlockState().hasProperty(FactoryPartBlock.FORMED)
                && !(be instanceof FactoryRouterBlockEntity)) {
            data.putBoolean("ifnFactoryDevice", true);
            ci.cancel();
            return;
        }
        if (!(be instanceof FactoryCableBlockEntity) && adjacentToFactoryCable(be)) {
            data.putBoolean("ifnFactoryDevice", true);
            ci.cancel();
            return;
        }
        if (!(be instanceof IGridConnectedBlockEntity connected)) {
            return;
        }
        IGridNode node = connected.getActionableNode();
        if (!(node instanceof GridNode gridNode)) {
            return;
        }
        IGrid grid = gridNode.getGrid();
        if (grid == null) return;
        if (!ChannelGate.addressingEnabled(grid) && !ChannelGate.requiresProtocol(node)) return;
        var snapshot = NetInfoBuilder.build(player.level(), be.getBlockPos());
        if (!snapshot.contains("deviceState")) return;
        data.putString("ifnState", snapshot.getString("deviceState"));
        ci.cancel();
    }

    @Inject(method = "buildTooltip", at = @At("HEAD"))
    private void ifn$tooltip(BlockEntity be, TooltipContext context, TooltipBuilder tooltip, CallbackInfo ci) {
        CompoundTag data = context.serverData();
        if (data.getBoolean("ifnFactoryModule")) {
            tooltip.addLine(Component.literal(Component.translatable("jade.ifn.factory_module").getString()));
            return;
        }
        if (data.getBoolean("ifnFactoryDevice")) {
            return;
        }
        if (data.contains("ifnState")) {
            tooltip.addLine(Component.translatable(data.getString("ifnState")));
        }
    }

    private static boolean adjacentToFactoryCable(BlockEntity be) {
        if (be.getLevel() == null) {
            return false;
        }
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            if (be.getLevel().getBlockState(be.getBlockPos().relative(direction)).getBlock()
                    instanceof FactoryCableBlock) {
                return true;
            }
        }
        return false;
    }
}
