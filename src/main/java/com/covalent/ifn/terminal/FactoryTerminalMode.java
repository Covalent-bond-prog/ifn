package com.covalent.ifn.terminal;

import net.minecraft.network.chat.Component;

public enum FactoryTerminalMode {
    LOOM_SHELL("ifn.terminal.mode.loomshell"),
    STORAGE("ifn.terminal.mode.storage"),
    CRAFTING("ifn.terminal.mode.crafting"),
    PATTERN_ENCODING("ifn.terminal.mode.pattern"),
    PATTERN_ACCESS("ifn.terminal.mode.pattern_access");

    private final String translationKey;

    FactoryTerminalMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public Component displayName() {
        return Component.translatable(this.translationKey);
    }

    public FactoryTerminalMode next() {
        FactoryTerminalMode[] all = values();
        return all[(this.ordinal() + 1) % all.length];
    }

    public static FactoryTerminalMode byIndex(int index) {
        FactoryTerminalMode[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
