package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class IfnSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, IfnMod.MODID);
    public static final Supplier<SoundEvent> QUACK = SOUNDS.register("rubber_duck.quack",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "rubber_duck.quack")));

    private IfnSounds() {}
}
