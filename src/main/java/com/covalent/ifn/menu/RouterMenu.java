package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.guisync.GuiSync;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public class RouterMenu extends AEBaseMenu {

    public static final MenuType<RouterMenu> TYPE = MenuTypeBuilder
            .create(RouterMenu::new, NetworkRouterBlockEntity.class)
            .withMenuTitle(host -> host.getBlockState().getBlock().getName())
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "router"));

    private final NetworkRouterBlockEntity host;
    @GuiSync(10) public boolean routing;
    @GuiSync(11) public boolean lightning;
    @GuiSync(12) public int frequency;
    @GuiSync(13) public int channels;
    @GuiSync(14) public int radius;
    @GuiSync(15) public boolean online;

    public boolean editable() {
        if (!stillValid(getPlayer()) || !getPlayer().mayBuild() || host.switching()) return false;
        var node = host.getMainNode().getNode();
        var owner = node == null ? null : node.getOwningPlayerProfileId();
        return owner == null || owner.equals(getPlayer().getUUID()) || getPlayer().hasPermissions(2);
    }

    public void toggle() { sendClientAction("mode"); }
    public void openDhcp() { sendClientAction("dhcp"); }
    public void tune(int channel) { sendClientAction("frequency", channel); }

    @Override public void broadcastChanges() {
        if (isServerSide()) {
            routing = host.routing();
            lightning = host.lightning();
            frequency = host.frequency();
            channels = host.downstreamChannels();
            radius = host.wireless() ? host.radius() : 0;
            online = host.uplinkReady();
        }
        super.broadcastChanges();
    }

    public RouterMenu(MenuType<RouterMenu> type, int id, Inventory playerInventory, NetworkRouterBlockEntity host) {
        super(type, id, playerInventory, host);
        this.host = host;
        if (host.wireless()) setupUpgrades(host.getUpgrades());
        createPlayerInventorySlots(playerInventory);
        registerClientAction("mode", () -> {
            if (editable()) {
                host.toggleBridge();
                IfnMod.sendRouterConfig((net.minecraft.server.level.ServerPlayer)getPlayer(), host, "");
            }
        });
        registerClientAction("dhcp", () -> {
            if (editable() && host.routing()) MenuOpener.open(DhcpMenu.TYPE, getPlayer(), MenuLocators.forBlockEntity(host));
        });
        registerClientAction("frequency", Integer.class, value -> {
            if (editable()) host.setFrequency(value);
        });
    }

    public NetworkRouterBlockEntity getHost() {
        return host;
    }
}
