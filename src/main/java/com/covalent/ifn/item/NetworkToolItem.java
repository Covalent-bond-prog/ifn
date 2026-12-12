package com.covalent.ifn.item;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import com.covalent.ifn.block.RootControllerUnitBlockEntity;
import com.covalent.ifn.client.ClientUi;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.RootServerDetector;
import com.covalent.ifn.net.AddressAuthority;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
            if (level.getBlockEntity(pos) instanceof RootControllerUnitBlockEntity) {
                ClientUi.openNetworkTool(pos);
            }
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }

        BlockEntity target = level.getBlockEntity(pos);
        if (target instanceof AddressAuthority) {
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
        int ip;
        try {
            ip = DeviceAddress.parse(pending);
        } catch (IllegalArgumentException e) {
            player.sendSystemMessage(Component.literal("[IFN] " + e.getMessage()).withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        BlockEntity target = level.getBlockEntity(pos);
        if (target == null) {
            return InteractionResult.FAIL;
        }
        IGrid grid = findGrid(level, pos);
        if (grid == null || !ChannelGate.addressingEnabled(grid)) {
            player.sendSystemMessage(Component.literal("[IFN] 这台设备没接在能发地址的网络上")
                    .withStyle(ChatFormatting.RED));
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
        DeviceAddress old = target.getData(IfnAttachments.DEVICE_ADDRESS);
        long mac = old.present() ? old.mac() : DeviceAddress.randomMac();
        if (!authority.lease(mac, ip)) {
            if (authority.leases().isConflicted(ip)) com.covalent.ifn.IfnAdvancement.IP_CONFLICT.award(player);
            grid.getPathingService().repath();
            player.sendSystemMessage(Component.literal("[IFN] 地址 " + DeviceAddress.text(ip)
                            + " 已被占用，或这一段的地址已经发满").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        DeviceAddress assigned = new DeviceAddress(ip, authority.prefixLength(), authority.gatewayOf(ip), mac);
        target.setData(IfnAttachments.DEVICE_ADDRESS, assigned);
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

    private static IGrid findGrid(Level level, BlockPos pos) {
        BlockEntity self = level.getBlockEntity(pos);
        if (self instanceof IInWorldGridNodeHost host) {
            for (Direction direction : Direction.values()) {
                IGridNode node = host.getGridNode(direction);
                if (node != null && node.getGrid() != null) {
                    return node.getGrid();
                }
            }
        }
        for (Direction direction : Direction.values()) {
            if (level.getBlockEntity(pos.relative(direction)) instanceof IInWorldGridNodeHost host) {
                IGridNode node = host.getGridNode(direction.getOpposite());
                if (node != null && node.getGrid() != null) {
                    return node.getGrid();
                }
            }
        }
        return null;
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
