package com.covalent.ifn;

import com.covalent.ifn.block.DhcpBlock;
import com.covalent.ifn.block.NetworkRouterBlock;
import com.covalent.ifn.block.NetworkSwitchBlock;
import com.covalent.ifn.block.RootControllerUnitBlock;
import com.covalent.ifn.item.NetworkGogglesItem;
import com.covalent.ifn.item.NetworkToolItem;
import com.covalent.ifn.block.DhcpService;
import com.covalent.ifn.block.NetworkRouterBlockEntity;
import com.covalent.ifn.net.AskDhcpPayload;
import com.covalent.ifn.net.AskNetInfoPayload;
import com.covalent.ifn.net.AskRouterPayload;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.DhcpConfigPayload;
import com.covalent.ifn.net.NetInfoBuilder;
import com.covalent.ifn.net.NetInfoPayload;
import com.covalent.ifn.net.RouterActionPayload;
import com.covalent.ifn.net.RouterConfigPayload;
import com.covalent.ifn.net.RouterLease;
import com.covalent.ifn.net.SetDhcpPayload;
import com.covalent.ifn.net.SetIpPayload;
import com.covalent.ifn.net.CycleToolMode;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlockEntities;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.registry.IfnKeyTypes;
import com.covalent.ifn.registry.IfnMenus;
import com.covalent.ifn.registry.IfnCreativeTabs;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(IfnMod.MODID)
public final class IfnMod {
    public static final String MODID = "ifn";
    private static final Logger LOGGER = LoggerFactory.getLogger(IfnMod.class);

