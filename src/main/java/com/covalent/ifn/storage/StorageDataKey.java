package com.covalent.ifn.storage;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.registry.IfnKeyTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

public final class StorageDataKey extends AEKey {

    public static final StorageDataKey INSTANCE = new StorageDataKey();

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "storage_data");

    private StorageDataKey() {
    }

    @Override
    public AEKeyType getType() {
        return IfnKeyTypes.STORAGE_DATA.get();
    }

    @Override
    public AEKey dropSecondary() {
        return this;
    }

    @Override
    public CompoundTag toTag(HolderLookup.Provider registries) {
        return new CompoundTag();
    }

    @Override
    public Object getPrimaryKey() {
        return this;
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public void writeToPacket(RegistryFriendlyByteBuf buffer) {
    }

    @Override
    protected Component computeDisplayName() {
        return Component.translatable("ifn.key.storage_data");
    }

    @Override
    public void addDrops(long amount, List<ItemStack> drops, Level level, BlockPos pos) {
    }

    @Override
    public boolean hasComponents() {
        return false;
    }
}
