package com.covalent.ifn.client;

import appeng.api.upgrades.Upgrades;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AE2Button;
import appeng.client.gui.widgets.UpgradesPanel;
import appeng.menu.SlotSemantics;
import com.covalent.ifn.sequence.SequenceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class SequenceScreen extends AEBaseScreen<SequenceMenu> {
    private static final String[] SYMBOLS = {"—", "α", "β", "γ", "δ", "ε", "Ω"};
    private AE2Button batch;
    private final AE2Button[] faces = new AE2Button[6];

    public SequenceScreen(SequenceMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
        var slots = menu.getSlots(SlotSemantics.UPGRADE);
        if (!slots.isEmpty()) widgets.add("upgrades", new UpgradesPanel(slots,
                () -> menu.machine.kind().lightning() ? java.util.List.of(Component.translatable("gui.ifn.sequence.collapse"))
                        : Upgrades.getTooltipLinesForMachine(menu.machine.getBlockState().getBlock())));
    }

    @Override
    public void drawBG(GuiGraphics graphics, int x, int y, int mouseX, int mouseY, float partialTick) {
        super.drawBG(graphics, x, y, mouseX, mouseY, partialTick);
        PoolScreen.drawSlotFrames(menu, graphics, x, y, imageWidth);
    }

    @Override
    protected void init() {
        super.init();
        batch = addRenderableWidget(new AE2Button(leftPos + 8, topPos + 81, 92, 17, Component.empty(),
                button -> menu.cycleBatch(hasShiftDown())));
        batch.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.ifn.sequence.batch_hint")));
        if (menu.machine.kind().logical()) return;
        for (int i = 0; i < faces.length; i++) {
            final int side = i;
            faces[i] = addRenderableWidget(new AE2Button(leftPos + 8 + i % 3 * 54,
                    topPos + 22 + i / 3 * 22, 52, 20, Component.empty(), button -> menu.face(side)));
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        setTextContent("dialog_title", getTitle());
        batch.active = menu.batchConfigurable;
        batch.setMessage(menu.batch == 0 ? Component.translatable("gui.ifn.sequence.batch_auto", menu.batchLimit)
                : Component.translatable("gui.ifn.sequence.batch", menu.batch, menu.batchLimit));
        var kind = menu.machine.kind();
        if (kind.lightning()) {
            var voltage = Component.translatable(menu.collapsed ? "gui.ifn.sequence.ehv" : "gui.ifn.sequence.hv");
            setTextContent("voltage", Component.translatable("gui.ifn.sequence.supply", voltage));
            setTextContent("charges", Component.translatable("gui.ifn.sequence.charges",
                    kind.lightningCost(false), kind.lightningCost(true)));
            setTextContent("estimate", Component.translatable(menu.machine.collapseSlot() == null
                    ? "gui.ifn.sequence.bonus" : menu.collapsed ? "gui.ifn.sequence.x20" : "gui.ifn.sequence.upgrade"));
            String state = !menu.ready ? "offline" : menu.lightningDue > 0 ? (menu.finalPulse ? "final" : "step")
                    : menu.available > 0 ? "product" : "listening";
            setTextContent("state", Component.translatable("gui.ifn.sequence." + state,
                    menu.lightningDue > 0 ? menu.lightningDue : menu.available));
            setTextContent("progress", Component.literal(menu.faceCount + " · I/O"));
        } else {
            String setup = kind.logical() ? "gui.ifn.sequence.incomplete" : "gui.ifn.sequence.configure";
            setTextContent("state", menu.ready ? Component.translatable("gui.ifn.sequence.online", menu.faceCount, menu.energy)
                    : Component.translatable(setup, menu.faceCount));
            setTextContent("progress", menu.ready && menu.delay > 0
                    ? Component.translatable("gui.ifn.sequence.progress", menu.delay) : Component.empty());
        }
        for (int i = 0; i < faces.length; i++) {
            if (faces[i] == null) continue;
            int face = (menu.mapping >>> (3 * i)) & 7;
            faces[i].active = menu.canConfigure;
            faces[i].setMessage(Component.translatable("gui.ifn.sequence.side." + i).append(" " + SYMBOLS[face]));
        }
    }
}
