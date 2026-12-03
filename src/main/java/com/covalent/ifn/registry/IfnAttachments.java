package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.net.DeviceAddress;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class IfnAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, IfnMod.MODID);

    public static final Supplier<AttachmentType<DeviceAddress>> DEVICE_ADDRESS =
            ATTACHMENTS.register("device_address", () -> AttachmentType
                    .builder(() -> DeviceAddress.NONE)
                    .serialize(DeviceAddress.CODEC)
                    .build());

    public static final Supplier<AttachmentType<DeviceAddress>> FACTORY_LAN_ADDRESS =
            ATTACHMENTS.register("factory_lan_address", () -> AttachmentType.builder(() -> DeviceAddress.NONE)
                    .serialize(DeviceAddress.CODEC).build());

    public static final Supplier<AttachmentType<java.util.UUID>> LOOM_NETWORK_ANCHOR =
            ATTACHMENTS.register("loom_network_anchor", () -> AttachmentType.builder(java.util.UUID::randomUUID)
                    .serialize(net.minecraft.core.UUIDUtil.CODEC).build());

    public static final Supplier<AttachmentType<BlockPos>> FACTORY_CONTROLLER =
            ATTACHMENTS.register("factory_controller", () -> AttachmentType
                    .builder(() -> BlockPos.ZERO)
                    .serialize(BlockPos.CODEC)
                    .build());

    public static final Supplier<AttachmentType<BlockPos>> POOL_CONTROLLER_POS =
            ATTACHMENTS.register("pool_controller_pos", () -> AttachmentType
                    .builder(() -> BlockPos.ZERO)
                    .serialize(BlockPos.CODEC)
                    .build());

    private IfnAttachments() {
    }
}
