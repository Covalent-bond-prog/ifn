package com.covalent.ifn.workshop;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.slot.AppEngSlot;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.DeviceStatus;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

public final class WorkshopMenu extends AEBaseMenu {
    public static final MenuType<WorkshopMenu> TYPE = MenuTypeBuilder.create(WorkshopMenu::new,WorkshopController.class)
            .withMenuTitle(c -> c.kind() == Kind.NETWORK ? Component.translatable("gui.ifn.workshop.panel") : c.getBlockState().getBlock().getName())
            .buildUnregistered(ResourceLocation.parse("ifn:workshop"));
    public final WorkshopController host;
    @GuiSync(10) public boolean formed;
    @GuiSync(11) public int devices;
    @GuiSync(12) public long routes;
    @GuiSync(13) public int used;
    @GuiSync(14) public int page;
    @GuiSync(15) public int pages;
    @GuiSync(16) public String entries = "";
    @GuiSync(17) public int side;
    @GuiSync(18) public int height;
    @GuiSync(19) public int bits;
    @GuiSync(20) public String batch = "0";
    @GuiSync(21) public int patterns;
    @GuiSync(22) public boolean powered;
    @GuiSync(23) public int switches;
    @GuiSync(24) public int cards;
    public WorkshopMenu(MenuType<WorkshopMenu> type, int id, Inventory inv, WorkshopController host) {
        super(type,id,inv,host);
        this.host = host;
        registerClientAction("change", Integer.class, change -> {
            if (!stillValid(getPlayer()) || getPlayer().isSpectator()) return;
            if (change == 0) host.tune();
            else if (Math.abs((long)change) == 1) page = Math.clamp(page+change,0,Math.max(0,pages-1));
            update();
        });
        var slots = host.getInternalInventory();
        for (int i=0; i<slots.size(); i++) addSlot(new AppEngSlot(slots,i),SlotSemantics.STORAGE_CELL);
        createPlayerInventorySlots(inv);
        if (isServerSide()) update();
    }
    @Override public boolean stillValid(Player p) {
        return super.stillValid(p) && !host.isRemoved() && host.getLevel() == p.level()
                && p.distanceToSqr(host.getBlockPos().getCenter()) <= 64;
    }
    public void change(int by) { sendClientAction("change",by); }
    @Override public void broadcastChanges() {
        if (isServerSide() && getPlayer().getServer().getTickCount()%5 == 0) update();
        super.broadcastChanges();
    }
    private void update() {
        var panel = host.panel();
        formed = panel != null;
        entries = "";
        cards = host.cards();
        bits = host.bits();
        batch = host.lastBatch().toString();
        patterns = host.published();
        if (!formed) { powered = false; pages = 0; return; }
        powered = panel.power().powered();
        var layout = panel.shape().layout();
        var room = layout.at(host.getBlockPos());
        devices = room.devices().size();
        side = layout.sideLimit();
        height = layout.height();
        switches = layout.switches();
        if (host.kind() != Kind.NETWORK) return;
        var bus = panel.bus();
        routes = bus.routerSlots();
        used = bus.slotsUsed();
        var members = bus.members();
        devices = members.size();
        pages = Math.max(1, (devices+3)/4);
        page = Math.min(page,pages-1);
        var rows = new java.util.StringJoiner("\n");
        for (int i=page*4; i<Math.min(devices,page*4+4); i++) {
            var member = members.get(i);
            String name = member.name().replaceAll("[\\p{Cntrl}]", " ");
            rows.add((member.address() == 0 ? "—" : DeviceAddress.text(member.address())) + "\t"
                    + name.substring(0,Math.min(name.length(),56)) + "\t" + DeviceStatus.of(bus.stateOf(member.pos())).key());
        }
        entries = rows.toString();
    }
}
