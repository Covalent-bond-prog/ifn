package com.covalent.ifn.factory;

import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.IGridNode;
import appeng.me.GridNode;
import com.covalent.ifn.block.DhcpBlockEntity;
import com.covalent.ifn.block.FactoryControllerPanelBlockEntity;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.block.MemorySlotBlockEntity;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.net.DhcpConfig;
import com.covalent.ifn.net.DhcpPool;
import com.covalent.ifn.net.DhcpReservation;
import com.covalent.ifn.registry.IfnAttachments;
import com.covalent.ifn.registry.IfnBlocks;
import com.covalent.ifn.storage.CellStats;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

public final class FactoryStats {

    public static boolean append(CompoundTag data, Level level, BlockPos pos) {
        FactoryControllerPanelBlockEntity panel = FactoryMultiblock.masterPanel(level, pos);
        if (panel == null || !panel.formed() || panel.shape() == null) {
            return false;
        }
        FactoryShape shape = panel.shape();
        List<BlockPos> parts = FactoryPattern.parts(shape.origin(), shape.rotation());
        if (!contains(parts, pos)) {
            return false;
        }

        long memoryTotal = 0L;
        long memoryUsed = 0L;
        int ioPerTick = 0;
        String memoryTier = "-";
        int memoryCards = 0;
        IChestOrDrive drive = null;
        DhcpBlockEntity factoryDhcp = null;
        FactoryRouterBlockEntity router = null;

        for (BlockPos part : parts) {
            BlockEntity be = level.getBlockEntity(part);
            if (be instanceof MemorySlotBlockEntity slot) {
                long capacity = slot.capacityBytes();
                memoryTotal += capacity;
                if (capacity > 0L) {
                    memoryUsed += slot.usedBytes();
                    memoryCards += slot.cardCount();
                    memoryTier = slot.tierName();
                }
                ioPerTick += slot.ioPerTick();
            }
            if (drive == null && be instanceof IChestOrDrive chestOrDrive) {
                drive = chestOrDrive;
            }
            if (factoryDhcp == null
                    && level.getBlockState(part).getBlock() == IfnBlocks.FACTORY_DHCP.get()
                    && be instanceof DhcpBlockEntity dhcp) {
                factoryDhcp = dhcp;
            }
            if (router == null && be instanceof FactoryRouterBlockEntity factoryRouter) {
                router = factoryRouter;
            }
        }

        CellStats storage = drive == null ? CellStats.EMPTY : CellStats.of(drive);

        data.putBoolean("factoryStats", true);
        data.putLong("fmemTotal", memoryTotal);
        data.putLong("fmemUsed", memoryUsed);
        data.putString("fmemTier", memoryTier);
        data.putInt("fmemCards", memoryCards);
        data.putInt("fio", ioPerTick);
        data.putInt("fcpu", 0);
        data.putLong("fstoTotal", storage.totalBytes);
        data.putLong("fstoUsed", storage.usedBytes);
        data.putInt("fstoSlots", storage.usedSlots);
        data.putInt("fstoDisks", storage.factoryDisks);
        data.putInt("fside", shape.floorSide());
        data.putBoolean("fdhcp", factoryDhcp != null);
        data.putString("faddr", factoryDhcp == null ? "" : FactoryNumbers.controllerAddressText());
        data.putString("flan", factoryDhcp == null ? "" : FactoryNumbers.subnetText());

        data.putBoolean("frouter", router != null);
        if (router != null) {
            IGridNode node = router.getMainNode().getNode();
            data.putBoolean("frouterGrid", node != null && node.getGrid() != null);
            DeviceAddress routerAddress = router.getData(IfnAttachments.DEVICE_ADDRESS);
            data.putString("frouterAddr", routerAddress.present() ? routerAddress.ipText() : "");
            String deny = "";
            if (node instanceof GridNode gridNode) {
                ChannelGate.Deny reason = ChannelGate.reason(gridNode);
                if (reason != ChannelGate.Deny.NONE) {
                    deny = reason.name().toLowerCase();
                }
            }
            data.putString("frouterDeny", deny);
            data.putBoolean("frouterOnline", node != null && node.isPowered()
                    && node.meetsChannelRequirements() && deny.isEmpty());
        }

        FactoryBus bus = panel.bus();
        data.putInt("fbusDevices", bus.members().size());
        data.putInt("fbusChannels", FactoryBus.CHANNELS);
        data.putInt("fbusChannelsUsed", bus.channelsUsed());
        data.putInt("fbusRouterSlots", bus.routerSlots());
        data.putInt("fbusSlotsUsed", bus.slotsUsed());
        data.putBoolean("fbusOverflow", bus.overflow());
        return true;
    }

