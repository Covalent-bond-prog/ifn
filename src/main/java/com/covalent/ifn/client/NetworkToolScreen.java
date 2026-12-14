package com.covalent.ifn.client;

import appeng.client.gui.Icon;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AE2Button;

import appeng.client.gui.widgets.IconButton;
import appeng.items.tools.GuideItem;
import com.covalent.ifn.net.SetIpPayload;
import guideme.GuidesCommon;
import guideme.PageAnchor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class NetworkToolScreen extends Screen {
    private static final int W = 195;
    private static final int H = 110;
    private static final ResourceLocation HELP_PAGE =
            ResourceLocation.fromNamespaceAndPath("ifn", "network/tool.md");

    private final BlockPos target;
    private final String initialAddress;
    private ScreenStyle style;
    private Ipv4Field field;
    private int left;
    private int top;

    public NetworkToolScreen(BlockPos target, String initialAddress) {
        super(Component.translatable("item.ifn.network_tool"));
        this.target = target;
        this.initialAddress = initialAddress == null || initialAddress.equals("dhcp") ? "" : initialAddress;
    }

    @Override
    protected void init() {
        style = AeUi.style("screens/tool.json");
        left = (this.width - W) / 2;
        top = (this.height - H) / 2;

        String draft = field == null ? initialAddress : field.getValue();
        var done = new AE2Button(left + 143, top + H - 27, 44, 18,
                Component.translatable("gui.done"), button -> {
                    if (field.complete()) {
                        PacketDistributor.sendToServer(new SetIpPayload(target, field.getValue()));
                        onClose();
                    }
                });
        field = addRenderableWidget(new Ipv4Field(style, font, left + 8, top + 56, W - 16,
                Component.translatable("gui.ifn.net_tool.address"), draft, s -> done.active = field.complete()));
        done.active = field.complete();
        addRenderableWidget(done);
        addRenderableWidget(new AE2Button(left + 8, top + H - 27, 118, 18,
                Component.translatable("gui.ifn.net_tool.dhcp"), b -> {
            PacketDistributor.sendToServer(new SetIpPayload(target, "dhcp"));
            onClose();
        }));
        setInitialFocus(field);

        this.addRenderableWidget(new HelpButton(left - 15, top + 3));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        AeUi.drawTooltips(this, graphics, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderTransparentBackground(graphics);
        AeUi.drawVerticalBar(graphics, left - 17, top + 1, 21, 24);
        AeUi.drawWindow(graphics, style, left, top);

        int color = this.style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();
        int muted = this.style.getColor(PaletteColor.MUTED_TEXT_COLOR).toARGB();
        graphics.drawString(this.font, this.title, left + 6, top + 6, color, false);
        graphics.drawString(this.font, Component.translatable("gui.ifn.net_tool.target", this.target.toShortString()), left + 8, top + 24, muted, false);
        graphics.drawString(this.font, Component.translatable("gui.ifn.net_tool.address"), left + 8, top + 44, color, false);

    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static final class HelpButton extends IconButton {
        private HelpButton(int x, int y) {
            super((Button.OnPress) button -> GuidesCommon.openGuide(
                    Minecraft.getInstance().player, GuideItem.GUIDE_ID, PageAnchor.page(HELP_PAGE)));
            this.setX(x);
            this.setY(y);
            this.width = 16;
            this.height = 16;
        }

        @Override
        protected Icon getIcon() {
            return Icon.HELP;
        }

        @Override
        public List<Component> getTooltipMessage() {
            return List.of(Component.translatable("gui.ifn.net_tool.help"));
        }
    }
}
