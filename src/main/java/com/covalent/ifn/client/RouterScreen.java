package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import com.covalent.ifn.net.Ipv4Subnet;
import appeng.client.gui.widgets.IconButton;
import com.covalent.ifn.menu.RouterMenu;
import com.covalent.ifn.net.AskRouterPayload;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.RouterActionPayload;
import com.covalent.ifn.net.RouterConfigPayload;
import com.covalent.ifn.net.RouterLease;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

public class RouterScreen extends AEBaseScreen<RouterMenu> {
    private static final int ROW_HEIGHT = 22;
    private static final int VISIBLE_ROWS = 4;
    private static final int LIST_TOP = 92;

    private static RouterScreen current;

    private final List<AbstractWidget> rowWidgets = new ArrayList<>();
    private List<RouterLease> leases = List.of();

    private Ipv4Field subnetField;
    private Ipv4Field maskField;
    private int scroll;
    private int subnet;
    private int prefix = 16;
    private int capacity;
    private String notice = "";
    private int noticeTicks;

    public RouterScreen(RouterMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        current = this;
        this.widgets.addButton("apply", Component.translatable("gui.ifn.router.apply"), () -> {
            if (!subnetField.complete() || !maskField.complete()) {
                showNotice(Component.translatable("gui.ifn.router.incomplete").getString());
                return;
            }
            try {
                var net = Ipv4Subnet.parse(subnetField.getValue() + "/" + maskField.getValue(), prefix);
                PacketDistributor.sendToServer(new RouterActionPayload(getMenu().getHost().getBlockPos(), net.base(), RouterActionPayload.ACTION_SET_SUBNET, 0L, net.prefix()));
            } catch (IllegalArgumentException e) { showNotice(e.getMessage()); }
        });
        this.widgets.addButton("auto", Component.translatable("gui.ifn.router.claim"), () ->
                sendAction(RouterActionPayload.ACTION_AUTO_SUBNET, 0, 0L));
        this.widgets.addButton("clear", Component.translatable("gui.ifn.router.clear"), () ->
                sendAction(RouterActionPayload.ACTION_CLEAR_ALL, 0, 0L));
        setTextContent("dialog_title", title);
    }

    public static void accept(RouterConfigPayload payload) {
        if (current != null && current.getMenu().getHost().getBlockPos().equals(payload.pos())) {
            current.apply(payload);
        }
    }

    private void apply(RouterConfigPayload payload) {
        this.subnet = payload.subnet();
        this.prefix = payload.prefix();
        this.capacity = payload.capacity();
        this.leases = payload.leases();
        if (subnetField != null) {
            subnetField.setValue(payload.subnet() == 0 ? "" : DeviceAddress.text(payload.subnet()));
        }
        if (maskField != null) maskField.setValue(DeviceAddress.text(Ipv4Subnet.mask(prefix)));
        if (!payload.notice().isEmpty()) {
            showNotice(payload.notice());
        }
        rebuildRows();
    }

    private void showNotice(String text) {
        this.notice = text;
        this.noticeTicks = 120;
    }

    @Override
    protected void init() {
        super.init();
        subnetField = addRenderableWidget(new Ipv4Field(style, font, leftPos + 69, topPos + 36, 115,
                Component.translatable("gui.ifn.router.subnet"), "", s -> {}));
        maskField = addRenderableWidget(new Ipv4Field(style, font, leftPos + 69, topPos + 56, 115,
                Component.translatable("gui.ifn.router.mask"), DeviceAddress.text(Ipv4Subnet.mask(prefix)), s -> {}));
        subnetField.onSubnetPaste(clip -> {
            try {
                var net = Ipv4Subnet.parse(clip, prefix);
                subnetField.setValue(DeviceAddress.text(net.base()));
                maskField.setValue(DeviceAddress.text(Ipv4Subnet.mask(net.prefix())));
            } catch (IllegalArgumentException invalid) { showNotice(invalid.getMessage()); }
        });
        rebuildRows();
        PacketDistributor.sendToServer(new AskRouterPayload(getMenu().getHost().getBlockPos()));
    }

