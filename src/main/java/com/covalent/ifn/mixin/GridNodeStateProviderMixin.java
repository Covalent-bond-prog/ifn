package com.covalent.ifn.mixin;

import appeng.api.integrations.igtooltip.TooltipBuilder;
import appeng.api.integrations.igtooltip.TooltipContext;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.parts.IPart;
import appeng.integration.modules.igtooltip.parts.GridNodeStateProvider;
import appeng.me.GridNode;
import appeng.parts.AEBasePart;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.net.NetInfoBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GridNodeStateProvider.class)
public abstract class GridNodeStateProviderMixin {

    @Inject(method = "provideServerData", at = @At("HEAD"), cancellable = true)
    private void ifn$provide(Player player, IPart part, CompoundTag data, CallbackInfo ci) {
        IGridNode node = part.getGridNode();
        if (!(node instanceof GridNode gridNode)) {
            return;
        }
        IGrid grid = gridNode.getGrid();
        if (grid == null || !ChannelGate.addressingEnabled(grid)) {
            return;
        }
        if (!(part instanceof AEBasePart base) || base.getBlockEntity() == null || base.getSide() == null) return;
        var snapshot = NetInfoBuilder.build(player.level(), base.getBlockEntity().getBlockPos(), base.getSide().ordinal());
        if (!snapshot.contains("deviceState")) return;
        data.putString("ifnState", snapshot.getString("deviceState"));
        ci.cancel();
    }

    @Inject(method = "buildTooltip", at = @At("HEAD"))
    private void ifn$tooltip(IPart part, TooltipContext context, TooltipBuilder tooltip, CallbackInfo ci) {
        CompoundTag data = context.serverData();
        if (data.contains("ifnState")) {
            tooltip.addLine(Component.translatable(data.getString("ifnState")));
        }
    }
}
