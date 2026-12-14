package com.covalent.ifn.mixin;

import com.covalent.ifn.net.ReservedDeviceBreak;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "mekanism.common.item.block.ItemBlockCardboardBox", remap = false)
abstract class CardboardBoxMacMixin {
    @ModifyArg(method = "canReplace", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/bus/api/IEventBus;post(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;"),
            index = 0, require = 0)
    private static Event ifn$packing(Event event) {
        if (event instanceof BlockEvent.BreakEvent test && !test.getLevel().isClientSide())
            ReservedDeviceBreak.packing(test);
        return event;
    }
}
