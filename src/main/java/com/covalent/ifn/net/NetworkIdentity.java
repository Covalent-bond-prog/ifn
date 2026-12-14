package com.covalent.ifn.net;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridMultiblock;
import appeng.api.networking.IGridNode;
import appeng.blockentity.networking.ControllerBlockEntity;
import appeng.me.cluster.IAEMultiBlock;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.world.level.block.entity.BlockEntity;

@net.neoforged.fml.common.EventBusSubscriber(modid = "ifn")
public final class NetworkIdentity {
    private NetworkIdentity() {}

    public static BlockEntity owner(BlockEntity be, IGridNode node) {
        if (node == null || be == null || node.getGrid() == null) return be;
        if (be instanceof ControllerBlockEntity) {
            var root = RootServerDetector.findRoot(node.getGrid());
            if (root != null) return root;
            BlockEntity first = be;
            for (var part : node.getGrid().getMachines(ControllerBlockEntity.class))
                if (part.getBlockPos().compareTo(first.getBlockPos()) < 0) first = part;
            return first;
        }
        var group = node.getService(IGridMultiblock.class);
        boolean shared = node.hasFlag(GridFlags.MULTIBLOCK) && group != null;
        if (be instanceof IAEMultiBlock<?> member && member.getCluster() != null
                && !member.getCluster().isDestroyed()) {
            var cluster = member.getCluster();
            if (cluster instanceof appeng.me.cluster.implementations.QuantumCluster bridge && bridge.getCenter() != null)
                return bridge.getCenter();
            if (shared && cluster instanceof CraftingCPUCluster cpu && cpu.getNode() != null)
                return ChannelGate.blockEntityOf(cpu.getNode().getOwner());
            if (!shared && !node.hasFlag(GridFlags.REQUIRE_CHANNEL)) {
                BlockEntity first = be;
                var parts = cluster.getBlockEntities();
                while (parts.hasNext()) {
                    var candidate = parts.next();
                    if (candidate.getBlockPos().compareTo(first.getBlockPos()) < 0) first = candidate;
                    if (candidate instanceof appeng.me.helpers.IGridConnectedBlockEntity connected) {
                        var endpoint = connected.getMainNode().getNode();
                        if (endpoint != null && endpoint.hasFlag(GridFlags.REQUIRE_CHANNEL)) return candidate;
                    }
                }
                return first;
            }
        }
        if (!shared) return be;
        BlockEntity first = be;
        var members = group.getMultiblockNodes();
        while (members.hasNext()) {
            var next = members.next();
            if (next == null) continue;
            var part = ChannelGate.blockEntityOf(next.getOwner());
            if (part != null && part.getBlockPos().compareTo(first.getBlockPos()) < 0) first = part;
        }
        return first;
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void copyFactoryMac(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        var level = event.getLevel();
        var card = event.getItemStack();
        if (level.isClientSide || !event.getEntity().isShiftKeyDown()
                || !(card.getItem() instanceof appeng.api.implementations.items.IMemoryCard memoryCard)) return;
        var be = level.getBlockEntity(event.getPos());
        if (be == null || be instanceof appeng.blockentity.AEBaseBlockEntity || be instanceof appeng.api.parts.IPartHost) return;
        var bus = be.getBlockState().hasProperty(com.covalent.ifn.factory.FactoryPartBlock.FORMED)
                ? com.covalent.ifn.factory.FactoryBus.of(level, event.getPos())
                : com.covalent.ifn.factory.FactoryBus.atDevice(level, event.getPos());
        if (bus == null || bus.memberAt(event.getPos()) == null) return;
        appeng.items.tools.MemoryCardItem.clearCard(card);
        card.set(IfnAttachments.CARD_MAC.get(), factoryMac(owner(be)));
        card.set(appeng.api.ids.AEComponents.EXPORTED_SETTINGS_SOURCE, be.getBlockState().getBlock().getName());
        memoryCard.notifyUser(event.getEntity(), appeng.api.implementations.items.MemoryCardMessages.SETTINGS_SAVED);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    public static long existing(BlockEntity be) {
        if (be.hasData(IfnAttachments.PHYSICAL_MAC) && be.getData(IfnAttachments.PHYSICAL_MAC) != 0) return be.getData(IfnAttachments.PHYSICAL_MAC);
        if (be.hasData(IfnAttachments.DEVICE_ADDRESS) && be.getData(IfnAttachments.DEVICE_ADDRESS).present())
            return be.getData(IfnAttachments.DEVICE_ADDRESS).mac();
        return be.hasData(IfnAttachments.FACTORY_LAN_ADDRESS) ? be.getData(IfnAttachments.FACTORY_LAN_ADDRESS).mac() : 0;
    }

    public static long mac(BlockEntity be) {
        if (be.hasData(IfnAttachments.PHYSICAL_MAC)) {
            long saved = be.getData(IfnAttachments.PHYSICAL_MAC);
            if (saved != 0) return saved;
        }
        long mac = existing(be);
        if (mac == 0) mac = DeviceAddress.randomMac();
        be.setData(IfnAttachments.PHYSICAL_MAC, mac);
        be.setChanged();
        return mac;
    }

    public static long factoryMac(BlockEntity be) {
        if (be.hasData(IfnAttachments.FACTORY_LAN_ADDRESS)) {
            var address = be.getData(IfnAttachments.FACTORY_LAN_ADDRESS);
            if (address.present()) return address.mac();
        }
        return mac(be);
    }

    public static BlockEntity owner(BlockEntity be) {
        return owner(be, NetInfoBuilder.nodeOf(be, -2));
    }
}
