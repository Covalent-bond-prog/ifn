package com.covalent.ifn.item;

import com.covalent.ifn.IfnMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Comparator;

@EventBusSubscriber(modid = IfnMod.MODID)
public final class NetworkBookEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, IfnMod.MODID);
    private static final ResourceLocation WEIGHT_ID = ComputerNetworksItem.WEIGHT.location();
    private static final double WEIGHT_PENALTY = -0.2;
    public static final DeferredHolder<MobEffect, MobEffect> STORM = EFFECTS.register("link_storm",
            () -> new Slowdown(0xff8426, ComputerNetworksItem.LINK_STORM.location(), -0.35));
    public static final DeferredHolder<MobEffect, MobEffect> WEIGHT = EFFECTS.register("weight_of_knowledge",
            () -> new Slowdown(0x79549b, WEIGHT_ID, WEIGHT_PENALTY));

    private static final class Slowdown extends MobEffect {
        Slowdown(int color, ResourceLocation id, double amount) {
            super(MobEffectCategory.HARMFUL, color);
            addAttributeModifier(Attributes.MOVEMENT_SPEED, id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
    }

    private static int level(ItemStack stack, ResourceKey<Enchantment> key) {
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(key)) return entry.getIntValue();
        }
        return 0;
    }

    @SubscribeEvent
    public static void onAttributes(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof ComputerNetworksItem && level(stack, ComputerNetworksItem.WEIGHT) == 0) {
            event.addModifier(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "heavy_book"),
                            WEIGHT_PENALTY, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), EquipmentSlotGroup.HAND);
        }
    }

    public static boolean ranged(ItemStack stack) {
        return stack.getItem() instanceof ProjectileWeaponItem || stack.getItem() instanceof TridentItem;
    }

    @SubscribeEvent
    public static void onUse(LivingEntityUseItemEvent.Start event) {
        if (ranged(event.getItem()) && event.getEntity().hasEffect(STORM)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickItem event) {
        if (ranged(event.getItemStack()) && event.getEntity().hasEffect(STORM)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    public static void onHit(LivingEntity attacker, LivingEntity target, ItemStack book, float damage) {
        int ticks = level(book, ComputerNetworksItem.LINK_STORM);
        if (ticks > 0 && target.isAlive() && target.addEffect(new MobEffectInstance(STORM, ticks), attacker)) {
            if (ranged(target.getUseItem())) target.stopUsingItem();
        }
        if (target.isAlive() && level(book, ComputerNetworksItem.WEIGHT) > 0) {
            target.addEffect(new MobEffectInstance(WEIGHT, 60), attacker);
        }

        int broadcast = level(book, ComputerNetworksItem.BROADCAST);
        if (broadcast == 0 || damage <= 0 || !(target.level() instanceof ServerLevel level)) return;
        var source = attacker instanceof Player player ? level.damageSources().playerAttack(player)
                : level.damageSources().mobAttack(attacker);
        var nearby = level.getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(32),
                mob -> mob != target && mob != attacker && mob.isAlive() && target.distanceToSqr(mob) <= 32 * 32
                        && (mob instanceof Enemy || mob.getTarget() == attacker)
                        && !attacker.isAlliedTo(mob) && attacker.canAttack(mob));
        nearby.sort(Comparator.comparingDouble(mob -> target.distanceToSqr(mob)));
        for (int i = 0; i < Math.min(3, nearby.size()); i++) {
            nearby.get(i).hurt(source, damage * broadcast * 0.2F);
        }
    }

    private NetworkBookEffects() {}
}
