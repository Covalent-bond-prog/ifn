package com.covalent.ifn.sequence;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class LightningPower {
    static final int COLLAPSE_FACTOR = 20;
    private static final ResourceLocation MATRIX = ResourceLocation.parse("ae2lt:lightning_collapse_matrix");
    private static final Keys KEYS = resolve();

    private record Keys(AEKey high, AEKey extreme) {}

    private static Keys resolve() {
        try {
            var api = Class.forName("com.moakiee.ae2lt.api.lightning.LightningApi");
            var tier = Class.forName("com.moakiee.ae2lt.api.lightning.LightningTier");
            var key = api.getMethod("keyOf", tier);
            return new Keys((AEKey) key.invoke(null, tier.getField("HIGH_VOLTAGE").get(null)),
                    (AEKey) key.invoke(null, tier.getField("EXTREME_HIGH_VOLTAGE").get(null)));
        } catch (ReflectiveOperationException | LinkageError | ClassCastException unavailable) {
            com.mojang.logging.LogUtils.getLogger().error("AE2LT lightning keys unavailable. Assembly paused.", unavailable);
            return null;
        }
    }

    static boolean collapse(ItemStack stack) {
        return !stack.isEmpty() && MATRIX.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static boolean online(SequenceMachine machine) {
        return KEYS != null && machine.getMainNode().isActive() && machine.getMainNode().getGrid() != null;
    }

    static int draw(SequenceMachine machine, int required) {
        var key = machine.collapsed() ? KEYS.extreme() : KEYS.high();
        var storage = machine.getMainNode().getGrid().getStorageService().getInventory();
        var source = IActionSource.ofMachine(machine);
        if (storage.extract(key, required, Actionable.SIMULATE, source) < required) return 0;
        return (int)storage.extract(key, required, Actionable.MODULATE, source);
    }

    private LightningPower() {}
}
