package com.covalent.ifn.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AE2Button;
import com.covalent.ifn.workshop.WorkshopBlock.Kind;
import com.covalent.ifn.workshop.WorkshopMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class WorkshopScreen extends AEBaseScreen<WorkshopMenu> {
    private AE2Button next, prev, tune;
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
        } else if (menu.host.kind().simulated()) {
            tune = addRenderableWidget(new AE2Button(leftPos+12,topPos+99,130,17,Component.empty(),b->menu.change(0)));
        }
    }
    @Override protected void updateBeforeRender() {
        super.updateBeforeRender();
        setTextContent("dialog_title",getTitle());
        if (next != null) {
            next.active = menu.formed && menu.page+1 < menu.pages;
            prev.active = menu.formed && menu.page > 0;
        }
        if (tune != null) tune.setMessage(tr("tune",menu.bits));
    }
    private void text(GuiGraphics g, int x, int y, Component label, int max, int color) {
        g.drawString(font,font.plainSubstrByWidth(label.getString(),max),x,y,color,false);
    }
    @Override public void drawBG(GuiGraphics g,int x,int y,int mx,int my,float partial) {
        super.drawBG(g,x,y,mx,my,partial);
        PoolScreen.drawSlotFrames(menu,g,x,y,imageWidth);
        var kind = menu.host.kind();
        boolean network = kind == Kind.NETWORK;
        int gray = 0xFF454556, accent = 0xFF265980;
        text(g,x+182,y+6,tr(!menu.formed ? "invalid" : menu.powered ? "online" : "unpowered"),60,
                menu.formed && menu.powered ? 0xFF1D6859 : 0xFF9B391D);
        if (network) text(g,x+70,y+26,tr("cards",menu.cards),96,gray);
        else text(g,x+178,y+26,tr(kind == Kind.PROCESSING ? "machine" : "slots"),64,accent);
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
                line+=12;
            }
        } else {
            text(g,x+12,y+47,tr("patterns",menu.patterns),228,gray);
            text(g,x+12,y+62,tr("batch",menu.batch),228,accent);
            text(g,x+12,y+78,kind == Kind.CRAFTING ? tr("pool",menu.devices) : tr("algorithm"),228,gray);
            if (kind == Kind.PROCESSING) text(g,x+146,y+104,tr("verify"),94,accent);
        }
        text(g,x+44,y+120,Component.translatable("container.inventory"),158,gray);
    }
}