    public IfnMod(IEventBus modBus, ModContainer container) {
        com.covalent.ifn.sequence.SequenceRecipes.TYPES.register(modBus);
        com.covalent.ifn.sequence.SequenceRecipes.SERIALIZERS.register(modBus);
        IfnBlocks.BLOCKS.register(modBus);
        com.covalent.ifn.registry.IfnSounds.SOUNDS.register(modBus);
        IfnBlockEntities.BLOCK_ENTITIES.register(modBus);
        IfnItems.ITEMS.register(modBus);
        com.covalent.ifn.item.NetworkBookEffects.EFFECTS.register(modBus);
        com.covalent.ifn.item.NetworkBookEffects.PARTICLES.register(modBus);
        IfnKeyTypes.KEY_TYPES.register(modBus);
        IfnMenus.MENUS.register(modBus);
        IfnAttachments.ATTACHMENTS.register(modBus);
        IfnAttachments.COMPONENTS.register(modBus);
        IfnCreativeTabs.TABS.register(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, IfnConfig.CLIENT_SPEC);

        modBus.addListener(IfnMod::onCommonSetup);
        modBus.addListener(IfnMod::onRegisterPayloads);

        try {
            Class.forName("appeng.me.pathfinding.PathingCalculation");
            Class.forName("appeng.integration.modules.igtooltip.blocks.GridNodeStateDataProvider");
            Class.forName("appeng.integration.modules.igtooltip.parts.GridNodeStateProvider");
            LOGGER.info("[IFN] channel gate mixin target loaded");
        } catch (ClassNotFoundException e) {
            LOGGER.warn("[IFN] AE2 pathing class not found; channel gate will not apply", e);
        }
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        if (IfnBlocks.ROOT_CONTROLLER_UNIT.get() instanceof RootControllerUnitBlock block) {
            block.attachBlockEntity(IfnBlockEntities.ROOT_CONTROLLER_UNIT.get());
            LOGGER.info("[IFN] root controller unit bound to its block entity type");
        }
        ((com.covalent.ifn.block.DnsServerBlock) IfnBlocks.NETWORK_DNS.get()).bind();
        if (IfnBlocks.NETWORK_DHCP.get() instanceof DhcpBlock block) {
            block.bindBlockEntity();
            LOGGER.info("[IFN] network dhcp block bound to its block entity type");
        }
        event.enqueueWork(() -> net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getOptional(com.covalent.ifn.pool.PoolConnectorBlockEntity.BRIDGE_CARD)
                .ifPresent(card -> {
                    for (var connector : IfnBlocks.POOL_CONNECTORS) {
                        appeng.api.upgrades.Upgrades.add(card, connector.get(), 1);
                    }
                }));
        if (IfnBlocks.LIGHTNING) {
            ((com.covalent.ifn.block.DomainTerminalBlock)IfnBlocks.DOMAIN_TERMINAL.get()).bind();
            ((RootControllerUnitBlock)IfnBlocks.OVERLOAD_ROOT.get()).attachBlockEntity(IfnBlockEntities.ROOT_CONTROLLER_UNIT.get());
        }
        for (var holder : IfnBlocks.WIRELESS_ROUTERS.values()) {
            bindRouter(holder);
            appeng.api.upgrades.Upgrades.add(IfnItems.RANGE_CARD.get(), holder.get(), 2);
            appeng.api.upgrades.Upgrades.add(IfnItems.INSTANT_CARD.get(), holder.get(), 1);
            if (IfnBlocks.LIGHTNING) appeng.api.upgrades.Upgrades.add(IfnItems.LIGHTNING_CARD.get(), holder.get(), 1);
        }
        event.enqueueWork(com.covalent.ifn.workshop.WorkshopLayout::register);
        event.enqueueWork(com.covalent.ifn.api.network.NetworkRegistry::initialize);
        ((com.covalent.ifn.builder.WorkshopBuilderBlock) IfnBlocks.WORKSHOP_BUILDER.get()).bind();
        ((com.covalent.ifn.display.DisplayPanelBlock) IfnBlocks.DISPLAY_PANEL.get()).bind();
        ((com.covalent.ifn.display.DisplayHubBlock) IfnBlocks.DISPLAY_HUB.get()).bind();
        ((com.covalent.ifn.workshop.CollectorBlock) IfnBlocks.DATA_COLLECTOR.get()).bind();
        ((com.covalent.ifn.workshop.RackBlock) IfnBlocks.RACK.get()).bind();
        for (var holder : IfnBlocks.WORKSHOPS) ((com.covalent.ifn.workshop.WorkshopBlock) holder.get()).bind();
        appeng.api.upgrades.Upgrades.add(IfnItems.RANGE_CARD.get(), IfnBlocks.NETWORK_ROOM_CONTROLLER.get(), 3);
        bindRouter(IfnBlocks.NETWORK_ROUTER_L3);
        bindRouter(IfnBlocks.NETWORK_ROUTER_L6);
        bindRouter(IfnBlocks.NETWORK_ROUTER_L9);
        bindRouter(IfnBlocks.NETWORK_ROUTER_MAX);
        if (IfnBlocks.NETWORK_SWITCH.get() instanceof NetworkSwitchBlock switchBlock) {
            switchBlock.bindBlockEntity();
        }
        if (IfnBlocks.FACTORY_DRIVE.get() instanceof com.covalent.ifn.block.FactoryDriveBlock drive) {
            drive.bindBlockEntity();
            LOGGER.info("[IFN] factory drive bound to its block entity type");
        }
        com.covalent.ifn.terminal.RemoteFactoryLocator.register();
        appeng.api.features.GridLinkables.register(IfnItems.WIRELESS_TERMINAL.get(),com.covalent.ifn.item.FactoryWirelessTerminal.LINK);
        for(var holder:IfnBlocks.SEQUENCE.values()) {
            var block=(com.covalent.ifn.sequence.SequenceBlock)holder.get();block.bind();
            if(block.kind.faces>0 && !block.kind.lightning()) appeng.api.upgrades.Upgrades.add(appeng.core.definitions.AEItems.SPEED_CARD,block,4);
        }
        bindFactoryRouter(IfnBlocks.FACTORY_ROUTER_L3);
        bindFactoryRouter(IfnBlocks.FACTORY_ROUTER_L6);
        bindFactoryRouter(IfnBlocks.FACTORY_ROUTER_L9);
        bindFactoryRouter(IfnBlocks.FACTORY_ROUTER_MAX);
        if (IfnBlocks.MEMORY_SLOT.get() instanceof com.covalent.ifn.block.MemorySlotBlock memorySlot) {
            memorySlot.bindBlockEntity();
        }
        if (IfnBlocks.FACTORY_DHCP.get() instanceof com.covalent.ifn.block.FactoryDhcpBlock factoryDhcp) {
            factoryDhcp.bindBlockEntity();
        }

        for (var holder : IfnBlocks.FACTORY_CABLES) {
            if (holder.get() instanceof com.covalent.ifn.block.FactoryCableBlock cable) {
                cable.setBlockEntity(com.covalent.ifn.block.FactoryCableBlockEntity.class,
                        IfnBlockEntities.FACTORY_CABLE.get(), null, null);
            }
        }
        LOGGER.info("[IFN] factory cable bound to its AE grid block entity type");

        appeng.api.crafting.PatternDetailsHelper.registerDecoder(com.covalent.ifn.loom.LoomPattern.DECODER);
        appeng.api.storage.StorageCells.addCellHandler(new com.covalent.ifn.storage.FactoryDiskCellHandler());
        LOGGER.info("[IFN] factory disk cell handler registered");

        appeng.api.networking.GridServices.register(
                com.covalent.ifn.factory.IIfnChannelService.class,
                com.covalent.ifn.factory.IfnChannelService.class);
        appeng.api.networking.GridHelper.addGridServiceEventHandler(
                appeng.api.networking.events.GridBootingStatusChange.class,
                com.covalent.ifn.factory.IIfnChannelService.class,
                (service, boot) -> {
                    if (boot.isBooting()) ((com.covalent.ifn.factory.IfnChannelService) service).onReboot();
                });
        LOGGER.info("[IFN] IFN channel budget service registered");

        if (IfnBlocks.POOL_CONTROLLER.get() instanceof com.covalent.ifn.pool.PoolControllerBlock poolCtrl) {
            poolCtrl.setBlockEntity(com.covalent.ifn.pool.PoolControllerBlockEntity.class,
                    IfnBlockEntities.POOL_CONTROLLER.get(), null, null);
            LOGGER.info("[IFN] pool controller bound to its block entity type");
        }

        for (var holder : IfnBlocks.POOL_CONNECTORS) {
            if (holder.get() instanceof com.covalent.ifn.pool.PoolConnectorBlock poolConn) {
                poolConn.setBlockEntity(com.covalent.ifn.pool.PoolConnectorBlockEntity.class,
                        IfnBlockEntities.POOL_CONNECTOR.get(), null, null);
            }
        }
        LOGGER.info("[IFN] pool connector (normal + overload) bound to its block entity type");
        LOGGER.info("[IFN] network routers and switch bound to their block entity types");
    }

