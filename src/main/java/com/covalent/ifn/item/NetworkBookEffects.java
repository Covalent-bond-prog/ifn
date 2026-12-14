package com.covalent.ifn.item;

import com.covalent.ifn.IfnAdvancement;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.registry.IfnAttachments;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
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
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@EventBusSubscriber(modid = IfnMod.MODID)
public final class NetworkBookEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, IfnMod.MODID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, IfnMod.MODID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STORM_GLYPH =
            PARTICLES.register("storm_glyph", () -> new SimpleParticleType(false));
    private static final ResourceLocation WEIGHT_ID = ComputerNetworksItem.WEIGHT.location();
    private static final int STORM_TICKS_PER_LEVEL = 10;
    private static final double WEIGHT_PENALTY = -0.2;
    public static final DeferredHolder<MobEffect, MobEffect> STORM = EFFECTS.register("link_storm",
            () -> new Slowdown(0xff8426, ComputerNetworksItem.LINK_STORM.location(), -0.35));
    public static final DeferredHolder<MobEffect, MobEffect> WEIGHT = EFFECTS.register("weight_of_knowledge",
            () -> new Slowdown(0x79549b, WEIGHT_ID, WEIGHT_PENALTY));

    private static final class Slowdown extends MobEffect {
        Slowdown(int color, ResourceLocation id, double amount) {
            super(MobEffectCategory.HARMFUL, color);
            addAttributeModifier(Attributes.MOVEMENT_SPEED, id, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ignored -> amount);
        }
    }

    private static int level(ItemStack stack, ResourceKey<Enchantment> key) {
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(key)) return entry.getIntValue();
        }
        return 0;
    }

    private static boolean isHeavyBook(ItemStack stack) {
        return stack.getItem() instanceof ComputerNetworksItem && level(stack, ComputerNetworksItem.WEIGHT) == 0;
    }

    @SubscribeEvent
    public static void onEquip(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSlot().getType() == EquipmentSlot.Type.HAND
                && isHeavyBook(event.getTo()) && !isHeavyBook(event.getFrom())) {
            IfnAdvancement.WEIGHT_OF_KNOWLEDGE.award(player);
        }
    }

    @SubscribeEvent
    public static void onAttributes(ItemAttributeModifierEvent event) {
        if (isHeavyBook(event.getItemStack())) {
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

    public static int strike(LivingEntity attacker, LivingEntity target, int enchantment, int minimumAmplifier) {
        MobEffectInstance current = target.getEffect(STORM);
        int amplifier = minimumAmplifier;
        if (current != null) {
            if (enchantment == 0) {
                Integer stored = target.getExistingDataOrNull(IfnAttachments.STORM_ENCHANTMENT);
                enchantment = stored == null
                        ? Math.max(1, Math.ceilDiv(current.getDuration(), STORM_TICKS_PER_LEVEL))
                        : stored;
            }
            amplifier = Math.max(minimumAmplifier, Math.min(254, current.getAmplifier() + 1));
            if (target.isAlive()) {
                ((LinkStormTarget) target).ifn$detonate(attacker, current.getAmplifier() + 1);
            }
        }
        if (enchantment <= 0 || !target.isAlive()) return amplifier;

        var storm = new MobEffectInstance(STORM, enchantment * STORM_TICKS_PER_LEVEL, amplifier, false, false, true);
        target.forceAddEffect(storm, attacker);
        if (target.getEffect(STORM) == storm) {
            target.setData(IfnAttachments.STORM_OWNER, new LinkStormDamage.Owner(attacker.getUUID(), attacker.getName()));
            if (attacker instanceof ServerPlayer player && target != attacker) {
                IfnAdvancement.BIG_HEAD.award(player);
            }
            Integer previous = target.getExistingDataOrNull(IfnAttachments.STORM_ENCHANTMENT);
            if (previous == null || previous != enchantment) {
                target.setData(IfnAttachments.STORM_ENCHANTMENT, enchantment);
            }
            if (ranged(target.getUseItem())) target.stopUsingItem();
        }
        return amplifier;
    }

    public static List<Mob> onHit(LivingEntity attacker, LivingEntity target, ItemStack book, float damage) {
        int enchantment = level(book, ComputerNetworksItem.LINK_STORM);
        int amplifier = strike(attacker, target, enchantment, 0);
        if (target.isAlive() && level(book, ComputerNetworksItem.WEIGHT) > 0
                && target.addEffect(new MobEffectInstance(WEIGHT, 60), attacker) && target instanceof ServerPlayer player) {
            IfnAdvancement.WEIGHT_OF_KNOWLEDGE.award(player);
        }

        int broadcast = level(book, ComputerNetworksItem.BROADCAST);
        if (broadcast == 0 || damage <= 0 || !(target.level() instanceof ServerLevel level)) return List.of();
        var source = attacker instanceof Player player ? level.damageSources().playerAttack(player)
                : level.damageSources().mobAttack(attacker);
        var nearby = level.getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(32),
                mob -> mob != target && mob != attacker && mob.isAlive() && target.distanceToSqr(mob) <= 32 * 32
                        && (mob instanceof Enemy || mob.getTarget() == attacker)
                        && !attacker.isAlliedTo(mob) && attacker.canAttack(mob));
        nearby.sort(Comparator.comparingDouble(mob -> target.distanceToSqr(mob)));
        var recipients = new ArrayList<Mob>(3);
        for (int i = 0; i < Math.min(3, nearby.size()); i++) {
            Mob other = nearby.get(i);
            if (((LinkStormTarget) other).ifn$bookHit(source, () -> other.hurt(source, damage * broadcast * 0.2F))) {
                strike(attacker, other, enchantment, amplifier);
                recipients.add(other);
            }
        }
        return recipients;
    }

    private NetworkBookEffects() {}
}
