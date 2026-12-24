package com.covalent.ifn.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.util.Optional;
import java.util.function.Predicate;

public class NetworkGogglesItem extends Item implements Equipable {

    private static final Predicate<Player> WORN_AS_CURIO = curioCheck();

    public static boolean isWorn(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof NetworkGogglesItem
                || WORN_AS_CURIO.test(player);
    }

    private static Predicate<Player> curioCheck() {
        if (!ModList.get().isLoaded("curios")) return player -> false;
        try {
            var inventory = Class.forName("top.theillusivec4.curios.api.CuriosApi")
                    .getMethod("getCuriosInventory", LivingEntity.class);
            var equipped = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler")
                    .getMethod("isEquipped", Predicate.class);
            Predicate<ItemStack> goggles = stack -> stack.getItem() instanceof NetworkGogglesItem;
            return player -> {
                try {
                    var handler = ((Optional<?>) inventory.invoke(null, player)).orElse(null);
                    return handler != null && Boolean.TRUE.equals(equipped.invoke(handler, goggles));
                } catch (ReflectiveOperationException | LinkageError unavailable) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException | LinkageError incompatible) {
            com.mojang.logging.LogUtils.getLogger().warn("Curios goggles integration unavailable", incompatible);
            return player -> false;
        }
    }

    public NetworkGogglesItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        player.setItemSlot(EquipmentSlot.HEAD, stack.copy());
        player.setItemInHand(hand, head);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