    private void sendAction(int action, int subnetValue, long mac) {
        PacketDistributor.sendToServer(new RouterActionPayload(
                getMenu().getHost().getBlockPos(), subnetValue, action, mac, prefix));
    }

    private void rebuildRows() {
        for (AbstractWidget widget : rowWidgets) {
            this.removeWidget(widget);
        }
        rowWidgets.clear();

        int maxScroll = Math.max(0, leases.size() - VISIBLE_ROWS);
        scroll = Math.min(Math.max(0, scroll), maxScroll);

        for (int i = scroll; i < Math.min(leases.size(), scroll + VISIBLE_ROWS); i++) {
            RouterLease lease = leases.get(i);
            ReleaseButton button = new ReleaseButton(lease, leftPos + 164, topPos + LIST_TOP + (i - scroll) * ROW_HEIGHT + 2);
            rowWidgets.add(button);
            this.addRenderableWidget(button);
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        setTextContent("info_text", Component.translatable("gui.ifn.router.stats", prefix,
                capacity <= 0 ? Component.translatable("gui.ifn.router.unlimited").getString() : Component.translatable("gui.ifn.router.capacity", capacity).getString(), leases.size()));
        setTextContent("subnet_label", Component.translatable("gui.ifn.router.subnet"));
        setTextContent("mask_label", Component.translatable("gui.ifn.router.mask"));
        setTextContent("list_label", Component.translatable("gui.ifn.router.leases", leases.size()));
        setTextContent("notice", Component.literal(noticeTicks > 0 ? notice : ""));
    }

    @Override
    public void drawFG(GuiGraphics graphics, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(graphics, offsetX, offsetY, mouseX, mouseY);
        if (leases.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("gui.ifn.router.no_leases"),
                    8, LIST_TOP + 6, mutedColor(), false);
            return;
        }
        int color = this.style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();
        for (int i = scroll; i < Math.min(leases.size(), scroll + VISIBLE_ROWS); i++) {
            RouterLease lease = leases.get(i);
            int y = LIST_TOP + (i - scroll) * ROW_HEIGHT + 7;
            graphics.drawString(this.font, lease.ipText(), 8, y, color, false);
            graphics.drawString(this.font, lease.macText(), 58, y, mutedColor(), false);
        }
    }

    private int mutedColor() {
        return this.style.getColor(PaletteColor.MUTED_TEXT_COLOR).toARGB();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (noticeTicks > 0) {
            noticeTicks--;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && inList(mouseX, mouseY)) {
            int maxScroll = Math.max(0, leases.size() - VISIBLE_ROWS);
            int next = Math.min(Math.max(0, scroll - (int) Math.signum(scrollY)), maxScroll);
            if (next != scroll) {
                scroll = next;
                rebuildRows();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean inList(double mouseX, double mouseY) {
        return mouseX >= leftPos + 6 && mouseX < leftPos + 182
                && mouseY >= topPos + LIST_TOP && mouseY < topPos + LIST_TOP + VISIBLE_ROWS * ROW_HEIGHT;
    }

    @Override
    public void removed() {
        if (current == this) {
            current = null;
        }
        super.removed();
    }

    private final class ReleaseButton extends IconButton {
        private final long mac;

        private ReleaseButton(RouterLease lease, int x, int y) {
            super((Button.OnPress) button -> sendAction(RouterActionPayload.ACTION_RELEASE, 0, lease.mac()));
            this.mac = lease.mac();
            this.setX(x);
            this.setY(y);
            this.width = 16;
            this.height = 16;
        }

        @Override
        protected Icon getIcon() {
            return Icon.CLEAR;
        }

        @Override
        public List<Component> getTooltipMessage() {
            return List.of(Component.translatable("gui.ifn.router.release"));
        }
    }
}
