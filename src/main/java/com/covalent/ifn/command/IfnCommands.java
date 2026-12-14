package com.covalent.ifn.command;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.me.GridNode;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.item.NetworkToolItem;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnAttachments;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = IfnMod.MODID)
public final class IfnCommands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ifn")
                .then(Commands.literal("gate")
                        .then(Commands.literal("on").executes(ctx -> {
                            ChannelGate.setForced(true);
                            ctx.getSource().sendSuccess(() -> Component.literal("[IFN] channel gate ON"), false);
                            return 1;
                        }))
                        .then(Commands.literal("off").executes(ctx -> {
                            ChannelGate.setForced(false);
                            ctx.getSource().sendSuccess(() -> Component.literal("[IFN] channel gate OFF"), false);
                            return 1;
                        }))
                        .then(Commands.literal("status").executes(ctx -> {
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("[IFN] channel gate " + (ChannelGate.isForced() ? "ON" : "OFF")),
                                    false);
                            return 1;
                        })))
                .then(Commands.literal("ip")
                        .then(Commands.argument("value", StringArgumentType.greedyString()).executes(ctx -> {
                            CommandSourceStack source = ctx.getSource();
                            String value = StringArgumentType.getString(ctx, "value");
                            try {
                                DeviceAddress.parse(value);
                            } catch (IllegalArgumentException e) {
                                source.sendFailure(Component.literal("[IFN] " + com.covalent.ifn.IfnText.text(source.getPlayer(), e.getMessage())));
                                return 0;
                            }
                            ServerPlayer player = source.getPlayerOrException();
                            ItemStack stack = player.getMainHandItem();
                            if (!(stack.getItem() instanceof NetworkToolItem)) {
                                source.sendFailure(Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.hold_configurator")));
                                return 0;
                            }
                            NetworkToolItem.writePending(stack, value);
                            source.sendSuccess(() -> Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_pending_ip") + value), false);
                            return 1;
                        })))
                .then(Commands.literal("info").executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    BlockPos pos = targeted(source);
                    if (pos == null) {
                        source.sendFailure(Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_look_at_a_block")));
                        return 0;
                    }
                    BlockEntity be = source.getLevel().getBlockEntity(pos);
                    DeviceAddress address = be == null ? DeviceAddress.NONE : be.getData(IfnAttachments.DEVICE_ADDRESS);
                    source.sendSuccess(() -> Component.literal("[IFN] " + pos.toShortString()
                            + " address=" + (address.present() ? address.ipText() : "none")
                            + " mac=" + (address.present() ? address.macText() : "none")), false);
                    var root = RootServerDetector.findRootAround(source.getLevel(), pos);
                    source.sendSuccess(() -> Component.literal("[IFN] root-server network here: "
                            + (root != null) + "  leases=" + (root == null ? "-" : root.leaseCount())), false);
                    return 1;
                }))
                .then(Commands.literal("leases").executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    BlockPos pos = targeted(source);
                    if (pos == null) {
                        source.sendFailure(Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_look_at_a_block")));
                        return 0;
                    }
                    var root = RootServerDetector.findRootAround(source.getLevel(), pos);
                    if (root == null) {
                        source.sendFailure(Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_no_root_server_on_this_network")));
                        return 0;
                    }
                    source.sendSuccess(() -> Component.literal("[IFN] leases " + root.leaseCount()), false);
                    int shown = 0;
                    for (var entry : root.leaseSnapshot().entrySet()) {
                        if (shown++ >= 10) {
                            source.sendSuccess(() -> Component.literal("  ..."), false);
                            break;
                        }
                        source.sendSuccess(() -> Component.literal("  " + DeviceAddress.text(entry.getValue())
                                + "  mac " + DeviceAddress.macText(entry.getKey())), false);
                    }
                    return 1;
                }))
                .then(Commands.literal("why").executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    BlockPos pos = targeted(source);
                    if (pos == null) {
                        source.sendFailure(Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_look_at_a_block")));
                        return 0;
                    }
                    ServerLevel level = source.getLevel();
                    BlockEntity be = level.getBlockEntity(pos);
                    if (be == null) {
                        source.sendFailure(Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_no_block_entity_here")));
                        return 0;
                    }
                    DeviceAddress address = be.getData(IfnAttachments.DEVICE_ADDRESS);
                    source.sendSuccess(() -> Component.literal("[IFN] " + pos.toShortString()
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ip") + (address.present() ? address.ipText() + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.mac") + address.macText() : com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.none"))), false);

                    IGridNode node = nodeOf(level, pos);
                    if (node == null) {
                        source.sendSuccess(() -> Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_no_grid_node_here")), false);
                        return 1;
                    }
                    IGrid grid = node.getGrid();
                    if (grid == null) {
                        source.sendSuccess(() -> Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_node_disconnected")), false);
                        return 1;
                    }
                    var authorities = ChannelGate.authorities(grid);
                    source.sendSuccess(() -> Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_nodes") + grid.size()
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.address_authorities") + authorities.size() + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.total")), false);
                    for (var authority : authorities) {
                        source.sendSuccess(() -> Component.literal("[IFN]   " + authority.displayName(source.getPlayer())
                                + " " + DeviceAddress.text(authority.subnet()) + "/" + authority.prefixLength()
                                + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.leases") + authority.leases().size()), false);
                    }
                    ChannelGate.Deny deny = node instanceof GridNode gn ? ChannelGate.reason(gn) : ChannelGate.Deny.NONE;
                    source.sendSuccess(() -> Component.literal(com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.ifn_requires_channel") + node.hasFlag(GridFlags.REQUIRE_CHANNEL)
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.granted") + node.meetsChannelRequirements()
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.active") + node.isActive()
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.online") + node.isOnline()
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.powered") + node.isPowered()
                            + com.covalent.ifn.IfnText.text(source.getPlayer(), "commands.ifn.admitted") + deny), false);
                    return 1;
                })));
    }

    private static IGridNode nodeOf(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof IInWorldGridNodeHost host) {
            for (Direction direction : Direction.values()) {
                IGridNode node = host.getGridNode(direction);
                if (node != null) {
                    return node;
                }
            }
        }
        return null;
    }

    private static BlockPos targeted(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            HitResult hit = player.pick(6.0D, 1.0F, false);
            if (hit instanceof BlockHitResult blockHit) {
                return blockHit.getBlockPos();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private IfnCommands() {
    }
}
