package com.covalent.ifn.net;

import com.covalent.ifn.Wrench;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;

@EventBusSubscriber(modid = "ifn")
public final class ReservedDeviceBreak {
    private record Gesture(ServerLevel level, BlockPos pos, long expires) {}
    private record Removal(ServerLevel level, BlockEntity device, long mac, List<AddressAuthority> authorities, Map<Long, List<DhcpBlockEntity>> reservations) {}
    private static final Map<ServerPlayer, Gesture> gestures = new WeakHashMap<>();
    private static final List<Removal> pending = new ArrayList<>();
    private static final Set<BlockEvent.BreakEvent> packing = Collections.newSetFromMap(new WeakHashMap<>());

    public static void packing(BlockEvent.BreakEvent event) {
        packing.add(event);
    }

    public static void gesture(ServerPlayer player, ConfirmMacBreak packet) {
        if (packet.held() && player.canInteractWithBlock(packet.pos(), 1)) {
            gestures.put(player, new Gesture(player.serverLevel(), packet.pos(), player.level().getGameTime() + 12));
        } else gestures.remove(player);
    }

    @SubscribeEvent public static void wrenchHarvest(net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck event) {
        if (event.canHarvest() || !Wrench.is(event.getEntity().getMainHandItem())) return;
        var be = event.getLevel().getBlockEntity(event.getPos());
        if (be != null && NetworkIdentity.existing(be) != 0) event.setCanHarvest(true);
    }

    @SubscribeEvent public static void breaking(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || packing.remove(event)) return;
        var level = player.serverLevel();
        var device = level.getBlockEntity(event.getPos());
        if (device == null) return;
        long mac = NetworkIdentity.existing(device);
        if (mac == 0) return;
        var index = ReservationIndex.of(level);
        var reservations = new HashMap<Long, List<DhcpBlockEntity>>();
        reservations.put(mac, index.servers(level, mac));
        if (device.hasData(IfnAttachments.FACTORY_LAN_ADDRESS)) {
            long lan = device.getData(IfnAttachments.FACTORY_LAN_ADDRESS).mac();
            if (lan != 0 && lan != mac) reservations.put(lan, index.servers(level, lan));
        }
        reservations.values().removeIf(List::isEmpty);
        boolean wrench = !player.isCreative() && Wrench.is(player.getMainHandItem())
                && event.getState().canHarvestBlock(level, event.getPos(), player);
        if (!reservations.isEmpty() && !wrench) {
            var gesture = gestures.remove(player);
            if (gesture == null || gesture.level != level || !gesture.pos.equals(event.getPos())
                    || gesture.expires < level.getGameTime()) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.translatable("message.ifn.reserved_break"));
                return;
            }
        }
        var node = NetInfoBuilder.nodeOf(device, -2);
        var grid = node == null ? null : node.getGrid();
        var authorities = grid == null ? List.<AddressAuthority>of() : com.covalent.ifn.factory.ChannelGate.authorities(grid);
        pending.add(new Removal(level, device, mac, authorities, wrench ? Map.of() : reservations));
    }

    @SubscribeEvent public static void finished(ServerTickEvent.Post event) {
        pending.removeIf(removal -> {
            if (removal.level.getServer() != event.getServer()) return false;
            if (removal.level.getBlockEntity(removal.device.getBlockPos()) != removal.device) {
                for (var authority : removal.authorities)
                    if (authority.leases().ipOf(removal.mac) != null) authority.release(removal.mac);
                removal.reservations.forEach((mac, servers) -> servers.forEach(server -> server.forgetReservation(mac)));
            }
            return true;
        });
    }
}
