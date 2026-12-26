package com.covalent.ifn.client;

import com.covalent.ifn.IfnConfig;
import com.covalent.ifn.client.GogglesPanel.Row;
import com.covalent.ifn.net.DeviceStatus;
import net.minecraft.network.chat.Component;
import com.covalent.ifn.net.NetInfoBuilder;
import com.covalent.ifn.item.NetworkGogglesItem;
import com.covalent.ifn.net.AskNetInfoPayload;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;


@net.neoforged.fml.common.EventBusSubscriber(modid = "ifn", value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class NetworkGogglesOverlay {
    private static ClientLevel world;
    private static BlockPos lastPos;
    private static int lastPart;
    private static long lastRequest;
    private static int equipmentTick = -1;
    private static boolean equipped;
    private static CompoundTag data;

    private record Display(BlockPos pos, int part, ItemStack icon, Panel panel) {}
    private static Display shown, candidate;
    private static CompoundTag cachedData;
    private static BlockState cachedState;
    private static boolean cachedDetails;
    private static net.minecraft.core.Direction cachedFace;
    private static long frameTime;
    private static float opacity;

    public static void accept(BlockPos pos, CompoundTag tag) {
        if (world == Minecraft.getInstance().level && pos.equals(lastPos) && lastPart == tag.getInt("targetPart"))
            data = tag;
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
        GogglesPanelFade.release();
    }

    private static void reset() {
        world = null;
        equipmentTick = -1;
        shown = candidate = null;
        cachedState = null;
        data = cachedData = null;
        lastPos = null;
        frameTime = 0;
        opacity = 0;
    }

    private static Display target(Minecraft mc, long now) {
        if (equipmentTick != mc.player.tickCount) {
            equipmentTick = mc.player.tickCount;
            equipped = NetworkGogglesItem.isWorn(mc.player);
        }
        if (!equipped || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            lastPos = null;
            data = cachedData = null;
            candidate = null;
            return null;
        }
        var pos = hit.getBlockPos();
        int part = NetInfoBuilder.selectedPart(mc.level.getBlockEntity(pos), hit.getLocation());
        boolean changed = !pos.equals(lastPos) || lastPart != part;
        if (changed || now - lastRequest >= 1000L) {
            if (changed) { candidate = null; data = cachedData = null; }
            lastPos = pos;
            lastPart = part;
            lastRequest = now;
            PacketDistributor.sendToServer(new AskNetInfoPayload(pos, part));
        }
        if (data == null) return null;
        var state = mc.level.getBlockState(pos);
        boolean details = mc.player.isShiftKeyDown();
        if (cachedData != data || cachedState != state || cachedDetails != details || cachedFace != hit.getDirection()) {
            cachedState = state;
            cachedData = data;
            cachedDetails = details;
            cachedFace = hit.getDirection();
            Panel panel = buildPanel(mc, pos, data);
            candidate = panel == null || panel.rows().isEmpty() ? null : new Display(pos, part, new ItemStack(state.getBlock().asItem()), panel);
        }
        return candidate;
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level || mc.options.hideGui || mc.player == null) reset();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        world = mc.level;
        long now = Util.getMillis();
        long elapsed = frameTime == 0 ? 0 : Math.max(0, now - frameTime);
        frameTime = now;
        Display next = target(mc, now);
        boolean same = next != null && shown != null && next.pos().equals(shown.pos()) && next.part() == shown.part();
        if (shown == null || same) {
            shown = next;
            if (next != null) opacity = Math.min(1f, opacity + elapsed / 160f);
        } else {
            opacity = Math.max(0f, opacity - elapsed / 130f);
            if (opacity == 0) shown = next;
        }
        if (shown == null || opacity <= 0) return;
        Panel panel = shown.panel();
        IfnConfig.GogglesCorner corner = IfnConfig.gogglesCorner();
        int panelHeight = GogglesPanel.height(panel.rows().size());
        int x;
        int y;
        if (corner.isCenter()) {
            x = Math.max(6, graphics.guiWidth() - GogglesPanel.WIDTH - 6);
            y = Math.max(6, (graphics.guiHeight() - panelHeight) / 2);
        } else {
            x = corner.isRight() ? Math.max(6, graphics.guiWidth() - GogglesPanel.WIDTH - 6) : 6;
            y = corner.isBottom()
                    ? Math.max(6, graphics.guiHeight() - panelHeight - 6) : 6;
        }
        float alpha = opacity * opacity * (3f - 2f * opacity);
        if (alpha >= 1f) {
            GogglesPanel.draw(graphics, mc.font, x, y, shown.icon(), panel.title(), panel.rows());
        } else {
            GogglesPanelFade.draw(graphics, x, y, shown.icon(), panel.title(), panel.rows(), alpha);
        }
    }

    private record Panel(String title, List<Row> rows) {
    }

    private static Panel buildPanel(Minecraft mc, BlockPos pos, CompoundTag data) {
        var state = mc.level.getBlockState(pos);
        String title = state.getBlock().getName().getString();
        List<Row> rows = new ArrayList<>();
        if (data.getBoolean("factory") && !data.getBoolean("factoryFloor") && !data.getBoolean("factoryFormed"))
            rows.add(Row.text(label("factory"), label("incomplete")));

        if (data.contains("mac")) rows.add(Row.text("MAC", data.getString("mac")));
        if (data.contains("deviceState")) rows.add(Row.text(label("status"), DeviceStatus.component(data).getString()));
        if (data.contains("clusterFormed")) rows.add(Row.text(label("multiblock"),
                data.getBoolean("clusterFormed") ? label("formed") : label("incomplete")));
        if (data.contains("clusterPos")) rows.add(Row.text(label("access_point"), data.getString("clusterPos")));
        if (data.contains("clusterIp")) rows.add(Row.text(label("entry_ip"), data.getString("clusterIp")));
        if (data.getBoolean("pooledDevice")) pooledDeviceRows(data, rows);

        if (data.getBoolean("factoryDevice")) {
            if (!data.getBoolean("dhcpStats")) factoryDeviceRows(data, rows);
            if (data.getBoolean("driveStats")) driveRows(data, rows);
            else if (data.getBoolean("dhcpStats")) dhcpRows(data, rows);
            else if ("controller".equals(data.getString("factoryRole"))) factoryRows(data, rows, mc.player.isShiftKeyDown());
            return new Panel(title, rows);
        }
        if (data.getBoolean("driveStats")) {
            driveRows(data, rows);
            return new Panel(title, rows);
        }
        if (data.getBoolean("dhcpStats")) {
            dhcpRows(data, rows);
            return new Panel(title, rows);
        }
        if (data.getBoolean("factoryStats")) {
            if (data.getBoolean("factoryRouter")) {
                rows.add(Row.text("WAN IP", data.contains("ip") ? data.getString("ip") : label("unassigned")));
                rows.add(Row.text(label("uplink_slots"), data.getInt("fbusSlotsUsed") + " / " + data.getLong("fbusRouterSlots")));
                if (data.contains("deny")) rows.add(Row.text(label("uplink_issue"), denyText(data.getString("deny"))));
            } else {
                factoryRows(data, rows, mc.player.isShiftKeyDown());
            }
            return new Panel(title, rows);
        }
        if (data.getBoolean("factoryFloor")) {
            floorRows(data, rows);
            return new Panel(title, rows);
        }
        if (data.getBoolean("factoryCable")) {
            cableRows(data, rows);
            return new Panel(title, rows);
        }
        if (data.getBoolean("poolController")) {
            poolControllerRows(data, rows);
            return new Panel(title, rows);
        }
        if (data.getBoolean("poolConnector")) {
            poolConnectorRows(data, rows);
            return new Panel(title, rows);
        }
        if (!data.getBoolean("node") && !data.getBoolean("authority")) {
            if (data.getBoolean("factory")) {
                if (data.getBoolean("factoryFormed")) rows.add(Row.text(label("factory"), label("formed")));
                if (data.getBoolean("factoryFormed") && data.contains("factorySide")) {
                    int side = data.getInt("factorySide");
                    rows.add(Row.muted(label("structure"), label("4_2_2_floor") + side + "×" + side
                            + label("volume") + side + "×" + data.getInt("factoryHeight") + "×" + side));
                }
                return new Panel(title, rows);
            }
            return rows.isEmpty() ? null : new Panel(title, rows);
        }

        genericRows(mc, pos, data, rows);
        return new Panel(title, rows);
    }

    private static void poolSlots(CompoundTag data, List<Row> rows) {
        int used = data.getInt("poolOccupied"), demand = data.getInt("poolDemand");
        rows.add(Row.text(label("pool_slots_used_total"), used + " / " + data.getInt("poolBudget")));
        if (demand > used) rows.add(Row.text(label("waiting_slots"), String.valueOf(demand - used)));
    }

    private static void cableRows(CompoundTag data, List<Row> rows) {
        String controller = data.getString("cableController");
        rows.add(Row.text(label("factory_controller"), controller.isEmpty() ? label("unbound") : controller));
        if (data.contains("cableRemaining")) {
            rows.add(Row.text(label("free_channels"),
                    data.getInt("cableRemaining") + " / " + data.getInt("cableChannels")));
        }
    }

    private static void pooledDeviceRows(CompoundTag data, List<Row> rows) {
        boolean inPool = data.getBoolean("pooledDeviceInPool");
        if (data.contains("poolControllerPos")) rows.add(Row.text(label("pool_controller"), data.getString("poolControllerPos")));
        rows.add(Row.text(label("pool_status"), inPool ? label("in_pool") : label("outside_pool")));
        poolSlots(data, rows);
        String sharedIp = data.getString("poolSharedIp");
        if (!sharedIp.isEmpty()) {
            rows.add(Row.text(label("shared_ip"), sharedIp));
        }
    }

    private static void poolControllerRows(CompoundTag data, List<Row> rows) {
        rows.add(Row.text(label("card_slots"), data.getInt("poolSlotsFilled") + " / 9"));
        rows.add(Row.text(label("online_linked"), data.getInt("poolConnected") + " / " + data.getInt("poolConnectors")));
        rows.add(Row.text(label("main_ip"), data.contains("ip") ? data.getString("ip") : label("unassigned")));
        poolSlots(data, rows);
    }

    private static void poolConnectorRows(CompoundTag data, List<Row> rows) {
        poolSlots(data, rows);
        rows.add(Row.text(label("pool_link"), Component.translatable("gui.ifn.pool.state." + data.getString("poolReason")).getString()));
        if (!data.getString("poolSharedIp").isEmpty()) rows.add(Row.text(label("shared_ip"), data.getString("poolSharedIp")));
        boolean bound = data.getBoolean("poolConnectorBound");
        rows.add(Row.text(label("pool_head"), bound ? data.getString("poolControllerPos") : label("pool_unbound")));
    }

    private static void factoryDeviceRows(CompoundTag data, List<Row> rows) {
        String address = data.getString("factoryAddr");
        rows.add(Row.text(label("factory_lan"), address.isEmpty() ? (data.getBoolean("factoryNeedsAddress") ? label("awaiting_dhcp") : label("channel_only")) : address));
        if (data.contains("factoryCoreAddr")) rows.add(Row.text(label("core_ip"), data.getString("factoryCoreAddr")));


        rows.add(Row.text(label("device_channels"), String.valueOf(data.getInt("factoryChannels"))));
    }

    private static void factoryRows(CompoundTag data, List<Row> rows, boolean details) {
        String code = data.getString("fcode");
        if (!code.isEmpty()) rows.add(Row.text(label(data.getBoolean("foff") ? "loom_off" : "maintenance"), code));
        long cpu = data.getLong("fcpu"), external = data.getLong("fexternal");
        rows.add(Row.text(com.covalent.ifn.factory.FactoryNumbers.BOARD_CPU, (cpu - external) + " + " + external + " = " + cpu + " CU/t"));
        if (data.contains("fcpuIssue")) rows.add(Row.text("CPU", data.getString("fcpuIssue")));
        long memoryTotal = data.getLong("fmemTotal");
        long memoryUsed = data.getLong("fmemUsed");
        if (memoryTotal > 0L) {
            double ratio = memoryUsed / (double) memoryTotal;
            rows.add(Row.bar(label("ram"), GogglesPanel.bytes(memoryUsed) + " / " + GogglesPanel.bytes(memoryTotal),
                    ratio, GogglesPanel.memoryColor(ratio)));
        } else {
            rows.add(Row.text(label("ram"), label("no_memory_cards")));
        }

        long storageTotal = data.getLong("fstoTotal");
        long storageUsed = data.getLong("fstoUsed");
        if (storageTotal > 0L) {
            double ratio = storageUsed / (double) storageTotal;
            rows.add(Row.bar(label("storage"), GogglesPanel.bytes(storageUsed) + " / " + GogglesPanel.bytes(storageTotal),
                    ratio, GogglesPanel.storageColor(ratio)));
        } else {
            rows.add(Row.text(label("storage"), label("no_cells")));
        }

        String address = data.getString("faddr");
        if (!data.getBoolean("factoryDevice")) rows.add(Row.text(label("controller_lan"), address.isEmpty() ? label("unassigned") : address));
        String lan = data.getString("flan");
        if (details) {
            rows.add(Row.text("LAN", lan.isEmpty() ? label("unset") : lan));
            rows.add(Row.text(label("ram_parts"), "1 KiB + " + GogglesPanel.bytes(Math.max(0, memoryTotal - com.covalent.ifn.factory.FactoryNumbers.ONBOARD_BYTES))));
            rows.add(Row.text("IO", data.getInt("fio") + " /tick"));
        }

        if (data.getBoolean("frouter")) {
            boolean grid = data.getBoolean("frouterGrid");
            boolean online = data.getBoolean("frouterOnline");
            String parent = online ? label("connected") : (grid ? label("offline_channel_or_ip") : label("no_uplink_cable"));
            rows.add(Row.text(label("parent_network"), parent));
            String routerAddress = data.getString("frouterAddr");
            if (!routerAddress.isEmpty()) {
                rows.add(Row.text(label("parent_ip"), routerAddress));
            }
            String deny = data.getString("frouterDeny");
            if (!deny.isEmpty()) {
                rows.add(Row.text(label("uplink_issue"), denyText(deny)));
            }
        }

        int busChannelsUsed = data.getInt("fbusChannelsUsed");
        int busChannels = data.getInt("fbusChannels");
        int busSlotsUsed = data.getInt("fbusSlotsUsed");
        long busRouterSlots = data.getLong("fbusRouterSlots");
        String bus = label("channels") + busChannelsUsed + "/" + busChannels + label("uplink")
                + busSlotsUsed + "/" + busRouterSlots;
        if (data.getBoolean("fbusOverflow")) {
            bus += label("over_limit");
        }
        rows.add(Row.text(label("factory_bus"), bus));

        int side = data.getInt("fside");
        if (side > 0 && details) {
            rows.add(Row.muted(label("structure"), label("4_2_2_floor") + side + "×" + side + label("volume") + side + "×" + data.getInt("factoryHeight") + "×" + side));
        }
    }

    private static void driveRows(CompoundTag data, List<Row> rows) {
        long total = data.getLong("driveTotal");
        long used = data.getLong("driveUsed");
        if (total > 0L) {
            double ratio = used / (double) total;
            rows.add(Row.bar(label("storage"), GogglesPanel.bytes(used) + " / " + GogglesPanel.bytes(total),
                    ratio, GogglesPanel.storageColor(ratio)));
        } else if (data.getInt("driveUsedSlots") > 0) {
            rows.add(Row.text(label("storage"), label("size_unavailable")));
        } else {
            rows.add(Row.text(label("storage"), label("no_cells")));
        }
        rows.add(Row.text(label("slots"), data.getInt("driveUsedSlots") + " / " + data.getInt("driveSlots")));
        int disks = data.getInt("driveDisks");
        if (disks > 0) {
            rows.add(Row.text(label("factory_disks"), disks + label("disks")));
        }

        if (data.getBoolean("factoryDevice") || data.getBoolean("pooledDevice")) return;
        String address = data.getString("ip");
        if (data.getBoolean("addressingEnabled"))
            rows.add(Row.text(label("ip_address"), address.isEmpty() ? label("unassigned") : address));
        String subnet = firstNonEmpty(data.getString("subnet"), data.getString("driveFixedLan"));
        if (!subnet.isEmpty()) {
            rows.add(Row.text(label("subnet"), subnet));
        }
        if (data.contains("gateway")) {
            rows.add(Row.text(label("gateway"), data.getString("gateway")));
        }
    }

    private static void dhcpRows(CompoundTag data, List<Row> rows) {
        String address = data.getString("dhcpAddr");
        rows.add(Row.text(label("ip_address"), address.isEmpty() ? label("unassigned") : address));
        String subnet = data.getString("dhcpSubnet");
        rows.add(Row.text(label("subnet"), subnet.isEmpty() ? label("no_root_server") : subnet));
        rows.add(Row.text(label("address_pools"), data.getString("dhcpPools")));
        rows.add(Row.text(label("reservations"), data.getString("dhcpReserved")));
        rows.add(Row.text(label("exclusions"), data.getString("dhcpExcluded")));

        int leases = data.getInt("dhcpLeases");
        int capacity = data.getInt("dhcpCapacity");
        String leaseText;
        if (data.getBoolean("dhcpFactory")) {
            leaseText = leases + label("dynamic_leases");
            rows.add(Row.muted(label("status"), label("factory_module_bus") + data.getInt("fbusDevices") + label("devices")));
        } else if (capacity > 0) {
            leaseText = leases + " / " + capacity;
        } else {
            leaseText = leases + label("unlimited");
        }
        rows.add(Row.text(label("leases"), leaseText));
    }

    private static void floorRows(CompoundTag data, List<Row> rows) {
        if (data.contains("factoryProblem")) {
            rows.add(Row.text(label("factory_floor"), label("invalid_floor") + data.getString("factoryProblem")));
            return;
        }
        int side = data.getInt("factorySide");
        rows.add(Row.text(label("factory_floor"), side + "×" + side + " @ " + data.getString("factoryMin")));
        rows.add(Row.text(label("work_area"), side + "×" + data.getInt("factoryHeight") + "×" + side + "（" + (side * data.getInt("factoryHeight") * side) + label("blocks")));
    }

    private static void genericRows(Minecraft mc, BlockPos pos, CompoundTag data, List<Row> rows) {
        if (data.getBoolean("plainCable")) {
            rows.add(Row.text(label("root_server"), rootText(data)));
            rows.add(Row.text(label("subnet"), data.contains("subnet") ? data.getString("subnet") : label("none")));
            rows.add(Row.text(label("channel_label"), data.getInt("usedChannels") + " / " + data.getInt("maxChannels")));
            return;
        }
        boolean details = mc.player.isShiftKeyDown();
        if (data.contains("controllerIp")) {
            rows.add(Row.text(label("controller_ip"), data.getString("controllerIp")));
        } else if (data.getBoolean("addressingEnabled") && !data.getBoolean("pooledDevice")
                && !data.contains("clusterIp") && !data.getBoolean("controller")) {
            rows.add(Row.text(label("device_ip"), data.contains("ip") ? data.getString("ip") : label("unassigned")));
        }

        int dups = data.getInt("dups");
        if (dups > 1) {
            rows.add(Row.text(label("ip_conflict"), label("used_by") + dups + label("device_suffix")));
        }
        if (details && data.contains("gateway")) {
            rows.add(Row.text(label("gateway"), data.getString("gateway")));
        }
        if ((details || data.getBoolean("authority")) && data.contains("subnet")) {
            rows.add(Row.text(label("subnet"), data.getString("subnet")));
        }
        if (details && data.contains("rootPos")) rows.add(Row.text(label("root_server"), rootText(data)));
        if (data.getBoolean("needsChannel") && (details || !data.getBoolean("channel")))
            rows.add(Row.text(label("channel_label"), data.getBoolean("channel") ? label("yes") : label("none")));
        if (data.contains("factoryCoreAddr")) rows.add(Row.text(label("core_ip"), data.getString("factoryCoreAddr")));


        if (data.getBoolean("authority")) {
            rows.add(Row.text(label("local_lease"), Integer.toString(data.getInt("leases"))));
        }
        if (data.contains("wirelessConnected")) {
            rows.add(Row.text(label("wireless_card"), label(data.getBoolean("wirelessConnected") ? "connected" : "standby")));
        }
        if (data.contains("deny") && (details || data.getString("deny").equals("not_leased"))) {
            rows.add(Row.text(label("reason"), denyText(data.getString("deny"))));
        }
        var state = mc.level.getBlockState(pos);
        boolean router = state.getBlock() instanceof com.covalent.ifn.block.NetworkRouterBlock;
        if (router || state.getBlock() instanceof com.covalent.ifn.block.NetworkSwitchBlock) {
            if (router) rows.add(Row.text(label("mode"), Component.translatable(
                    data.getBoolean("routing") ? "gui.ifn.router.routed" : "gui.ifn.router.bridge").getString()));
            rows.add(Row.text(label("lan_channels"), data.getInt("lanUsed") + " / " + data.getInt("lanCapacity")));
            if (data.contains("radius")) {
                int radius = data.getInt("radius");
                rows.add(Row.text(label("radius"), radius == Integer.MAX_VALUE ? "∞" : radius + " m"));
            }
            net.minecraft.core.Direction front = state.getValue(
                    com.covalent.ifn.block.NetworkRouterBlock.FACING);
            if (mc.hitResult instanceof BlockHitResult hit) {
                rows.add(Row.text(label("port"), hit.getDirection() == front ? label("wan_uplink") : label("lan")));
            }
        }
    }

    private static String label(String key) {
        return Component.translatable("goggles.ifn." + key).getString();
    }

    private static String firstNonEmpty(String first, String second) {
        if (first != null && !first.isEmpty()) {
            return first;
        }
        return second == null ? "" : second;
    }

    private static String rootText(CompoundTag data) {
        if (!data.contains("rootPos")) {
            return label("none");
        }
        BlockPos root = BlockPos.of(data.getLong("rootPos"));
        return "(" + root.getX() + ", " + root.getY() + ", " + root.getZ() + ")";
    }

    private static String denyText(String key) {
        return switch (key) {
            case "no_ip" -> label("missing_ip_address");
            case "not_leased" -> label("ip_and_lease_differ");
            case "conflict" -> label("ip_conflict");
            case "no_authority" -> label("no_address_authority");
            case "protocol_conflict" -> Component.translatable("ifn.jade.deny.protocol_conflict").getString();
            default -> key;
        };
    }

    private NetworkGogglesOverlay() {
    }
}