    public static void drive(CompoundTag data, BlockEntity be) {
        IChestOrDrive chestOrDrive = be instanceof IChestOrDrive drive ? drive : null;
        CellStats stats = chestOrDrive != null ? CellStats.of(chestOrDrive) : CellStats.ofNeoEco(be);
        if (stats == null) {
            return;
        }
        data.putBoolean("driveStats", true);
        data.putLong("driveTotal", stats.totalBytes);
        data.putLong("driveUsed", stats.usedBytes);
        data.putInt("driveSlots", stats.slots);
        data.putInt("driveUsedSlots", stats.usedSlots);
        data.putInt("driveDisks", stats.factoryDisks);
        data.putBoolean("driveFactory", be.getBlockState().getBlock() == IfnBlocks.FACTORY_DRIVE.get());
        if (be.getBlockState().getBlock() == IfnBlocks.FACTORY_DRIVE.get()) {
            data.putString("driveFixedAddr", FactoryNumbers.driveAddressText());
            data.putString("driveFixedLan", FactoryNumbers.subnetText());
        }
    }

    public static void dhcp(CompoundTag data, DhcpBlockEntity dhcp, boolean factory) {
        DhcpConfig config = dhcp.config();
        data.putBoolean("dhcpStats", true);
        data.putBoolean("dhcpFactory", factory);
        data.putInt("dhcpLeases", dhcp.leaseCount());
        data.putInt("dhcpCapacity", factory ? 0 : dhcp.leaseCapacity());

        if (factory) {
            data.putString("dhcpAddr", FactoryNumbers.dhcpAddressText());
            data.putString("dhcpSubnet", FactoryNumbers.subnetText());
            data.putString("dhcpPools", config.pools().isEmpty()
                    ? FactoryNumbers.defaultPoolText()
                    : joinPools(config.pools()));
            data.putString("dhcpReserved", fixedReservationsText(config.reservations()));
            data.putString("dhcpExcluded", excludedText(config.excluded()));
            return;
        }

        DeviceAddress address = dhcp.getData(IfnAttachments.DEVICE_ADDRESS);
        String subnet = dhcp.subnetText();
        data.putString("dhcpAddr", address.present() ? address.ipText() : "");
        data.putString("dhcpSubnet", subnet);
        data.putString("dhcpPools", config.pools().isEmpty()
                ? defaultPoolText(subnet)
                : joinPools(config.pools()));
        data.putString("dhcpReserved", reservationText(config.reservations()));
        data.putString("dhcpExcluded", excludedText(config.excluded()));
    }

    private static String joinPools(List<DhcpPool> pools) {
        StringBuilder builder = new StringBuilder();
        for (DhcpPool pool : pools) {
            if (!builder.isEmpty()) {
                builder.append("，");
            }
            builder.append(pool.text());
        }
        return builder.toString();
    }

    private static String defaultPoolText(String subnet) {
        if (subnet == null || subnet.isEmpty()) {
            return "未接入根服务器，不分配地址";
        }
        try {
            int slash = subnet.indexOf('/');
            int base = DeviceAddress.parse(slash < 0 ? subnet : subnet.substring(0, slash));
            return DeviceAddress.text(base | 0x64) + " – " + DeviceAddress.text(base | 0xFE);
        } catch (IllegalArgumentException e) {
            return ".100 – .254";
        }
    }

    private static String reservationText(List<DhcpReservation> reservations) {
        if (reservations.isEmpty()) {
            return "0 条";
        }
        StringBuilder builder = new StringBuilder(reservations.size() + " 条");
        int shown = 0;
        for (DhcpReservation reservation : reservations) {
            if (shown >= 2) {
                break;
            }
            builder.append(shown == 0 ? "（" : "，")
                    .append(DeviceAddress.text(reservation.ip()))
                    .append(" ← ")
                    .append(DeviceAddress.macText(reservation.mac()));
            shown++;
        }
        if (reservations.size() > shown) {
            builder.append("…");
        }
        return builder.append("）").toString();
    }

    private static String fixedReservationsText(List<DhcpReservation> reservations) {
        String fixed = "固定 .1–.6（6 个）";
        if (reservations.isEmpty()) {
            return fixed;
        }
        return fixed + " + " + reservations.size() + " 条自配";
    }

    private static String excludedText(List<Integer> excluded) {
        if (excluded.isEmpty()) {
            return "0 个";
        }
        List<String> texts = new ArrayList<>();
        for (int ip : excluded) {
            if (texts.size() >= 2) {
                break;
            }
            texts.add(DeviceAddress.text(ip));
        }
        String joined = String.join("，", texts);
        return excluded.size() > texts.size() ? joined + "…" : joined;
    }

    private static boolean contains(List<BlockPos> parts, BlockPos pos) {
        for (BlockPos part : parts) {
            if (part.equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private FactoryStats() {
    }
}
