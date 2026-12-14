package com.covalent.ifn.registry;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.item.LinkStormDamage;
import com.covalent.ifn.net.DeviceAddress;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class IfnAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, IfnMod.MODID);

    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(
            net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, IfnMod.MODID);
    public static final Supplier<net.minecraft.core.component.DataComponentType<Long>> CARD_MAC =
            COMPONENTS.registerComponentType("mac", b -> b.persistent(com.mojang.serialization.Codec.LONG)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG));

    public static final Supplier<AttachmentType<LinkStormDamage.Owner>> STORM_OWNER =
            ATTACHMENTS.register("storm_owner", () -> AttachmentType.builder(() -> LinkStormDamage.Owner.UNKNOWN)
                    .serialize(LinkStormDamage.Owner.CODEC).build());

    public static final Supplier<AttachmentType<Integer>> STORM_ENCHANTMENT =
            ATTACHMENTS.register("storm_enchantment", () -> AttachmentType.builder(() -> 0)
                    .serialize(com.mojang.serialization.Codec.INT)
                    .sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    public static final Supplier<AttachmentType<Boolean>> WIRELESS =
            ATTACHMENTS.register("wireless", () -> AttachmentType.builder(() -> false)
                    .serialize(com.mojang.serialization.Codec.BOOL).build());

    public static final Supplier<AttachmentType<Boolean>> DHCP_LEASE =
            ATTACHMENTS.register("dhcp_lease", () -> AttachmentType.builder(() -> false)
                    .serialize(com.mojang.serialization.Codec.BOOL).build());
    public static final Supplier<AttachmentType<Integer>> FACTORY_STATIC_IP =
            ATTACHMENTS.register("factory_static_ip", () -> AttachmentType.builder(() -> 0)
                    .serialize(com.mojang.serialization.Codec.INT).build());

    public static final Supplier<AttachmentType<Long>> PHYSICAL_MAC =
            ATTACHMENTS.register("physical_mac", () -> AttachmentType.builder(() -> 0L)
                    .serialize(com.mojang.serialization.Codec.LONG).build());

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
