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
import net.minecraft.world.item.ItemStack;
import static com.covalent.ifn.workshop.WorkshopBlock.Kind;

public final class WorkshopMenu extends AEBaseMenu {
    public static final MenuType<WorkshopMenu> TYPE = MenuTypeBuilder.create(WorkshopMenu::new,WorkshopController.class)
            .withMenuTitle(c -> Component.translatable(switch (c.kind()) {
                case EQUIPMENT -> "gui.ifn.workshop.equipment";
                case NETWORK -> "gui.ifn.workshop.panel";
                case CRAFTING -> "gui.ifn.workshop.crafting";
                case SIMULATION -> "gui.ifn.workshop.simulation";
                case PETROCHEMICAL -> "gui.ifn.workshop.petrochemical";
                case PANDORA -> "gui.ifn.workshop.pandora";
                case PROCESSING -> "gui.ifn.workshop.processing";
                case LIGHTNING -> "gui.ifn.workshop.lightning";
            }))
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
    @GuiSync(19) public String detail = "";
    @GuiSync(20) public String batch = "0";
    @GuiSync(21) public int patterns;
    @GuiSync(22) public boolean powered;
    @GuiSync(23) public int switches;
    @GuiSync(24) public int cards;
    @GuiSync(25) public String operator = "";
    @GuiSync(26) public String status = "empty";
    @GuiSync(27) public int revision;
    @GuiSync(28) public int sequenceMachines;
    @GuiSync(29) public int parallelBonus;
    @GuiSync(30) public int speedBonus;
    @GuiSync(31) public boolean soundproof;
    @GuiSync(32) public int poweredStations;
    private record Edit(int slot, int revision, String source) {}
    private int inspected = -1;
    private long slotRevision;
    private ItemStack pattern = ItemStack.EMPTY;
    private ItemStack machine = ItemStack.EMPTY;

    public WorkshopMenu(MenuType<WorkshopMenu> type, int id, Inventory inv, WorkshopController host) {
        super(type,id,inv,host);
        this.host = host;
        registerClientAction("change", Integer.class, change -> {
            if (change == null || Math.abs((long)change) != 1 || !formed || pages <= firstPattern()
                    || !stillValid(getPlayer()) || getPlayer().isSpectator()) return;
            page = Math.clamp(page+change,firstPattern(),pages-1);
            update();
        });
        if (host.kind().simulated() && !host.kind().service()) registerClientAction("operator", Edit.class, edit -> {
            if (edit == null || edit.source() == null || !WorkshopController.accepted(edit.source())
                    || !stillValid(getPlayer()) || getPlayer().isSpectator() || !formed
                    || edit.slot() != page || edit.revision() != revision) return;
            update();
            if (formed && edit.revision() == revision && !pattern.isEmpty() && host.setOperator(page,edit.source())) {
                inspected = -1;
                update();
            }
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
    public int firstPattern() { return host.kind().processing() ? 1 : 0; }
    public void change(int by) { sendClientAction("change",by); }
    public void applyOperator(String source) { sendClientAction("operator",new Edit(page,revision,source)); }
    @Override public void broadcastChanges() {
        if (isServerSide() && getPlayer().getServer().getTickCount()%5 == 0) update();
        super.broadcastChanges();
    }
    private void update() {
        var panel = host.panel();
        formed = panel != null;
        entries = "";
        cards = host.cards();
        batch = host.lastBatch().toString();
        patterns = host.published();
        if (!formed) { powered = false; pages = 0; inspected = -1; return; }
        powered = panel.power().powered();
        var layout = panel.shape().layout();
        var room = layout.at(host.getBlockPos());
        devices = room.devices().size();
        side = layout.sideLimit();
        height = layout.height();
        switches = layout.switches() - (panel.rackPower() ? 0 : layout.mounted());
        if (host.kind().service()) {
            var member = panel.bus().memberAt(host.getBlockPos());
            status = !panel.bus().locallyAddressable(member) ? "OFFLINE" : DeviceAddress.text(member.address());
            entries = host.service().summary();
            return;
        }
        if (host.kind() == Kind.LIGHTNING) {
            soundproof = host.lightningSoundproof();
            poweredStations = 0;
            for (var pos : room.devices()) {
                if (host.getLevel().getBlockEntity(pos) instanceof com.covalent.ifn.sequence.SequenceMachine station
                        && LightningHall.station(station) && station.getMainNode().isActive()) poweredStations++;
            }
            return;
        }
        if (host.kind().simulated()) {
            var inv = host.getInternalInventory();
            pages = inv.size();
            page = Math.clamp(page,firstPattern(),pages-1);
            var stack = inv.getStackInSlot(page);
            var unit = host.kind().processing() ? inv.getStackInSlot(0) : ItemStack.EMPTY;
            var source = host.operator(page);
            if (page != inspected || slotRevision != host.revision(page) || !operator.equals(source)
                    || !ItemStack.matches(pattern,stack) || !ItemStack.matches(machine,unit)) {
                slotRevision = host.revision(page);
                pattern = stack.copy();
                machine = unit.copy();
                inspected = page;
                operator = source;
                revision++;
            }
            var info = host.inspect(page);
            status = info.status();
            detail = info.detail();
            entries = String.join("\n",info.rows());
            return;
        }
        if (host.kind() == Kind.CRAFTING) {
            var assembly = host.assembly();
            devices = assembly.assemblers();
            sequenceMachines = assembly.machines();
            parallelBonus = powered ? assembly.parallel() : 0;
            speedBonus = powered ? assembly.speedPercent() : 0;
            return;
        }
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
