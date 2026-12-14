package com.covalent.ifn.item;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.client.ClientUi;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryNumbers;
import com.covalent.ifn.net.NetworkIdentity;
import com.covalent.ifn.net.NetInfoBuilder;
import com.covalent.ifn.factory.ChannelGate;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.extensions.IItemExtension;

import java.util.LinkedHashSet;
import java.util.List;

public class NetworkToolItem extends Item implements IItemExtension {
    public enum Mode {
        IP("ip"), WRENCH("wrench"), MAC("mac");

        private final String id;

        Mode(String id) {
            this.id = id;
        }

        public Component label() {
            return Component.translatable("tooltip.ifn.tool.mode",
                    Component.translatable("tooltip.ifn.tool." + id)).withStyle(ChatFormatting.AQUA);
        }
    }

    private static final String MODE = "ifn_tool_mode";
    private static final String PENDING = "ifn_pending_ip";
    private static final String AUTHORITY = "ifn_authority";

    public NetworkToolItem(Properties properties) {
        super(properties);
    }

    public static Mode mode(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Mode.IP;
        String id = data.copyTag().getString(MODE);
        for (Mode mode : Mode.values()) {
            if (mode.id.equals(id)) return mode;
        }
        return Mode.IP;
    }

    public static Mode cycle(ItemStack stack, boolean forward) {
        Mode[] modes = Mode.values();
        Mode next = modes[Math.floorMod(mode(stack).ordinal() + (forward ? 1 : -1), modes.length)];
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(MODE, next.id));
        return next;
    }

    public static List<String> savedMacs(Inventory inventory) {
        var addresses = new LinkedHashSet<String>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof NetworkToolItem)) continue;
            long mac = stack.getOrDefault(IfnAttachments.CARD_MAC.get(), 0L);
            if (mac != 0) addresses.add(DeviceAddress.macText(mac));
        }
        return List.copyOf(addresses);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Mode mode = mode(stack);
        lines.add(mode.label());
        String pending = readPending(stack);
        if (pending != null && !pending.isBlank()) {
            lines.add(Component.translatable("tooltip.ifn.tool.address", "dhcp".equals(pending) ? "DHCP" : pending)
                    .withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("tooltip.ifn.tool." + mode.id + ".hint").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.ifn.tool.switch").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Mode mode = mode(stack);
        if (mode == Mode.WRENCH || context.getPlayer() == null || !context.getPlayer().isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (mode == Mode.MAC) {
            if (!level.isClientSide) {
                long mac = NetInfoBuilder.targetMac(level, pos, context.getClickLocation());
                if (mac == 0) {
                    context.getPlayer().displayClientMessage(Component.translatable("message.ifn.tool.no_mac"), true);
                } else {
                    stack.set(IfnAttachments.CARD_MAC.get(), mac);
                    context.getPlayer().displayClientMessage(Component.translatable("message.ifn.tool.saved_mac",
                            DeviceAddress.macText(mac)).withStyle(ChatFormatting.GREEN), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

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
        if (target instanceof RootControllerUnitBlockEntity || target instanceof DhcpBlockEntity dhcp && dhcp.isFactoryModule()) {
            writeAuthority(stack, pos);
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.ifn_address_authority_set_to") + pos.toShortString())
                    .withStyle(ChatFormatting.AQUA));
            return InteractionResult.SUCCESS;
        }
        return assign(level, pos, stack, player);
    }

    private InteractionResult assign(Level level, BlockPos pos, ItemStack stack, ServerPlayer player) {
        String pending = readPending(stack);
        if (pending == null) {
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.configure_root"))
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
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.connect_first"))
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        target = NetworkIdentity.owner(target, node);
        if ("dhcp".equals(pending)) {
            for (var server : com.covalent.ifn.block.DhcpService.servers(grid)) {
                if (server.requestAddress(target)) {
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
            player.sendSystemMessage(Component.literal("[IFN] " + com.covalent.ifn.IfnText.text(player, e.getMessage())).withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        AddressAuthority authority = resolveAuthority(level, stack, grid);
        if (authority == null) {
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.no_authority"))
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        if (!DeviceAddress.sameSubnet(ip, authority.subnet(), authority.prefixLength())) {
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.ifn_subnet")
                            + DeviceAddress.text(authority.subnet()) + "/" + authority.prefixLength()
                            + com.covalent.ifn.IfnText.text(player, "configurator.ifn.does_not_contain_that_ip")).withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        if (!new com.covalent.ifn.net.Ipv4Subnet(authority.subnet(),authority.prefixLength()).assignable(ip)) {
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.reserved_address")));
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
            player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, "configurator.ifn.ifn_ip") + DeviceAddress.text(ip)
                            + com.covalent.ifn.IfnText.text(player, "configurator.ifn.is_in_use_or_the_subnet_is_full")).withStyle(ChatFormatting.RED));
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
                + com.covalent.ifn.IfnText.text(player, "configurator.ifn.assigned_by") + authority.displayName(player) + com.covalent.ifn.IfnText.text(player, "configurator.ifn.suffix_10")).withStyle(ChatFormatting.GREEN));
        return InteractionResult.SUCCESS;
    }

    private static AddressAuthority resolveAuthority(Level level, ItemStack stack, IGrid grid) {
        BlockPos stored = readAuthority(stack);
        if (stored != null && level.getBlockEntity(stored) instanceof AddressAuthority authority
                && com.covalent.ifn.net.NetworkTopology.authority(grid) == authority) {
            return authority;
        }
        return com.covalent.ifn.net.NetworkTopology.authority(grid);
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
                    player.sendSystemMessage(Component.literal(com.covalent.ifn.IfnText.text(player, e.getMessage())));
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
