package com.covalent.ifn.workshop;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class RackSwitchItem extends Item {
    public static final int UNITS = 2;

    public enum Model {
        P1200(8, 2, 24), P1500(16, 4, 48), P1900(24, 4, 128),
        H600(6, 6, 240), H900P(12, 8, 480);

        public final int copperPorts;
        public final int opticalPorts;
        public final int switchingGbps;

        Model(int copper, int optical, int gbps) {
            copperPorts = copper;
            opticalPorts = optical;
            switchingGbps = gbps;
        }
        public String id() { return "rack_switch_" + name().toLowerCase(Locale.ROOT); }
    }

    private final Model model;
    public RackSwitchItem(Model model) {
        super(new Properties().stacksTo(16));
        this.model = model;
    }
    public Model model() { return model; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.ifn.rack_switch.ports", UNITS, model.copperPorts).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.ifn.rack_switch.reserved", model.opticalPorts, model.switchingGbps)
                .withStyle(ChatFormatting.GRAY));
    }
}