    private static void bindRouter(java.util.function.Supplier<net.minecraft.world.level.block.Block> holder) {
        if (holder.get() instanceof NetworkRouterBlock router) {
            router.bindBlockEntity();
        }
    }

    private static void bindFactoryRouter(java.util.function.Supplier<net.minecraft.world.level.block.Block> holder) {
        if (holder.get() instanceof com.covalent.ifn.block.FactoryRouterBlock router) {
            router.bindBlockEntity();
        }
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(com.covalent.ifn.net.ShellViewPayload.TYPE, com.covalent.ifn.net.ShellViewPayload.CODEC,
                com.covalent.ifn.net.ShellViewPayload::receive);
        registrar.playToServer(com.covalent.ifn.net.ConfirmMacBreak.TYPE, com.covalent.ifn.net.ConfirmMacBreak.CODEC,
                (packet, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) com.covalent.ifn.net.ReservedDeviceBreak.gesture(player, packet);
                }));
        registrar.playToServer(SetIpPayload.TYPE, SetIpPayload.STREAM_CODEC, IfnMod::handleSetIp);
        registrar.playToServer(CycleToolMode.TYPE, CycleToolMode.CODEC, CycleToolMode::receive);
        registrar.versioned("2").playToServer(AskNetInfoPayload.TYPE, AskNetInfoPayload.STREAM_CODEC, IfnMod::handleAsk);
        registrar.playToClient(NetInfoPayload.TYPE, NetInfoPayload.STREAM_CODEC, IfnMod::handleNetInfo);
        registrar.versioned("2").playToServer(AskDhcpPayload.TYPE, AskDhcpPayload.STREAM_CODEC, IfnMod::handleAskDhcp);
        registrar.playToServer(com.covalent.ifn.net.FactoryTerminalModePayload.TYPE,
                com.covalent.ifn.net.FactoryTerminalModePayload.STREAM_CODEC, IfnMod::handleTerminalMode);
        registrar.playToServer(SetDhcpPayload.TYPE, SetDhcpPayload.STREAM_CODEC, IfnMod::handleSetDhcp);
        registrar.playToClient(com.covalent.ifn.net.DhcpLeases.TYPE, com.covalent.ifn.net.DhcpLeases.CODEC,
                (packet, ctx) -> ctx.enqueueWork(() -> com.covalent.ifn.client.DhcpScreen.acceptLeases(packet)));
        registrar.playToClient(DhcpConfigPayload.TYPE, DhcpConfigPayload.STREAM_CODEC, IfnMod::handleDhcpConfig);
        registrar.playToServer(AskRouterPayload.TYPE, AskRouterPayload.STREAM_CODEC, IfnMod::handleAskRouter);
        registrar.versioned("2").playToServer(RouterActionPayload.TYPE, RouterActionPayload.STREAM_CODEC, IfnMod::handleRouterAction);
        registrar.playToClient(RouterConfigPayload.TYPE, RouterConfigPayload.STREAM_CODEC, IfnMod::handleRouterConfig);
    }

    private static void handleAskRouter(AskRouterPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.serverLevel().getBlockEntity(payload.pos()) instanceof NetworkRouterBlockEntity router)) {
                return;
            }
            if (player.containerMenu instanceof com.covalent.ifn.menu.RouterMenu menu && menu.getHost() == router && menu.stillValid(player))
                sendRouterConfig(player, router, "");
        });
    }

    public static void sendRouterConfig(ServerPlayer player, NetworkRouterBlockEntity router, String notice) {
        java.util.List<RouterLease> leases = new java.util.ArrayList<>();
        router.leaseSnapshot().entrySet().stream()
                .sorted(java.util.Comparator.comparingInt(java.util.Map.Entry::getValue))
                .forEach(entry -> leases.add(new RouterLease(entry.getValue(), entry.getKey())));
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new RouterConfigPayload(router.getBlockPos(), router.routing() ? router.subnet() : 0, router.prefixLength(),
                        router.capacity(), leases, notice == null ? "" : notice));
    }

    private static void handleRouterAction(RouterActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.serverLevel().getBlockEntity(payload.pos()) instanceof NetworkRouterBlockEntity router)) {
                return;
            }
            if (!(player.containerMenu instanceof com.covalent.ifn.menu.RouterMenu menu) || menu.getHost() != router || !menu.editable() || !router.routing()) return;
            String notice;
            try { switch (payload.action()) {
                case RouterActionPayload.ACTION_SET_SUBNET -> {
                    if (payload.subnet() == 0) {
                        notice = IfnText.text(player, "network.ifn.enter_a_subnet");
                    } else {
                        router.setSubnet(payload.subnet(), payload.prefix());
                        notice = IfnText.text(player, "network.ifn.saved") + DeviceAddress.text(router.subnet()) + "/" + router.prefixLength();
                    }
                }
                case RouterActionPayload.ACTION_CLEAR_ALL -> {
                    router.clearLeases();
                    notice = IfnText.text(player, "network.ifn.leases_cleared_devices_need_new_addresses");
                }
                case RouterActionPayload.ACTION_RELEASE -> {
                    router.release(payload.mac());
                    notice = IfnText.text(player, "network.ifn.released") + DeviceAddress.macText(payload.mac()) + IfnText.text(player, "network.ifn.a_new_address_is_required");
                }
                case RouterActionPayload.ACTION_AUTO_SUBNET -> {
                    router.setSubnet(0,16);
                    int picked = router.subnet();
                    notice = picked == 0 ? IfnText.text(player, "network.ifn.no_free_16_subnet") : IfnText.text(player, "network.ifn.claimed_subnet") + DeviceAddress.text(picked) + "/" + router.prefixLength();
                }
                default -> notice = IfnText.text(player, "network.ifn.unknown_action");
            } } catch (IllegalArgumentException | ArithmeticException ex) { notice = IfnText.text(player, ex.getMessage()); }
            if (router.lan() != null) com.covalent.ifn.net.NetworkTopology.repath(router.lan());
            sendRouterConfig(player, router, notice);
        });
    }

    private static void handleRouterConfig(RouterConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.covalent.ifn.client.RouterScreen.accept(payload));
    }

    private static void handleTerminalMode(com.covalent.ifn.net.FactoryTerminalModePayload payload,
                                           IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            var mode = com.covalent.ifn.terminal.FactoryTerminalMode.byIndex(payload.mode());
            appeng.menu.locator.MenuHostLocator locator;
            if(payload.wireless()){
                var remote=com.covalent.ifn.terminal.RemoteFactoryLocator.forPlayer(player);
                if(remote==null)return;
                locator=mode==com.covalent.ifn.terminal.FactoryTerminalMode.LOOM_SHELL?remote.phone():remote;
            }else{
                if(player.distanceToSqr(payload.pos().getCenter())>256 || !(player.serverLevel().getBlockEntity(payload.pos())
                        instanceof com.covalent.ifn.block.FactoryRouterBlockEntity router))return;
                locator=appeng.menu.locator.MenuLocators.forBlockEntity(router);
            }
            switch (mode) {
                case LOOM_SHELL -> appeng.menu.MenuOpener.open(
                        com.covalent.ifn.menu.FactoryLoomShellMenu.TYPE, player, locator);
                case STORAGE -> appeng.menu.MenuOpener.open(
                        com.covalent.ifn.menu.FactoryStorageMenu.TYPE, player, locator);
                case CRAFTING -> appeng.menu.MenuOpener.open(
                        com.covalent.ifn.menu.FactoryCraftingMenu.TYPE, player, locator);
                case PATTERN_ENCODING -> appeng.menu.MenuOpener.open(
                        com.covalent.ifn.menu.FactoryPatternMenu.TYPE, player, locator);
                case PATTERN_ACCESS -> {

                    appeng.menu.MenuOpener.open(
                            com.covalent.ifn.menu.FactoryPatternAccessMenu.TYPE, player, locator);
                }
            }
        });
    }

    private static void handleAskDhcp(AskDhcpPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.containerMenu instanceof com.covalent.ifn.menu.DhcpMenu menu)
                    || !menu.getHost().getBlockPos().equals(payload.pos()) || !menu.stillValid(player)) return;
            var dhcp = DhcpService.of(menu.getHost());
            if (dhcp == null) {
                return;
            }
            if (payload.page() >= 0) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                        com.covalent.ifn.net.DhcpLeases.snapshot(dhcp, payload.page()));
            } else sendDhcpConfig(player, dhcp, "", true);
        });
    }

    private static void sendDhcpConfig(ServerPlayer player, DhcpService dhcp, String notice, boolean refresh) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new DhcpConfigPayload(dhcp.getBlockPos(), dhcp.config(), dhcp.subnetText(), dhcp.leaseCount(),
                        notice == null ? "" : notice, refresh));
    }

    private static void handleSetDhcp(SetDhcpPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!(player.containerMenu instanceof com.covalent.ifn.menu.DhcpMenu menu)
                    || !menu.getHost().getBlockPos().equals(payload.pos()) || !menu.stillValid(player)) return;
            var dhcp = DhcpService.of(menu.getHost());
            if (dhcp == null) {
                return;
            }
            String error = dhcp.applyConfig(payload.config(), player);
            if (error != null) {
                player.sendSystemMessage(Component.literal("[IFN] " + error));
            } else {
                player.sendSystemMessage(Component.literal(IfnText.text(player, "network.ifn.ifn_configuration_saved")));
            }
            sendDhcpConfig(player, dhcp, error == null ? "" : error, error == null);
        });
    }

    private static void handleDhcpConfig(DhcpConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.covalent.ifn.client.DhcpScreen.accept(payload));
    }

    private static void handleAsk(AskNetInfoPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !NetworkGogglesItem.isWorn(player)) return;
            var data = NetInfoBuilder.build(player.serverLevel(), payload.pos(), payload.part());
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                    player, new NetInfoPayload(payload.pos(), data));
        });
    }

    private static void handleNetInfo(NetInfoPayload payload, IPayloadContext context) {
        context.enqueueWork(() ->
                com.covalent.ifn.client.NetworkGogglesOverlay.accept(payload.pos(), payload.data()));
    }

    private static void handleSetIp(SetIpPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            String text = payload.text().trim();
            try {
                if (!text.equals("dhcp")) DeviceAddress.parse(text);
            } catch (IllegalArgumentException e) {
                player.sendSystemMessage(Component.literal("[IFN] " + com.covalent.ifn.IfnText.text(player, e.getMessage())));
                return;
            }
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = player.getItemInHand(hand);
                if (stack.getItem() instanceof NetworkToolItem && NetworkToolItem.mode(stack) == NetworkToolItem.Mode.IP) {
                    NetworkToolItem.writePending(stack, text);
                    NetworkToolItem.writeAuthority(stack, payload.pos());
                    player.sendSystemMessage(Component.literal(IfnText.text(player, "network.ifn.ifn_pending_ip") + text));
                    return;
                }
            }
            player.sendSystemMessage(Component.literal(IfnText.text(player, "network.ifn.ifn_hold_the_network_configurator")));
        });
    }
}
