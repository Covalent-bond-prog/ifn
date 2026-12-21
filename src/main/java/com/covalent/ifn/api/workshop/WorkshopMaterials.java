package com.covalent.ifn.api.workshop;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

public final class WorkshopMaterials {
    public record Wall(ResourceLocation id) { public Wall { Objects.requireNonNull(id); } }
    public record Floor(ResourceLocation id) { public Floor { Objects.requireNonNull(id); } }
    public static final Floor STANDARD = new Floor(ResourceLocation.parse("ifn:standard"));
    public static final Wall SHIELDED = wall("shielded");
    public static final Wall SOUNDPROOF = wall("soundproof");
    public static final Wall REINFORCED = wall("reinforced");
    public static final Wall CLEANROOM = wall("cleanroom");
    public static final Wall PRESSURE = wall("pressure");
    public static final Wall SEALED_PRESSURE = wall("sealed_pressure");
    public static final Wall HEATPROOF = wall("heatproof");
    private static Wall wall(String name) { return new Wall(ResourceLocation.fromNamespaceAndPath("ifn",name)); }
    private WorkshopMaterials() {}
}
