package com.covalent.ifn.api.mpm;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.neoforged.bus.api.Event;

public final class RegisterMpmPackagesEvent extends Event {
    private final List<MpmPackage> packages = new ArrayList<>();

    private final java.util.Set<net.minecraft.resources.ResourceLocation> endpoints = new java.util.HashSet<>();
    public void device(net.minecraft.resources.ResourceLocation blockId) { endpoints.add(Objects.requireNonNull(blockId)); }
    public java.util.Set<net.minecraft.resources.ResourceLocation> devices() { return java.util.Set.copyOf(endpoints); }

    public void register(MpmPackage extension) {
        packages.add(Objects.requireNonNull(extension));
    }

    public List<MpmPackage> packages() {
        return List.copyOf(packages);
    }
}
