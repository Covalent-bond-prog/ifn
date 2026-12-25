package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AE2Button;
import appeng.client.gui.widgets.AETextField;
import com.covalent.ifn.workshop.WorkshopController;
import com.covalent.ifn.workshop.WorkshopBlock.Kind;
import com.covalent.ifn.workshop.WorkshopMenu;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

public final class WorkshopScreen extends AEBaseScreen<WorkshopMenu> {
    private static final int READ_ONLY_INK = 0xFFF2F2F2;
    private AE2Button next, prev, prevRows, nextRows, apply;
    private AETextField operator;
    private int editRevision = -1, rowPage;
    private String table = "";
    private String[] rows = {};
    private static String slotTitle(Kind kind) {
        return switch (kind) {
            case PETROCHEMICAL -> "pump";
            case PANDORA -> "core";
            case PROCESSING -> "machine";
            default -> "slots";
        };
    }
    public WorkshopScreen(WorkshopMenu menu, Inventory inv, Component title, ScreenStyle style) {
        super(menu, inv, title, style);
    }
    private static Component tr(String key, Object... args) { return Component.translatable("gui.ifn.workshop."+key,args); }
    @Override protected boolean shouldAddToolbar() { return false; }
    @Override protected void init() {
        super.init();
        if (menu.host.kind() == Kind.NETWORK) {
            prev = addRenderableWidget(new AE2Button(leftPos+169,topPos+22,17,16,Component.literal("<"),b->menu.change(-1)));
            next = addRenderableWidget(new AE2Button(leftPos+222,topPos+22,17,16,Component.literal(">"),b->menu.change(1)));
        } else if (menu.host.kind().simulated() && !menu.host.kind().service()) {
            prev = arrow(177,22,false,"previous_slot",()->menu.change(-1));
            next = arrow(224,22,true,"next_slot",()->menu.change(1));
            prevRows = arrow(177,46,false,"previous_rows",()->rowPage--);
            nextRows = arrow(224,46,true,"next_rows",()->rowPage++);
            String draft = operator == null ? "" : operator.getValue();
            operator = addRenderableWidget(new AETextField(style,font,leftPos+50,topPos+98,126,12));
            operator.setBordered(false);
            operator.setTextShadow(false);
            operator.setTextColorUneditable(READ_ONLY_INK);
            operator.setMaxLength(WorkshopController.MAX_LENGTH);
            operator.setPlaceholder(tr("example"));
            operator.setValue(draft);
            int ink = style.getColor(PaletteColor.TEXTFIELD_TEXT).toARGB();
            apply = addRenderableWidget(new AE2Button(leftPos+182,topPos+96,57,16,tr("apply"),b->save()) {
                @Override protected void renderButtonText(GuiGraphics g, Font font, int padding, int color, int offset) {
                    int rgb = (active ? ink : READ_ONLY_INK) & 0xFFFFFF;
                    super.renderButtonText(g, font, padding, (color & 0xFF000000) | rgb, offset);
                }
            });
            apply.setTooltip(Tooltip.create(tr("help")));
        }
    }
    private AE2Button arrow(int x, int y, boolean forward, String key, Runnable action) {
        var button = addRenderableWidget(new AE2Button(leftPos+x,topPos+y,15,16,
                Component.literal(forward ? ">" : "<"),b->action.run()));
        button.setTooltip(Tooltip.create(tr(key)));
        return button;
    }
    private boolean modified() { return operator != null && !operator.getValue().equals(menu.operator); }
    private boolean validPath() { return WorkshopController.accepted(operator.getValue()); }
    private void save() {
        if (operator.visible && operator.active && modified() && validPath() && editRevision == menu.revision) {
            menu.applyOperator(operator.getValue());
            setFocused(null);
        }
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (operator != null && operator.visible) {
            if (key == GLFW.GLFW_KEY_ESCAPE && (operator.isFocused() || modified())) {
                operator.setValue(menu.operator);
                setFocused(null);
                return true;
            }
            if (operator.isFocused()) {
                if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                    save();
                    return true;
                }
                if (operator.keyPressed(key,scan,modifiers)) return true;
            }
        }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override protected void updateBeforeRender() {
        super.updateBeforeRender();
        setTextContent("dialog_title",getTitle());
        if (operator != null) {
            boolean synced = menu.formed && menu.revision != 0 && menu.page >= menu.firstPattern() && menu.page < menu.pages;
            next.visible = prev.visible = apply.visible = synced;
            operator.setVisible(synced);
            if (synced && editRevision != menu.revision) {
                if (operator.isFocused()) setFocused(null);
                editRevision = menu.revision;
                rowPage = 0;
                operator.setValue(menu.operator);
            }
            if (!table.equals(menu.entries)) {
                table = menu.entries;
                rows = table.isEmpty() ? new String[0] : table.split("\n");
            }
            rowPage = Math.clamp(rowPage,0,Math.max(0,(rows.length-1)/2));
            prevRows.visible = nextRows.visible = synced && rows.length > 2;
            prevRows.active = rowPage > 0;
            nextRows.active = (rowPage+1)*2 < rows.length;
            boolean editable = synced && !menu.status.equals("empty") && !getPlayer().isSpectator();
            operator.active = editable;
            operator.setEditable(editable);
            if (!editable && operator.isFocused()) setFocused(null);
            apply.active = editable && modified() && validPath();
        }
        if (next != null) {
            next.active = menu.formed && !modified() && menu.page+1 < menu.pages;
            prev.active = menu.formed && !modified() && menu.page > menu.firstPattern();
        }
    }
    private void text(GuiGraphics g, int x, int y, Component label, int max, int color) {
        g.drawString(font,font.plainSubstrByWidth(label.getString(),max),x,y,color,false);
    }
    private void drawTensor(GuiGraphics g, int x, int y, int mx, int my) {
        if (!operator.visible) return;
        int gray = 0xFF454556, accent = 0xFF265980, green = 0xFF1D6859;
        var selected = menu.getSlot(menu.page);
        g.renderOutline(x+selected.x-1,y+selected.y-1,18,18,accent);
        String slot = "#"+(menu.page+1);
        g.drawString(font,slot,x+208-font.width(slot)/2,y+26,accent,false);
        if (rows.length > 2) {
            String page = (rowPage+1)+"/"+((rows.length+1)/2);
            g.drawString(font,page,x+208-font.width(page)/2,y+50,accent,false);
        } else text(g,x+178,y+50,tr("tensor"),62,accent);
        g.fill(x+9,y+42,x+172,y+66,0xFF2A3441);
        if (rows.length == 0) {
            boolean setup = menu.status.equals("empty") || menu.status.equals("recipe");
            String label = slotTitle(menu.host.kind());
            text(g,x+12,y+44,tr(setup ? label : "operator"),155,0xFF92D8FF);
            text(g,x+12,y+56,setup ? tr("select") : Component.literal(menu.operator),155,0xFFECEFF1);
        }
        for (int i=0; i<2 && rowPage*2+i<rows.length; i++) {
            String row = rows[rowPage*2+i];
            int line = y+44+i*12;
            int countAt = row.lastIndexOf('×');
            String amount = countAt < 0 ? "" : row.substring(countAt);
            String name = countAt < 0 ? row : row.substring(0,countAt);
            int width = Math.min(128,font.width(amount));
            int color = row.startsWith("x") ? 0xFF92D8FF : row.startsWith("out ") ? 0xFFFFD498 : 0xFFECEFF1;
            text(g,x+12,line,Component.literal(name),154-width,color);
            text(g,x+169-width,line,Component.literal(amount),width,0xFFECEFF1);
            if (mx >= x+9 && mx < x+172 && my >= line-2 && my < line+10) setTooltipForNextRenderPass(Component.literal(row));
        }
        boolean failed = menu.status.startsWith("ERR_") || menu.status.startsWith("E_");
        Component state = failed ? Component.literal(menu.status) : tr("status."+menu.status);
        int color = switch (menu.status) {
            case "accepted", "ready" -> green;
            case "working", "pending" -> accent;
            case "empty" -> gray;
            default -> 0xFF9B391D;
        };
        if (modified()) {
            state = tr(validPath() ? "draft" : "path_error");
            color = validPath() ? accent : 0xFF9B391D;
        }
        text(g,x+10,y+70,state,150,color);
        text(g,x+163,y+70,tr("logs"),76,accent);
        text(g,x+10,y+83,tr("batch",menu.batch),153,gray);
        text(g,x+166,y+83,tr("published",menu.patterns),73,gray);
        text(g,x+10,y+100,tr("operator"),38,0xFF204566);
        if (operator.isFocused()) g.renderOutline(x+49,y+97,128,14,accent);
        if (my >= y+68 && my < y+81 && mx >= x+10 && mx < x+239) {
            var hint = state.copy();
            if (failed && !modified()) {
                String reason = switch (menu.status) {
                    case "ERR_FIT" -> "fit";
                    case "ERR_CONSERVATION_VIOLATION" -> "exact";
                    case "ERR_TOPOLOGY" -> "topology";
                    case "ERR_SOLUTION", "ERR_SOLUTION_SIZE" -> "format";
                    case "ERR_EXPIRED" -> "expired";
                    case "ERR_STALE" -> "stale";
                    case "ERR_BUSY" -> "busy";
                    case "ERR_NOENT", "E_NOENT" -> "missing";
                    case "ERR_TIMEOUT", "ERR_BUDGET" -> "budget";
                    default -> "program";
                };
                hint.append("\n").append(tr("error."+reason));
            }
            if (!menu.detail.isBlank()) hint.append("\n").append(menu.detail);
            setTooltipForNextRenderPass(hint.append("\n").append(tr("log_hint")));
        }
        if (my >= y+81 && my < y+95 && mx >= x+10 && mx < x+163) setTooltipForNextRenderPass(tr("batch",menu.batch));
        if (my >= y+96 && my < y+112 && mx >= x+10 && mx < x+48) setTooltipForNextRenderPass(tr("help"));
        if (!operator.isFocused() && operator.isMouseOver(mx,my)
                && (operator.getValue().isEmpty() || font.width(operator.getValue()) > operator.getWidth() - 4))
            setTooltipForNextRenderPass(operator.getValue().isEmpty() ? tr("help") : Component.literal(operator.getValue()));
    }
    @Override public void drawBG(GuiGraphics g,int x,int y,int mx,int my,float partial) {
        super.drawBG(g,x,y,mx,my,partial);
        PoolScreen.drawSlotFrames(menu,g,x,y,imageWidth);
        var kind = menu.host.kind();
        boolean network = kind == Kind.NETWORK;
        int gray = 0xFF454556, accent = 0xFF265980;
        text(g,x+44,y+120,Component.translatable("container.inventory"),158,gray);
        text(g,x+182,y+6,tr(!menu.formed ? "invalid" : menu.powered ? "online" : "unpowered"),60,
                menu.formed && menu.powered ? 0xFF1D6859 : 0xFF9B391D);
        if (kind.service()) {
            g.fill(x+9,y+21,x+239,y+112,0xff101c2a);
            g.fill(x+9,y+21,x+11,y+112,0xff28dcba);
            text(g,x+16,y+28,Component.literal("IFN  /  "+kind+"    "+(menu.formed ? menu.status : "—")),215,0xff7af3d8);
            if (!menu.formed) text(g,x+16,y+48,tr("invalid"),214,0xfffd9666);
            else {
                int row=0;
                for (String line : menu.entries.split("\n")) {
                    text(g,x+16,y+45+row*13,Component.literal(line),215,row == 0 ? 0xffe9f6ff : 0xff99bad9);
                    if (++row == 5) break;
                }
            }
            return;
        }
        if (kind == Kind.LIGHTNING) {
            if (!menu.formed) {
                text(g,x+12,y+26,tr("hint4"),226,accent);
                text(g,x+12,y+44,tr("arc_shell"),226,gray);
                text(g,x+12,y+61,tr("arc_roof"),226,gray);
                text(g,x+12,y+78,tr("arc_station"),226,gray);
                text(g,x+12,y+95,tr("arc_range"),226,gray);
            } else {
                g.fill(x+9,y+22,x+239,y+55,0xFF29253A);
                text(g,x+14,y+28,tr("arc_count",menu.devices),218,0xFFEBDEFF);
                text(g,x+14,y+42,tr("arc_grid",menu.poweredStations, menu.devices),218,0xFF8CEBFF);
                text(g,x+12,y+64,tr(menu.soundproof ? "arc_quiet" : "arc_open"),226,
                        menu.soundproof ? 0xFF1D6859 : 0xFF9B391D);
                text(g,x+12,y+80,tr("arc_jacket"),226,gray);
                text(g,x+12,y+96,tr("arc_ports"),226,accent);
            }
            return;
        }
        if (network) text(g,x+70,y+26,tr("cards",menu.cards),96,gray);
        else if (!kind.simulated() || !menu.formed) text(g,x+178,y+26,tr(slotTitle(kind)),64,accent);
        if (!menu.formed) {
            text(g,x+12,y+50,tr("hint"+kind.ordinal()),226,gray);
            text(g,x+12,y+66,tr("floor"),226,gray);
            if (kind.simulated()) text(g,x+12,y+82,tr("network"),226,gray);
        } else if (network) {
            g.drawCenteredString(font,(menu.page+1)+"/"+menu.pages,x+204,y+26,0xFFFFFFFF);
            text(g,x+10,y+43,tr("routes",menu.used,menu.routes),150,gray);
            text(g,x+163,y+43,Component.literal(menu.side+"×"+menu.side+"×"+menu.height),78,accent);
            text(g,x+10,y+55,tr("devices",menu.devices,menu.switches),228,gray);
            int line = y+68;
            for (String row : menu.entries.split("\n")) {
                String[] fields = row.split("\t");
                if (fields.length != 3) continue;
                g.fill(x+8,line-2,x+240,line+9,0xFF2A3441);
                text(g,x+11,line,Component.literal(fields[0]),82,0xFF92D8FF);
                text(g,x+95,line,Component.literal(fields[1]),72,0xFFECEFF1);
                text(g,x+169,line,Component.translatable(fields[2]),68,0xFFFFD498);
                if (my >= line-2 && my < line+9 && mx >= x+8 && mx < x+240)
                    setTooltipForNextRenderPass(Component.literal(fields[0] + "  " + fields[1] + "  ")
                            .append(Component.translatable(fields[2])));
                line+=12;
            }
        } else if (kind.simulated()) {
            drawTensor(g,x,y,mx,my);
        } else {
            text(g,x+12,y+45,tr("patterns",menu.patterns),228,gray);
            text(g,x+12,y+58,tr("batch",menu.batch),228,accent);
            text(g,x+12,y+71,tr("pool",menu.devices),228,gray);
            text(g,x+12,y+84,tr("machines",menu.sequenceMachines),228,gray);
            text(g,x+12,y+97,tr("boost",menu.parallelBonus,menu.speedBonus),228,accent);
        }
    }
}
