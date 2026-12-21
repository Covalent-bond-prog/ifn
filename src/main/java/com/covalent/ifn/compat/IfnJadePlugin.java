package com.covalent.ifn.compat;

import appeng.integration.modules.igtooltip.GridNodeState;
import appeng.integration.modules.igtooltip.TooltipIds;
import com.covalent.ifn.IfnConfig;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.net.DeviceStatus;
import com.covalent.ifn.net.NetInfoBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public class IfnJadePlugin implements IWailaPlugin {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "address_info");

    private static final ResourceLocation CABLE = ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "cable_info");
    private static final ResourceLocation STATE = ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "device_state");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ServerData.INSTANCE, Block.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ClientText.INSTANCE, Block.class);
        registration.addTooltipCollectedCallback((box, accessor) -> {
            var tip = box.getTooltip();
            if (tip.get(STATE).isEmpty() && tip.get(CABLE).isEmpty()) return;
            tip.remove(TooltipIds.GRID_NODE_STATE);
            if (!tip.get(TooltipIds.PART_TOOLTIP).isEmpty()) {
                var statuses = java.util.Arrays.stream(GridNodeState.values())
                        .map(state -> state.textComponent().getString()).collect(java.util.stream.Collectors.toSet());
                for (var state : DeviceStatus.values()) statuses.add(Component.translatable(state.key()).getString());
                tip.replace(TooltipIds.PART_TOOLTIP, lines -> lines.stream()
                        .filter(line -> line.size() != 1 || !statuses.contains(line.getFirst().getCachedMessage()))
                        .toList());
            }
        });
    }

    public enum ServerData implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() {
            return ID;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            int part = NetInfoBuilder.selectedPart(accessor.getBlockEntity(), accessor.getHitResult().getLocation());
            var snapshot = NetInfoBuilder.build(accessor.getLevel(), accessor.getPosition(), part);
            if (snapshot.size() > 1) data.put("ifnNetwork", snapshot);
        }
    }

    public enum ClientText implements IComponentProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() {
            return ID;
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var data = accessor.getServerData().getCompound("ifnNetwork");
            int part = NetInfoBuilder.selectedPart(accessor.getBlockEntity(), accessor.getHitResult().getLocation());
            if (data.isEmpty() || data.getInt("targetPart") != part) return;
            if (data.contains("deviceState")) tooltip.add(DeviceStatus.component(data), STATE);
            if (data.getBoolean("factoryFloor")) {
                tooltip.add(Component.literal(data.contains("factoryProblem")
                        ? data.getString("factoryProblem") : Component.translatable("jade.ifn.factory_floor").getString() + data.getInt("factorySide") + "×" + data.getInt("factorySide")));
            } else if (data.getBoolean("factory")) {
                tooltip.add(Component.literal(data.getBoolean("factoryFormed") ? Component.translatable("jade.ifn.factory_formed").getString() : Component.translatable("jade.ifn.factory_incomplete").getString()));
            }
            if (data.contains("machine")) tooltip.add(Component.literal(Component.translatable("jade.ifn.machines").getString() + data.getString("machine")));
            if (data.getBoolean("factoryCable") || data.getBoolean("plainCable")) {
                if (data.getBoolean("plainCable") && !data.getBoolean("aeChannelTooltip"))
                    tooltip.add(Component.literal(Component.translatable("jade.ifn.channels").getString() + data.getInt("usedChannels") + " / " + data.getInt("maxChannels")), CABLE);
                if (data.contains("cableController")) tooltip.add(Component.literal(Component.translatable("jade.ifn.factory_controller").getString() +
                        (data.getString("cableController").isEmpty() ? Component.translatable("jade.ifn.unbound").getString() : data.getString("cableController"))), CABLE);
                if (data.contains("cableRemaining")) tooltip.add(Component.literal(Component.translatable("jade.ifn.free_channels").getString() + data.getInt("cableRemaining")));
                if (data.contains("rootPos")) tooltip.add(Component.literal(Component.translatable("jade.ifn.root_server").getString() +
                        net.minecraft.core.BlockPos.of(data.getLong("rootPos")).toShortString()));
            }
            if (data.contains("clusterFormed")) tooltip.add(Component.literal(
                    data.getBoolean("clusterFormed") ? Component.translatable("jade.ifn.multiblock_formed").getString() : Component.translatable("jade.ifn.multiblock_incomplete").getString()));
            if (data.contains("clusterPos")) tooltip.add(Component.literal(Component.translatable("jade.ifn.access_point").getString() + data.getString("clusterPos")));
            if (data.contains("clusterIp")) tooltip.add(Component.literal(Component.translatable("jade.ifn.entry_ip").getString() + data.getString("clusterIp")));
            if (data.getBoolean("factoryDevice")) {
                if (!data.getString("factoryAddr").isEmpty())
                    tooltip.add(Component.translatable("ifn.jade.bus.address", data.getString("factoryAddr")));
                if (data.contains("factoryCoreAddr")) tooltip.add(Component.literal(Component.translatable("jade.ifn.core_ip").getString() + data.getString("factoryCoreAddr")));
                tooltip.add(Component.translatable("ifn.jade.bus.role", roleText(data.getString("factoryRole"))));
                if ("controller".equals(data.getString("factoryRole")))
                    tooltip.add(Component.translatable("ifn.jade.bus.controller", data.getInt("fbusChannels")));
                else if (data.getInt("factoryChannels") == 0 && data.getBoolean("factoryNeedsAddress"))
                    tooltip.add(Component.translatable("ifn.jade.bus.address_only"));
                else {
                    tooltip.add(Component.translatable("ifn.jade.bus.member", data.getInt("factoryChannels")));
                    if (!data.getBoolean("factoryNeedsAddress")) tooltip.add(Component.translatable("ifn.jade.bus.channel_only"));
                }
            }
            if (data.getBoolean("factoryRouter")) tooltip.add(Component.translatable("ifn.jade.router.parent"));
            if (data.getBoolean("factoryRouter") || data.contains("machine")) {
                if (data.getBoolean("factoryStats")) {
                    tooltip.add(Component.translatable("ifn.jade.bus.devices", data.getInt("fbusDevices")));
                    tooltip.add(Component.translatable("ifn.jade.bus.channels", data.getInt("fbusChannelsUsed"), data.getInt("fbusChannels")));
                    tooltip.add(Component.translatable("ifn.jade.bus.slots", data.getInt("fbusSlotsUsed"), data.getLong("fbusRouterSlots")));
                    if (data.getBoolean("fbusOverflow")) tooltip.add(Component.translatable("ifn.jade.bus.overflow"));
                    tooltip.add(Component.literal(Component.translatable("jade.ifn.floor").getString() + data.getInt("fside") + "×" + data.getInt("fside")));
                }
            }
            if (data.getBoolean("poolController")) {
                tooltip.add(Component.literal(Component.translatable("jade.ifn.slots").getString() + data.getInt("poolSlotsFilled") + Component.translatable("jade.ifn.9_online_connectors").getString()
                        + data.getInt("poolConnected") + "/" + data.getInt("poolConnectors")));
            }
            if (data.getBoolean("poolConnector") || data.getBoolean("pooledDevice")) {
                if (data.contains("poolControllerPos")) tooltip.add(Component.literal(Component.translatable("jade.ifn.pool_head").getString() + data.getString("poolControllerPos")));
                if (data.getBoolean("poolConnector")) tooltip.add(Component.translatable("gui.ifn.pool.state." + data.getString("poolReason")));
                else tooltip.add(Component.literal(data.getBoolean("pooledDeviceInPool") ? Component.translatable("jade.ifn.in_pool").getString() : Component.translatable("jade.ifn.outside_pool").getString()));
                if (!data.getString("poolSharedIp").isEmpty()) tooltip.add(Component.literal(Component.translatable("jade.ifn.shared_pool_ip").getString() + data.getString("poolSharedIp")));
            }
            if (data.contains("controllerIp")) tooltip.add(Component.literal(Component.translatable("jade.ifn.root_server_ip").getString() + data.getString("controllerIp")));
            else if (data.getBoolean("addressingEnabled") && data.contains("ip")
                    && (!data.getBoolean("pooledDevice") || data.getBoolean("factoryRouter")))
                tooltip.add(Component.translatable("ifn.jade.ip", data.getString("ip")));
            if (data.contains("subnet") && (data.getBoolean("authority") || data.getBoolean("plainCable")))
                tooltip.add(Component.translatable("ifn.jade.subnet", data.getString("subnet")));
            if (data.getBoolean("authority")) tooltip.add(Component.translatable("ifn.jade.leases",
                    data.getInt("leases"), data.getInt("capacity") <= 0 ? "∞" : data.getInt("capacity")));
            if (data.getBoolean("dhcpStats")) {
                tooltip.add(Component.translatable(data.getBoolean("dhcpFactory") ? "ifn.jade.dhcp.factory" : "ifn.jade.dhcp"));
                tooltip.add(Component.literal(Component.translatable("jade.ifn.address_pools").getString() + data.getString("dhcpPools")));
                tooltip.add(Component.literal((data.getBoolean("dhcpFactory") ? Component.translatable("jade.ifn.dynamic_leases").getString() : Component.translatable("jade.ifn.root_leases").getString()) + data.getInt("dhcpLeases")));
            }
            if (!IfnConfig.debugTooltips() || !data.getBoolean("node") || data.getBoolean("factoryDevice")) return;
            tooltip.add(Component.translatable("ifn.jade.channel",
                    data.getBoolean("needsChannel") ? Component.translatable("jade.ifn.required").getString() : Component.translatable("jade.ifn.optional").getString(), data.getBoolean("channel") ? Component.translatable("jade.ifn.granted").getString() : Component.translatable("jade.ifn.missing").getString()));
            if (data.contains("deny")) tooltip.add(Component.translatable("ifn.jade.deny." + data.getString("deny")));
        }

        private static String roleText(String role) {
            return switch (role) {
                case "controller" -> Component.translatable("jade.ifn.controller").getString();
                case "drive" -> Component.translatable("jade.ifn.drive").getString();
                case "memory" -> Component.translatable("jade.ifn.memory_slot").getString();
                case "dhcp" -> Component.translatable("jade.ifn.dhcp_server").getString();
                case "energy_in" -> Component.translatable("jade.ifn.energy_input_hatch").getString();
                case "energy_out" -> Component.translatable("jade.ifn.energy_output_hatch").getString();
                default -> Component.translatable("jade.ifn.factory_device").getString();
            };
        }

    }
}
