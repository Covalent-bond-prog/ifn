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
import net.minecraft.world.entity.EquipmentSlot;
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
        shown = candidate = null;
        cachedState = null;
        data = cachedData = null;
        lastPos = null;
        frameTime = 0;
        opacity = 0;
    }

    private static Display target(Minecraft mc, long now) {
        if (!(mc.player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof NetworkGogglesItem)
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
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
            rows.add(Row.text("集成工厂", "未成型"));

        if (data.contains("deviceState")) rows.add(Row.text("状态", DeviceStatus.component(data).getString()));
        if (data.contains("clusterFormed")) rows.add(Row.text("多方块结构",
                data.getBoolean("clusterFormed") ? "已成型" : "未成型"));
        if (data.contains("clusterPos")) rows.add(Row.text("结构入口", data.getString("clusterPos")));
        if (data.contains("clusterIp")) rows.add(Row.text("入口 IP", data.getString("clusterIp")));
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
                rows.add(Row.text("WAN IP", data.contains("ip") ? data.getString("ip") : "未分配"));
                rows.add(Row.text("上行槽", data.getInt("fbusSlotsUsed") + " / " + data.getInt("fbusRouterSlots")));
                if (data.contains("deny")) rows.add(Row.text("父网拒因", denyText(data.getString("deny"))));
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
                if (data.getBoolean("factoryFormed")) rows.add(Row.text("集成工厂", "已成型"));
                if (data.getBoolean("factoryFormed") && data.contains("factorySide")) {
                    int side = data.getInt("factorySide");
                    rows.add(Row.muted("形状", "4×2×2 · 地板 " + side + "×" + side
                            + " · 体积 " + side + "×8×" + side));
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
        rows.add(Row.text("已用池位 / 上限", used + " / " + data.getInt("poolBudget")));
        if (demand > used) rows.add(Row.text("等待接入的池位", String.valueOf(demand - used)));
    }

    private static void cableRows(CompoundTag data, List<Row> rows) {
        String controller = data.getString("cableController");
        rows.add(Row.text("工厂控制器", controller.isEmpty() ? "未绑定" : controller));
        if (data.contains("cableRemaining")) {
            rows.add(Row.text("剩余频道",
                    data.getInt("cableRemaining") + " / " + data.getInt("cableChannels")));
        }
    }

    private static void pooledDeviceRows(CompoundTag data, List<Row> rows) {
        boolean inPool = data.getBoolean("pooledDeviceInPool");
        if (data.contains("poolControllerPos")) rows.add(Row.text("池化控制器", data.getString("poolControllerPos")));
        rows.add(Row.text("池化状态", inPool ? "已计入池" : "未计入池"));
        poolSlots(data, rows);
        String sharedIp = data.getString("poolSharedIp");
        if (!sharedIp.isEmpty()) {
            rows.add(Row.text("共享池 IP", sharedIp));
        }
    }

    private static void poolControllerRows(CompoundTag data, List<Row> rows) {
        rows.add(Row.text("连接卡槽位", data.getInt("poolSlotsFilled") + " / 9"));
        rows.add(Row.text("在线 / 已绑定", data.getInt("poolConnected") + " / " + data.getInt("poolConnectors")));
        rows.add(Row.text("主网 IP", data.contains("ip") ? data.getString("ip") : "未分配"));
        poolSlots(data, rows);
    }

    private static void poolConnectorRows(CompoundTag data, List<Row> rows) {
        poolSlots(data, rows);
        rows.add(Row.text("池连接", net.minecraft.network.chat.Component.translatable("gui.ifn.pool.state." + data.getString("poolReason")).getString()));
        if (!data.getString("poolSharedIp").isEmpty()) rows.add(Row.text("共享池 IP", data.getString("poolSharedIp")));
        boolean bound = data.getBoolean("poolConnectorBound");
        rows.add(Row.text("绑定池头", bound ? data.getString("poolControllerPos") : "未绑定（在野）"));
    }

    private static void factoryDeviceRows(CompoundTag data, List<Row> rows) {
        String address = data.getString("factoryAddr");
        rows.add(Row.text("工厂 LAN 地址", address.isEmpty() ? (data.getBoolean("factoryNeedsAddress") ? "等待工厂 DHCP" : "仅占频道") : address));
        if (data.contains("factoryCoreAddr")) rows.add(Row.text("核心 IP", data.getString("factoryCoreAddr")));
        if (data.contains("factoryMac")) rows.add(Row.text("网卡", data.getString("factoryMac")));

        rows.add(Row.text("设备频道", String.valueOf(data.getInt("factoryChannels"))));
    }

    private static void factoryRows(CompoundTag data, List<Row> rows, boolean details) {
        long memoryTotal = data.getLong("fmemTotal");
        long memoryUsed = data.getLong("fmemUsed");
        if (memoryTotal > 0L) {
            double ratio = memoryUsed / (double) memoryTotal;
            rows.add(Row.bar("内存", GogglesPanel.bytes(memoryUsed) + " / " + GogglesPanel.bytes(memoryTotal),
                    ratio, GogglesPanel.memoryColor(ratio)));
        } else {
            rows.add(Row.text("内存", "未插内存卡"));
        }

        long storageTotal = data.getLong("fstoTotal");
        long storageUsed = data.getLong("fstoUsed");
        if (storageTotal > 0L) {
            double ratio = storageUsed / (double) storageTotal;
            rows.add(Row.bar("存储", GogglesPanel.bytes(storageUsed) + " / " + GogglesPanel.bytes(storageTotal),
                    ratio, GogglesPanel.storageColor(ratio)));
        } else {
            rows.add(Row.text("存储", "没有存储单元"));
        }

        String address = data.getString("faddr");
        if (!data.getBoolean("factoryDevice")) rows.add(Row.text("控制器 LAN", address.isEmpty() ? "未分配" : address));
        String lan = data.getString("flan");
        if (details) {
            rows.add(Row.text("LAN", lan.isEmpty() ? "未配置" : lan));
            rows.add(Row.text("IO", data.getInt("fio") + " /tick"));
        }

        if (data.getBoolean("frouter")) {
            boolean grid = data.getBoolean("frouterGrid");
            boolean online = data.getBoolean("frouterOnline");
            String parent = online ? "已连接" : (grid ? "已接入，但未上线（缺频道或地址）" : "未连接（路由器没有贴父网线缆）");
            rows.add(Row.text("父网", parent));
            String routerAddress = data.getString("frouterAddr");
            if (!routerAddress.isEmpty()) {
                rows.add(Row.text("父网地址", routerAddress));
            }
            String deny = data.getString("frouterDeny");
            if (!deny.isEmpty()) {
                rows.add(Row.text("父网拒因", denyText(deny)));
            }
        }

        int busChannelsUsed = data.getInt("fbusChannelsUsed");
        int busChannels = data.getInt("fbusChannels");
        int busSlotsUsed = data.getInt("fbusSlotsUsed");
        int busRouterSlots = data.getInt("fbusRouterSlots");
        String bus = "频道 " + busChannelsUsed + "/" + busChannels + " · 上行 "
                + busSlotsUsed + "/" + busRouterSlots;
        if (data.getBoolean("fbusOverflow")) {
            bus += "（超限）";
        }
        rows.add(Row.text("工厂总线", bus));

        int side = data.getInt("fside");
        if (side > 0 && details) {
            rows.add(Row.muted("形状", "4×2×2 · 地板 " + side + "×" + side + " · 体积 " + side + "×8×" + side));
        }
    }

    private static void driveRows(CompoundTag data, List<Row> rows) {
        long total = data.getLong("driveTotal");
        long used = data.getLong("driveUsed");
        if (total > 0L) {
            double ratio = used / (double) total;
            rows.add(Row.bar("存储", GogglesPanel.bytes(used) + " / " + GogglesPanel.bytes(total),
                    ratio, GogglesPanel.storageColor(ratio)));
        } else if (data.getInt("driveUsedSlots") > 0) {
            rows.add(Row.text("存储", "单元不报字节"));
        } else {
            rows.add(Row.text("存储", "没有存储单元"));
        }
        rows.add(Row.text("槽位", data.getInt("driveUsedSlots") + " / " + data.getInt("driveSlots")));
        int disks = data.getInt("driveDisks");
        if (disks > 0) {
            rows.add(Row.text("工厂盘", disks + " 块"));
        }

        if (data.getBoolean("factoryDevice") || data.getBoolean("pooledDevice")) return;
        String address = data.getString("ip");
        if (data.getBoolean("addressingEnabled"))
            rows.add(Row.text("地址", address.isEmpty() ? "未分配" : address));
        String subnet = firstNonEmpty(data.getString("subnet"), data.getString("driveFixedLan"));
        if (!subnet.isEmpty()) {
            rows.add(Row.text("网段", subnet));
        }
        if (data.contains("gateway")) {
            rows.add(Row.text("网关", data.getString("gateway")));
        }
    }

    private static void dhcpRows(CompoundTag data, List<Row> rows) {
        String address = data.getString("dhcpAddr");
        rows.add(Row.text("地址", address.isEmpty() ? "未分配" : address));
        String subnet = data.getString("dhcpSubnet");
        rows.add(Row.text("网段", subnet.isEmpty() ? "未接入根服务器" : subnet));
        rows.add(Row.text("地址池", data.getString("dhcpPools")));
        rows.add(Row.text("保留", data.getString("dhcpReserved")));
        rows.add(Row.text("排除", data.getString("dhcpExcluded")));

        int leases = data.getInt("dhcpLeases");
        int capacity = data.getInt("dhcpCapacity");
        String leaseText;
        if (data.getBoolean("dhcpFactory")) {
            leaseText = leases + " 个动态租约";
            rows.add(Row.muted("状态", "工厂模块（总线 " + data.getInt("fbusDevices") + " 设备）"));
        } else if (capacity > 0) {
            leaseText = leases + " / " + capacity;
        } else {
            leaseText = leases + " / 不限";
        }
        rows.add(Row.text("租约", leaseText));
    }

    private static void floorRows(CompoundTag data, List<Row> rows) {
        if (data.contains("factoryProblem")) {
            rows.add(Row.text("工厂地板", "不合法：" + data.getString("factoryProblem")));
            return;
        }
        int side = data.getInt("factorySide");
        rows.add(Row.text("工厂地板", side + "×" + side + " @ " + data.getString("factoryMin")));
        rows.add(Row.text("作业空间", side + "×8×" + side + "（" + (side * 8 * side) + " 格）"));
    }

    private static void genericRows(Minecraft mc, BlockPos pos, CompoundTag data, List<Row> rows) {
        if (data.getBoolean("plainCable")) {
            rows.add(Row.text("根服务器", rootText(data)));
            rows.add(Row.text("网段", data.contains("subnet") ? data.getString("subnet") : "无"));
            rows.add(Row.text("频道", data.getInt("usedChannels") + " / " + data.getInt("maxChannels")));
            return;
        }
        boolean details = mc.player.isShiftKeyDown();
        if (data.contains("controllerIp")) {
            rows.add(Row.text("整台 IP", data.getString("controllerIp")));
        } else if (data.getBoolean("addressingEnabled") && !data.getBoolean("pooledDevice")
                && !data.contains("clusterIp") && !data.getBoolean("controller")) {
            rows.add(Row.text("本机 IP", data.contains("ip") ? data.getString("ip") : "未分配"));
        }

        int dups = data.getInt("dups");
        if (dups > 1) {
            rows.add(Row.text("地址冲突", "同一个地址有 " + dups + " 台设备在用"));
        }
        if (details && data.contains("gateway")) {
            rows.add(Row.text("网关", data.getString("gateway")));
        }
        if ((details || data.getBoolean("authority")) && data.contains("subnet")) {
            rows.add(Row.text("网段", data.getString("subnet")));
        }
        if (details && data.contains("rootPos")) rows.add(Row.text("根服务器", rootText(data)));
        if (data.getBoolean("needsChannel") && (details || !data.getBoolean("channel")))
            rows.add(Row.text("频道", data.getBoolean("channel") ? "有" : "无"));
        if (data.contains("factoryCoreAddr")) rows.add(Row.text("核心 IP", data.getString("factoryCoreAddr")));
        if (data.contains("factoryMac")) rows.add(Row.text("网卡", data.getString("factoryMac")));

        if (data.getBoolean("authority")) {
            int capacity = data.getInt("capacity");
            rows.add(Row.text("本机租约", data.getInt("leases") + " / "
                    + (capacity <= 0 ? "∞" : String.valueOf(capacity))));
        }
        if (data.contains("deny") && (details || data.getString("deny").equals("not_leased"))) {
            rows.add(Row.text("拒绝原因", denyText(data.getString("deny"))));
        }
        var state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof com.covalent.ifn.block.NetworkRouterBlock router) {
            net.minecraft.core.Direction front = state.getValue(
                    com.covalent.ifn.block.NetworkRouterBlock.FACING);
            if (mc.hitResult instanceof BlockHitResult hit) {
                rows.add(Row.text("端口", hit.getDirection() == front ? "WAN 端（上联）" : "LAN 端"));
            }
        }
    }

    private static String firstNonEmpty(String first, String second) {
        if (first != null && !first.isEmpty()) {
            return first;
        }
        return second == null ? "" : second;
    }

    private static String rootText(CompoundTag data) {
        if (!data.contains("rootPos")) {
            return "无";
        }
        BlockPos root = BlockPos.of(data.getLong("rootPos"));
        return "(" + root.getX() + ", " + root.getY() + ", " + root.getZ() + ")";
    }

    private static String denyText(String key) {
        return switch (key) {
            case "no_ip" -> "缺少网络地址";
            case "not_leased" -> "地址与租约对不上";
            case "conflict" -> "地址冲突";
            case "no_authority" -> "网络里没有能发地址的设备";
            case "protocol_conflict" -> Component.translatable("ifn.jade.deny.protocol_conflict").getString();
            default -> key;
        };
    }

    private NetworkGogglesOverlay() {
    }
}
