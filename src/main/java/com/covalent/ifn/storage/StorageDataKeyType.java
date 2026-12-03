package com.covalent.ifn.storage;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import com.covalent.ifn.IfnMod;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public final class StorageDataKeyType extends AEKeyType {

    public StorageDataKeyType() {
        super(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "storage_data"),
                StorageDataKey.class,
                Component.translatable("ifn.key.storage_data"));
    }

    @Override
    public MapCodec<? extends AEKey> codec() {
        return MapCodec.unit(StorageDataKey.INSTANCE);
    }

    @Override
    public @Nullable AEKey readFromPacket(RegistryFriendlyByteBuf buffer) {
        return StorageDataKey.INSTANCE;
    }

    @Override
    public String getUnitSymbol() {
        return "B";
    }
}
