package com.covalent.ifn;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class IfnConfig {
    public static final ModConfigSpec CLIENT_SPEC;
    public static final ModConfigSpec.BooleanValue DEBUG_TOOLTIPS;
    public static final ModConfigSpec.EnumValue<GogglesCorner> GOGGLES_CORNER;

    public enum GogglesCorner {
        TOP_LEFT(false, false, false),
        TOP_RIGHT(true, false, false),
        BOTTOM_LEFT(false, true, false),
        BOTTOM_RIGHT(true, true, false),
        RIGHT_CENTER(true, false, true);

        private final boolean right;
        private final boolean bottom;
        private final boolean center;

        GogglesCorner(boolean right, boolean bottom, boolean center) {
            this.right = right;
            this.bottom = bottom;
            this.center = center;
        }

        public boolean isRight() {
            return right;
        }

        public boolean isBottom() {
            return bottom;
        }

        public boolean isCenter() {
            return center;
        }
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        DEBUG_TOOLTIPS = builder
                .comment("在 Jade 提示里显示频道需求与准入结论（调试用）",
                        "Show channel requirement and admission verdict in Jade tooltips (debug)")
                .define("debugTooltips", false);
        GOGGLES_CORNER = builder
                .comment("网络工程师眼镜面板的位置：TOP_LEFT / TOP_RIGHT / BOTTOM_LEFT / BOTTOM_RIGHT / RIGHT_CENTER",
                        "默认 RIGHT_CENTER（右侧居中），不挡 Jade 的方块提示",
                        "Where the network goggles panel docks")
                .defineEnum("gogglesPanelCorner", GogglesCorner.RIGHT_CENTER);
        CLIENT_SPEC = builder.build();
    }

    public static boolean debugTooltips() {
        try {
            return DEBUG_TOOLTIPS.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public static GogglesCorner gogglesCorner() {
        try {
            return GOGGLES_CORNER.get();
        } catch (IllegalStateException e) {
            return GogglesCorner.RIGHT_CENTER;
        }
    }

    private IfnConfig() {
    }
}
