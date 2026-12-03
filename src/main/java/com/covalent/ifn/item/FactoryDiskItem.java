package com.covalent.ifn.item;

import appeng.util.InteractionUtil;
import com.covalent.ifn.registry.IfnItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Supplier;

public class FactoryDiskItem extends Item {

    private static final String UUID_KEY = "ifn:disk_uuid";

    private final long capacity;

    private final Supplier<Item> component;

    public FactoryDiskItem(long capacity, Supplier<Item> component, Properties properties) {
        super(properties);
        this.capacity = capacity;
        this.component = component;
    }

    public long capacity() {
        return capacity;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack disk = player.getItemInHand(hand);
        if (!InteractionUtil.isInAlternateUseMode(player)) return InteractionResultHolder.pass(disk);
        if (!level.isClientSide) {
            if (!disk.getComponentsPatch().isEmpty()) {
                player.displayClientMessage(Component.translatable("message.ifn.factory_disk.keep_volume"), true);
            } else {
                disk.shrink(1);
                ItemStack part = component.get().getDefaultInstance();
                if (disk.isEmpty()) player.setItemInHand(hand, part);
                else player.getInventory().placeItemBackInInventory(part);
                player.getInventory().placeItemBackInInventory(IfnItems.FACTORY_DISK_HOUSING.get().getDefaultInstance());
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        return player == null ? InteractionResult.PASS
                : use(context.getLevel(), player, context.getHand()).getResult();
    }

    @Nullable
    public static UUID id(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID(UUID_KEY) ? tag.getUUID(UUID_KEY) : null;
    }

    public static UUID ensureId(ItemStack stack) {
        UUID existing = id(stack);
        if (existing != null) {
            return existing;
        }
        UUID created = UUID.randomUUID();
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putUUID(UUID_KEY, created);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return created;
    }
}
