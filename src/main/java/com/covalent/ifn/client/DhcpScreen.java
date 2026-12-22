package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AETextField;
import appeng.client.gui.widgets.IconButton;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.item.NetworkToolItem;
import com.covalent.ifn.menu.DhcpMenu;
import com.covalent.ifn.net.AskDhcpPayload;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.DhcpConfig;
import com.covalent.ifn.net.DhcpConfigPayload;
import com.covalent.ifn.net.DhcpPool;
import com.covalent.ifn.net.DhcpLeases;
import com.covalent.ifn.net.DhcpReservation;
import com.covalent.ifn.net.Ipv4Subnet;
import com.covalent.ifn.net.SetDhcpPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class DhcpScreen extends AEBaseScreen<DhcpMenu> {
    private static final int ROW_HEIGHT = 22;
    private static final int VISIBLE_ROWS = 5;
    private static final int LIST_TOP = 46;
    private static final int CONTENT_X = 8;

    private static DhcpScreen current;

    private enum Page {
        POOL("gui.ifn.dhcp.pools", Icon.COG),
        RESERVE("gui.ifn.dhcp.reservations", Icon.LOCKED),
        EXCLUDE("gui.ifn.dhcp.exclusions", Icon.INVALID),
        LEASES("gui.ifn.dhcp.lease_tab", Icon.WHITELIST);

        private final String title;
        private final Icon icon;

        Page(String title, Icon icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private final Map<Page, List<String[]>> rows = new EnumMap<>(Page.class);
    private final Map<Page, Integer> scrolls = new EnumMap<>(Page.class);
    private final List<ModeButton> modeButtons = new ArrayList<>();
    private final List<AbstractWidget> rowWidgets = new ArrayList<>();
    private final Inventory inventory;

    private Page page = Page.POOL;
    private String subnet = "";
    private int leases;
    private boolean received;
    private DhcpLeases leaseView;
    private int leasePage, refreshTicks;
    private final Button add, saveButton, previous, next;

    public static void acceptLeases(DhcpLeases view) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof DhcpScreen screen
                && screen.getMenu().getHost().getBlockPos().equals(view.server())) {
            screen.leaseView = view;
            screen.leasePage = view.page();
            screen.leases = view.total();
        }
    }

    private void requestPage(int page) {
        leasePage = page;
        PacketDistributor.sendToServer(new AskDhcpPayload(getMenu().getHost().getBlockPos(), page));
        refreshTicks = 40;
    }
    private String notice = "";
    private boolean noticeError;
    private int noticeTicks;

    public DhcpScreen(DhcpMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        inventory = playerInventory;
        current = this;

        for (Page value : Page.values()) {
            rows.put(value, new ArrayList<>());
            scrolls.put(value, 0);
            ModeButton button = new ModeButton(value, value.icon, Component.translatable(value.title), b -> setPage(value));
            modeButtons.add(button);
            addToLeftToolbar(button);
        }

        add = this.widgets.addButton("add", Component.translatable("gui.ifn.dhcp.add"), this::addRow);
        this.widgets.addButton("cancel", Component.translatable("gui.ifn.dhcp.cancel"), this::onClose);
        saveButton = this.widgets.addButton("save", Component.translatable("gui.ifn.dhcp.save"), this::save);
        previous = this.widgets.addButton("previous", Component.literal("◀"), () -> requestPage(leasePage - 1));
        next = this.widgets.addButton("next", Component.literal("▶"), () -> requestPage(leasePage + 1));
        setTextContent("dialog_title", menu.getHost().getBlockState().getBlock().getName());
    }

    public static void accept(DhcpConfigPayload payload) {
        if (current != null && current.getMenu().getHost().getBlockPos().equals(payload.pos())) {
            current.apply(payload.config(), payload.subnet(), payload.leases(), payload.notice(), payload.refresh());
        }
    }

    private void apply(DhcpConfig config, String subnet, int leases, String notice, boolean refresh) {
        this.subnet = subnet == null ? "" : subnet;
        this.leases = leases;

        if (!refresh) {
            if (notice != null && !notice.isEmpty()) {
                showNotice(notice, true);
            }
            return;
        }

        boolean first = !received;
        received = true;

        rows.get(Page.POOL).clear();
        for (DhcpPool pool : config.pools()) {
            rows.get(Page.POOL).add(new String[]{DeviceAddress.text(pool.start()), DeviceAddress.text(pool.end())});
        }
        rows.get(Page.RESERVE).clear();
        for (DhcpReservation reservation : config.reservations()) {
            rows.get(Page.RESERVE).add(new String[]{
                    DeviceAddress.text(reservation.ip()), DeviceAddress.macText(reservation.mac())});
        }
        rows.get(Page.EXCLUDE).clear();
        for (int ip : config.excluded()) {
            rows.get(Page.EXCLUDE).add(new String[]{DeviceAddress.text(ip)});
        }

        if (notice != null && !notice.isEmpty()) {
            showNotice(notice, true);
        } else if (!first) {
            showNotice(Component.translatable("gui.ifn.dhcp.saved").getString(), false);
        }
        rebuildRowWidgets();
    }

    private void showNotice(String text, boolean error) {
        this.notice = text;
        this.noticeError = error;
        this.noticeTicks = 100;
    }

    @Override
    protected void init() {
        super.init();
        rebuildRowWidgets();
        if (!received) PacketDistributor.sendToServer(new AskDhcpPayload(getMenu().getHost().getBlockPos(), -1));
    }

    private void setPage(Page value) {
        if (page == value) {
            return;
        }
        page = value;
        if (page == Page.LEASES) requestPage(0);
        rebuildRowWidgets();
    }

    private void addRow() {
        List<String[]> list = rows.get(page);
        if (!received) { showNotice(Component.translatable("gui.ifn.dhcp.loading").getString(), false); return; }
        if (page == Page.POOL && list.isEmpty() && !subnet.isEmpty()) {
            var pool = getMenu().getHost() instanceof DhcpBlockEntity server && server.isFactoryModule()
                    ? new DhcpPool(FactoryNumbers.POOL_START, FactoryNumbers.POOL_END)
                    : DhcpPool.suggested(Ipv4Subnet.parse(subnet, DeviceAddress.DEFAULT_PREFIX));
            list.add(new String[]{DeviceAddress.text(pool.start()), DeviceAddress.text(pool.end())});
        } else if (page == Page.RESERVE) {
            var addresses = NetworkToolItem.savedMacs(inventory);
            list.add(new String[]{"", addresses.isEmpty() ? "" : addresses.getFirst()});
            if (addresses.size() > 1) showNotice(Component.translatable("gui.ifn.dhcp.cycle_mac").getString(), false);
        } else {
            list.add(page == Page.EXCLUDE ? new String[]{""} : new String[]{"", ""});
        }
        scrolls.put(page, Math.max(0, list.size() - VISIBLE_ROWS));
        rebuildRowWidgets();
    }

    private void deleteRow(int index) {
        List<String[]> list = rows.get(page);
        if (index >= 0 && index < list.size()) {
            list.remove(index);
            rebuildRowWidgets();
        }
    }

    private void rebuildRowWidgets() {
        if (rowWidgets.contains(getFocused())) setFocused(null);
        for (AbstractWidget widget : rowWidgets) {
            this.removeWidget(widget);
        }
        rowWidgets.clear();

        List<String[]> list = rows.get(page);
        int maxScroll = Math.max(0, list.size() - VISIBLE_ROWS);
        int scroll = Math.min(Math.max(0, scrolls.getOrDefault(page, 0)), maxScroll);
        scrolls.put(page, scroll);

        for (int i = scroll; i < Math.min(list.size(), scroll + VISIBLE_ROWS); i++) {
            buildRow(i, list.get(i), leftPos + CONTENT_X, topPos + LIST_TOP + (i - scroll) * ROW_HEIGHT);
        }
    }

    private void buildRow(int index, String[] row, int x, int y) {
        switch (page) {
            case POOL -> {
                addRowWidget(ipField(x, y + 1, row[0], "start", value -> row[0] = value));
                addRowWidget(ipField(x + 105, y + 1, row[1], "end", value -> row[1] = value));
            }
            case RESERVE -> {
                addRowWidget(ipField(x, y + 1, row[0], "address", value -> row[0] = value));
                addRowWidget(field(x + 105, y + 1, 99, row[1], "02:00:00:00:00:01", value -> row[1] = value));
            }
            case EXCLUDE -> addRowWidget(ipField(x, y + 1, row[0], "address", value -> row[0] = value));
        }
        addRowWidget(new DeleteButton(x + 208, y + 2, index));
    }

    private Ipv4Field ipField(int x, int y, String value, String label, Consumer<String> sink) {
        return new Ipv4Field(style, font, x, y, 100, Component.translatable("gui.ifn.ipv4." + label), value, sink);
    }

    private void addRowWidget(AbstractWidget widget) {
        rowWidgets.add(widget);
        this.addRenderableWidget(widget);
    }

    private AETextField field(int x, int y, int width, String value, String placeholder, Consumer<String> sink) {
        AETextField field = new AETextField(this.style, this.font, x + 2, y + 2, width, 20);
        field.setBordered(false);
        field.setMaxLength(64);
        field.setValue(value == null ? "" : value);
        field.setPlaceholder(Component.literal(placeholder));
        field.setResponder(sink);
        return field;
    }

    private void save() {
        if (!received) { showNotice(Component.translatable("gui.ifn.dhcp.loading").getString(), false); return; }
        DhcpConfig config;
        try {
            config = collect();
        } catch (IllegalArgumentException e) {
            showNotice(Component.translatable(e.getMessage()).getString(), true);
            return;
        }
        PacketDistributor.sendToServer(new SetDhcpPayload(getMenu().getHost().getBlockPos(), config));
    }

    private DhcpConfig collect() {
        List<DhcpPool> pools = new ArrayList<>();
        int line = 0;
        for (String[] row : rows.get(Page.POOL)) {
            line++;
            int start = parseIp(row[0]);
            int end = parseIp(row[1]);
            if (start == 0 && end == 0) {
                throw new IllegalArgumentException(Component.translatable("gui.ifn.dhcp.blank", line).getString());
            }
            if (start == 0 || end == 0) {
                throw new IllegalArgumentException(Component.translatable("gui.ifn.dhcp.missing_end", line).getString());
            }
            if (Integer.compareUnsigned(start, end) > 0) {
                throw new IllegalArgumentException(Component.translatable("gui.ifn.dhcp.reversed", line).getString());
            }
            pools.add(new DhcpPool(start, end));
        }

        List<DhcpReservation> reservations = new ArrayList<>();
        line = 0;
        for (String[] row : rows.get(Page.RESERVE)) {
            line++;
            String ipText = row[0] == null ? "" : row[0].trim();
            String macText = row[1] == null ? "" : row[1].trim();
            if (ipText.isEmpty() && macText.isEmpty()) {
                continue;
            }
            if (ipText.isEmpty() || macText.isEmpty()) {
                throw new IllegalArgumentException(Component.translatable("gui.ifn.dhcp.missing_mac", line).getString());
            }
            try {
                reservations.add(new DhcpReservation(DeviceAddress.parse(ipText), DeviceAddress.parseMac(macText)));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(Component.translatable("gui.ifn.dhcp.invalid_reservation", line, Component.translatable(e.getMessage()).getString()).getString());
            }
        }

        List<Integer> excluded = new ArrayList<>();
        line = 0;
        for (String[] row : rows.get(Page.EXCLUDE)) {
            line++;
            int ip = parseIp(row[0]);
            if (ip != 0) {
                excluded.add(ip);
            }
        }

        return new DhcpConfig(pools, reservations, excluded);
    }

    private static int parseIp(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        try {
            return DeviceAddress.parse(trimmed);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(Component.translatable("gui.ifn.dhcp.invalid_ip", trimmed, Component.translatable(e.getMessage()).getString()).getString());
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();

        for (ModeButton button : modeButtons) {
            button.setSelected(button.page == page);
        }

        List<String[]> list = rows.get(page);
        boolean view = page == Page.LEASES;
        add.visible = saveButton.visible = !view;
        previous.visible = next.visible = view;
        previous.active = leasePage > 0;
        next.active = leaseView != null && leasePage + 1 <= (leaseView.total() - 1) / DhcpLeases.PAGE_SIZE;
        setTextContent("page_title", Component.translatable("gui.ifn.dhcp.page_count", Component.translatable(page.title), view ? leases : list.size()));
        setTextContent("status", statusText());
    }

    private Component statusText() {
        if (noticeTicks > 0 && !notice.isEmpty()) {
            int rgb = this.style.getColor(noticeError ? PaletteColor.ERROR : PaletteColor.DEFAULT_TEXT_COLOR).toARGB()
                    & 0xFFFFFF;
            return Component.literal(notice).withStyle(style -> style.withColor(rgb));
        }
        if (subnet.isEmpty()) {
            return Component.translatable("gui.ifn.dhcp.no_root");
        }
        return Component.translatable("gui.ifn.dhcp.status", subnet, leases);
    }

    @Override
    public void drawBG(GuiGraphics graphics, int offsetX, int offsetY, int mouseX, int mouseY, float partialTicks) {
        super.drawBG(graphics, offsetX, offsetY, mouseX, mouseY, partialTicks);

        List<String[]> list = rows.get(page);
        if (page == Page.LEASES && leaseView != null && !leaseView.rows().isEmpty()) {
            for (int i = 0; i < leaseView.rows().size(); i++) {
                int x = offsetX + CONTENT_X + (i % DhcpLeases.COLUMNS) * 18;
                int y = offsetY + LIST_TOP + (i / DhcpLeases.COLUMNS) * 18;
                graphics.fill(x, y, x + 18, y + 18, 0xff686574);
                graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xffacaab1);
                graphics.renderItem(icon(leaseView.rows().get(i)), x + 1, y + 1);
            }
            return;
        }
        if (list.isEmpty()) {
            drawWrapped(graphics, emptyHint(), offsetX + CONTENT_X, offsetY + LIST_TOP + 4,
                    156, mutedColor());
            return;
        }
        int scroll = scrolls.getOrDefault(page, 0);
        int shown = Math.min(list.size() - scroll, VISIBLE_ROWS);
        for (int i = 0; i < shown; i++) {
            int y = offsetY + LIST_TOP + i * ROW_HEIGHT + ROW_HEIGHT - 1;
            graphics.fill(offsetX + CONTENT_X - 2, y, offsetX + CONTENT_X + 224, y + 1, 0x1A413F54);
        }
    }

    private static net.minecraft.world.item.ItemStack icon(DhcpLeases.Row row) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(row.item()).getDefaultInstance();
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        int x = mouseX - leftPos - CONTENT_X, y = mouseY - topPos - LIST_TOP;
        if (page != Page.LEASES || leaseView == null || x < 0 || x >= DhcpLeases.COLUMNS * 18 || y < 0 || y >= 108) return;
        int slot = y / 18 * DhcpLeases.COLUMNS + x / 18;
        if (slot >= leaseView.rows().size()) return;
        var row = leaseView.rows().get(slot);
        graphics.renderComponentTooltip(font, List.of(icon(row).getHoverName(),
                row.location().isEmpty() ? Component.translatable("gui.ifn.dhcp.unknown_location") : Component.literal(row.location()),
                Component.literal("IP  " + DeviceAddress.text(row.ip())), Component.literal("MAC  " + DeviceAddress.macText(row.mac())),
                Component.translatable(row.reserved() ? "gui.ifn.dhcp.held" : "gui.ifn.dhcp.attached")), mouseX, mouseY);
    }

    private String emptyHint() {
        return switch (page) {
            case POOL -> Component.translatable("gui.ifn.dhcp.empty_pool").getString();
            case RESERVE -> Component.translatable("gui.ifn.dhcp.no_reservations").getString();
            case LEASES -> Component.translatable("gui.ifn.dhcp.no_leases").getString();
            case EXCLUDE -> Component.translatable("gui.ifn.dhcp.no_exclusions").getString();
        };
    }

    private void drawWrapped(GuiGraphics graphics, String text, int x, int y, int maxWidth, int color) {
        StringBuilder line = new StringBuilder();
        int lineY = y;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String candidate = line + String.valueOf(c);
            if (!line.isEmpty() && this.font.width(candidate) > maxWidth) {
                graphics.drawString(this.font, line.toString(), x, lineY, color, false);
                line.setLength(0);
                lineY += 10;
            }
            line.append(c);
        }
        if (!line.isEmpty()) {
            graphics.drawString(this.font, line.toString(), x, lineY, color, false);
        }
    }

    private int mutedColor() {
        return this.style.getColor(PaletteColor.MUTED_TEXT_COLOR).toARGB();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (page == Page.LEASES && --refreshTicks <= 0) requestPage(leasePage);
        if (noticeTicks > 0) {
            noticeTicks--;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && page == Page.RESERVE) {
            for (var widget : rowWidgets) {
                if (!(widget instanceof AETextField field) || !field.isMouseOver(mouseX, mouseY)) continue;
                var addresses = NetworkToolItem.savedMacs(inventory);
                if (addresses.size() < 2) break;
                int index = addresses.indexOf(field.getValue().trim().toUpperCase(java.util.Locale.ROOT));
                int next = index < 0 ? 0 : Math.floorMod(index - (int) Math.signum(scrollY), addresses.size());
                field.setValue(addresses.get(next));
                return true;
            }
        }
        if (scrollY != 0 && inList(mouseX, mouseY)) {
            List<String[]> list = rows.get(page);
            int maxScroll = Math.max(0, list.size() - VISIBLE_ROWS);
            int next = Math.min(Math.max(0, scrolls.getOrDefault(page, 0) - (int) Math.signum(scrollY)), maxScroll);
            if (next != scrolls.getOrDefault(page, 0)) {
                scrolls.put(page, next);
                rebuildRowWidgets();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean inList(double mouseX, double mouseY) {
        return mouseX >= leftPos + CONTENT_X - 2 && mouseX < leftPos + CONTENT_X + 224
                && mouseY >= topPos + LIST_TOP && mouseY < topPos + LIST_TOP + VISIBLE_ROWS * ROW_HEIGHT;
    }

    private static final class ModeButton extends IconButton {
        private final Page page;
        private final Icon icon;
        private final Component label;
        private boolean selected;

        private ModeButton(Page page, Icon icon, Component label, Button.OnPress press) {
            super(press);
            this.page = page;
            this.icon = icon;
            this.label = label;
        }

        @Override
        protected Icon getIcon() {
            return icon;
        }

        private void setSelected(boolean value) {
            this.selected = value;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            if (!this.visible) {
                return;
            }
            int offset = this.isHovered() ? 1 : 0;
            Icon backdrop = this.selected
                    ? Icon.TOOLBAR_BUTTON_BACKGROUND_FOCUS
                    : (this.isHovered() ? Icon.TOOLBAR_BUTTON_BACKGROUND_HOVER
                    : Icon.TOOLBAR_BUTTON_BACKGROUND);
            backdrop.getBlitter().dest(this.getX() - 1, this.getY() + offset, 18, 20).zOffset(2).blit(graphics);
            icon.getBlitter().dest(this.getX(), this.getY() + 1 + offset).zOffset(3).blit(graphics);
        }

        @Override
        public List<Component> getTooltipMessage() {
            return List.of(label);
        }
    }

    private final class DeleteButton extends IconButton {
        private DeleteButton(int x, int y, int index) {
            super(button -> DhcpScreen.this.deleteRow(index));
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
            return List.of(Component.translatable("gui.ifn.dhcp.delete_row"));
        }
    }
}
