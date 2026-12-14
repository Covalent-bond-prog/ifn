package com.covalent.ifn.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.block.DnsService;
import appeng.blockentity.AEBaseBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

public final class DnsMenu extends AEBaseMenu {
    public static final MenuType<DnsMenu> TYPE = MenuTypeBuilder.create(DnsMenu::new,AEBaseBlockEntity.class)
            .withMenuTitle(host -> host.getBlockState().getBlock().getName())
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath("ifn","dns"));
    @GuiSync(10) public String config="";
    @GuiSync(11) public int revision;
    @GuiSync(12) public String feedback="";
    @GuiSync(13) public boolean online;
    private final DnsService host;

    public DnsMenu(MenuType<DnsMenu> type,int id,Inventory player,AEBaseBlockEntity host) {
        super(type,id,player,host);
        this.host=DnsService.of(host);
        registerClientAction("save",String.class,this::save);
        registerClientAction("reload",this::load);
        if(isServerSide()) load();
    }

    private void load() { config=host.config(); revision++; feedback=""; }
    public void reload() { sendClientAction("reload"); }
    public void submit(String draft) { sendClientAction("save",draft); }

    private void save(String draft) {
        var node=host.node();
        var owner=node==null ? null : node.getOwningPlayerProfileId();
        if(!stillValid(getPlayer()) || !getPlayer().mayBuild() ||
                owner!=null && !owner.equals(getPlayer().getUUID()) && !getPlayer().hasPermissions(2)) {
            feedback="gui.ifn.dns.denied";return;
        }
        if(!host.config().equals(config)) { feedback="gui.ifn.dns.stale";return; }
        try {
            host.configure(draft); load(); feedback="gui.ifn.dns.saved";
        } catch(IllegalArgumentException e) { feedback=e.getMessage(); }
    }

    @Override public void broadcastChanges() {
        if(isServerSide()) {
            var n=host.node();
            online=n!=null && n.isActive() && com.covalent.ifn.net.NetworkTopology.connected(n.getGrid())
                    && !com.covalent.ifn.factory.ChannelGate.blocksWork(n);
        }
        super.broadcastChanges();
    }
}
