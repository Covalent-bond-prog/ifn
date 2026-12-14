package com.covalent.ifn.block;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.storage.ILinkStatus;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.api.util.IConfigManager;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.menu.ISubMenu;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.registry.IfnBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class DomainTerminalBlockEntity extends AENetworkedBlockEntity implements ITerminalHost {
    private final IConfigManager config = IConfigManager.builder(this::saveChanges)
            .registerSetting(appeng.api.config.Settings.SORT_BY, appeng.api.config.SortOrder.NAME)
            .registerSetting(appeng.api.config.Settings.VIEW_MODE, appeng.api.config.ViewItems.ALL)
            .registerSetting(appeng.api.config.Settings.SORT_DIRECTION, appeng.api.config.SortDir.ASCENDING)
            .build();

    public DomainTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.DOMAIN_TERMINAL.get(), pos, state);
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(2);
    }

    public IGrid network() {
        var node = getMainNode().getNode();
        if (node == null || !node.isActive() || ChannelGate.blocksWork(node)) return null;
        for (var root : node.getGrid().getMachines(RootControllerUnitBlockEntity.class))
            if (root.globalActive()) return node.getGrid();
        return null;
    }

    public boolean permits(Player player) {
        var grid = network();
        if (grid == null) return false;
        for (var root : grid.getMachines(RootControllerUnitBlockEntity.class)) {
            if (!root.globalActive()) continue;
            var owner = root.getMainNode().getNode().getOwningPlayerProfileId();
            if (player.hasPermissions(2) || player.getUUID().equals(owner)) return true;
        }
        return false;
    }

    private static final MEStorage EMPTY = new MEStorage() {
        @Override public net.minecraft.network.chat.Component getDescription() {
            return net.minecraft.network.chat.Component.translatable("block.ifn.overload_terminal");
        }
    };

    @Override public MEStorage getInventory() {
        var grid = network();
        return grid == null ? EMPTY : grid.getStorageService().getInventory();
    }
    @Override public ILinkStatus getLinkStatus() {
        return network() == null ? ILinkStatus.ofDisconnected() : ILinkStatus.ofManagedNode(getMainNode());
    }
    @Override public IConfigManager getConfigManager() { return config; }
    @Override public void returnToMainMenu(Player player, ISubMenu menu) {
        if (permits(player)) appeng.menu.MenuOpener.open(com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE,
                player, menu.getLocator(), true);
    }
    @Override public ItemStack getMainMenuIcon() { return new ItemStack(getBlockState().getBlock()); }
}
