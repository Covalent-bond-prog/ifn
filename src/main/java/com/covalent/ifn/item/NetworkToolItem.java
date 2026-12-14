package com.covalent.ifn.item;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.client.ClientUi;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.extensions.IItemExtension;

public class NetworkToolItem extends Item implements IItemExtension {
    private static final String PENDING = "ifn_pending_ip";
    private static final String AUTHORITY = "ifn_authority";

    public NetworkToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() == null || !context.getPlayer().isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof RootControllerUnitBlockEntity
                    || level.getBlockEntity(pos) instanceof DhcpBlockEntity dhcp && dhcp.isFactoryModule()) {
                ClientUi.openNetworkTool(pos, readPending(stack));
            }
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }

        BlockEntity target = level.getBlockEntity(pos);
        if (target instanceof AddressAuthority || target instanceof DhcpBlockEntity dhcp && dhcp.isFactoryModule()) {
            writeAuthority(stack, pos);
            player.sendSystemMessage(Component.literal("[IFN] 分配目标改为 " + pos.toShortString())
                    .withStyle(ChatFormatting.AQUA));
            return InteractionResult.SUCCESS;
        }
        return assign(level, pos, stack, player);
    }

    private InteractionResult assign(Level level, BlockPos pos, ItemStack stack, ServerPlayer player) {
        String pending = readPending(stack);
        if (pending == null) {
            player.sendSystemMessage(Component.literal("[IFN] 先蹲下右键根服务器，填一个地址")
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        BlockEntity target = level.getBlockEntity(pos);
        if (target == null) {
            return InteractionResult.FAIL;
        }
        var bus = FactoryBus.atDevice(level, pos);
        if (bus != null && bus.memberAt(pos) != null) {
            return assignFactory(level, bus, bus.memberAt(pos), pending, player);
        }
        var node = com.covalent.ifn.net.NetInfoBuilder.nodeOf(target, -2);
        if (node == null || !ChannelGate.addressEndpoint(node)
                || target instanceof appeng.blockentity.networking.ControllerBlockEntity
                || target instanceof com.covalent.ifn.sequence.SequenceMachine sequence && !sequence.needsFactoryAddress()
                || !(target instanceof com.covalent.ifn.block.FactoryRouterBlockEntity)
                        && com.covalent.ifn.pool.PoolIp.sharesPoolAddress(target)) {
            player.sendSystemMessage(Component.translatable("message.ifn.shared_endpoint"));
            return InteractionResult.FAIL;
        }
        IGrid grid = node.getGrid();
        if (grid != null && target instanceof com.covalent.ifn.block.FactoryRouterBlockEntity) {
            for (var connector : grid.getMachines(com.covalent.ifn.pool.PoolConnectorBlockEntity.class)) {
                if (connector.subnet() == grid && connector.admits(node)) {
                    grid = connector.getMainNode().getGrid();
                    break;
                }
            }
        }
        if (grid == null || !ChannelGate.addressingEnabled(grid)) {
            player.sendSystemMessage(Component.literal("[IFN] 这台设备没接在能发地址的网络上")
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        target = NetworkIdentity.owner(target, node);
        if ("dhcp".equals(pending)) {
            for (var server : grid.getMachines(com.covalent.ifn.block.DhcpBlockEntity.class)) {
                if (server != target && server.requestAddress(target)) {
                    player.sendSystemMessage(Component.literal("[IFN] DHCP → " + target.getData(IfnAttachments.DEVICE_ADDRESS).ipText()));
                    return InteractionResult.SUCCESS;
                }
            }
            player.sendSystemMessage(Component.translatable("message.ifn.no_dhcp"));
            return InteractionResult.FAIL;
        }
        int ip;
        try {
            ip = DeviceAddress.parse(pending);
        } catch (IllegalArgumentException e) {
            player.sendSystemMessage(Component.literal("[IFN] " + e.getMessage()).withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        AddressAuthority authority = resolveAuthority(level, stack, grid);
        if (authority == null) {
            player.sendSystemMessage(Component.literal("[IFN] 这个网络里没有能发地址的设备")
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        if (!DeviceAddress.sameSubnet(ip, authority.subnet(), authority.prefixLength())) {
            player.sendSystemMessage(Component.literal("[IFN] 这个网络的地址段是 "
                            + DeviceAddress.text(authority.subnet()) + "/" + authority.prefixLength()
                            + "，地址不在里面").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        if (!new com.covalent.ifn.net.Ipv4Subnet(authority.subnet(),authority.prefixLength()).assignable(ip)) {
            player.sendSystemMessage(Component.literal("[IFN] 网络地址、广播地址和网关不能分给设备"));
            return InteractionResult.FAIL;
        }
        long mac = com.covalent.ifn.net.NetworkIdentity.mac(target);
        if (DhcpBlockEntity.networkBlocksManual(grid, ip, mac)) {
            player.sendSystemMessage(Component.translatable("message.ifn.dhcp_managed", DeviceAddress.text(ip)).withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        if (!authority.lease(mac, ip)) {
            if (authority.leases().isConflicted(ip)) com.covalent.ifn.IfnAdvancement.IP_CONFLICT.award(player);
            grid.getPathingService().repath();
            player.sendSystemMessage(Component.literal("[IFN] 地址 " + DeviceAddress.text(ip)
                            + " 已被占用，或这一段的地址已经发满").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        DeviceAddress assigned = new DeviceAddress(ip, authority.prefixLength(), authority.gatewayOf(ip), mac);
        for (var other : ChannelGate.authorities(grid)) {
            if (other != authority && other.leases().ipOf(mac) != null) other.release(mac);
        }
        target.setData(IfnAttachments.DHCP_LEASE, false);
        target.setData(IfnAttachments.DEVICE_ADDRESS, assigned);
        target.setChanged();
        if (authority.leases().isConflicted(ip)) {
            com.covalent.ifn.IfnAdvancement.IP_CONFLICT.award(player);
            player.sendSystemMessage(Component.translatable("message.ifn.ip_conflict", assigned.ipText()).withStyle(ChatFormatting.RED));
        }
        grid.getPathingService().repath();

        player.sendSystemMessage(Component.literal("[IFN] " + assigned.ipText()
                + "  mac " + assigned.macText()
                + "  由" + authority.displayName() + "分配").withStyle(ChatFormatting.GREEN));
        return InteractionResult.SUCCESS;
    }

    private static AddressAuthority resolveAuthority(Level level, ItemStack stack, IGrid grid) {
        BlockPos stored = readAuthority(stack);
        if (stored != null && level.getBlockEntity(stored) instanceof AddressAuthority authority
                && inGrid(grid, stored)) {
            return authority;
        }
        return RootServerDetector.findRoot(grid);
    }

    private static boolean inGrid(IGrid grid, BlockPos pos) {
        for (IGridNode node : grid.getNodes()) {
            BlockEntity be = ChannelGate.blockEntityOf(node.getOwner());
            if (be != null && be.getBlockPos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private static InteractionResult assignFactory(Level level, FactoryBus bus, FactoryBus.Member member,
                                                   String pending, ServerPlayer player) {
        if (member.role() != FactoryBus.Role.DEVICE || !member.needsAddress()) {
            player.sendSystemMessage(Component.translatable("message.ifn.shared_endpoint"));
            return InteractionResult.FAIL;
        }
        var device = level.getBlockEntity(member.pos());
        for (var unit : bus.members()) {
            if (unit.role() != FactoryBus.Role.DHCP || device == null
                    || !(level.getBlockEntity(unit.pos()) instanceof DhcpBlockEntity server)) continue;
            long mac = NetworkIdentity.factoryMac(device);
            if ("dhcp".equals(pending)) {
                if (!server.requestFactoryAddress(device, bus)) break;
            } else {
                int ip;
                try {
                    ip = DeviceAddress.parse(pending);
                } catch (IllegalArgumentException e) {
                    player.sendSystemMessage(Component.literal(e.getMessage()));
                    return InteractionResult.FAIL;
                }
                if (ip < FactoryNumbers.POOL_START || ip > FactoryNumbers.POOL_END) {
                    player.sendSystemMessage(Component.translatable("message.ifn.factory_ip_range"));
                    return InteractionResult.FAIL;
                }
                if (server.blocksManual(ip, mac)) {
                    player.sendSystemMessage(Component.translatable("message.ifn.dhcp_managed", pending));
                    return InteractionResult.FAIL;
                }
                device.setData(IfnAttachments.FACTORY_STATIC_IP, ip);
                device.setData(IfnAttachments.FACTORY_LAN_ADDRESS, new DeviceAddress(ip,
                        FactoryNumbers.PREFIX, FactoryNumbers.ADDRESS_CONTROLLER, mac));
                device.setChanged();
            }
            var panel = com.covalent.ifn.factory.FactoryMultiblock.masterPanel(level, unit.pos());
            if (panel != null) panel.invalidateBus();
            player.sendSystemMessage(Component.literal("[IFN] " + device.getData(IfnAttachments.FACTORY_LAN_ADDRESS).ipText()
                    + "   MAC " + DeviceAddress.macText(mac)));
            return InteractionResult.SUCCESS;
        }
        player.sendSystemMessage(Component.translatable("message.ifn.no_dhcp"));
        return InteractionResult.FAIL;
    }

    public static void writePending(ItemStack stack, String text) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(PENDING, text));
    }

    public static String readPending(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(PENDING) ? tag.getString(PENDING) : null;
    }

    public static void writeAuthority(ItemStack stack, BlockPos pos) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putLong(AUTHORITY, pos.asLong()));
    }

    public static BlockPos readAuthority(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.contains(AUTHORITY) ? BlockPos.of(tag.getLong(AUTHORITY)) : null;
    }
}
