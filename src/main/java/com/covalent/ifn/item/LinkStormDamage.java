package com.covalent.ifn.item;

import com.covalent.ifn.registry.IfnAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

public final class LinkStormDamage extends DamageSource {
    public record Owner(UUID id, Component name) {
        public static final Owner UNKNOWN = new Owner(new UUID(0, 0), Component.empty());
        public static final Codec<Owner> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Owner::id),
                ComponentSerialization.CODEC.fieldOf("name").forGetter(Owner::name)
        ).apply(instance, Owner::new));
    }

    private final Component attackerName;

    public LinkStormDamage(ServerLevel world, LivingEntity attacker, Owner owner) {
        super(world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.INDIRECT_MAGIC),
                null, attacker);
        Component savedName = owner == null ? null : owner.name();
        attackerName = attacker == null ? savedName : attacker.getDisplayName();
    }

    public static LivingEntity resolveOwner(ServerLevel world, LivingEntity target) {
        Owner owner = target.getExistingDataOrNull(IfnAttachments.STORM_OWNER);
        if (owner == null) return target.getLastHurtByMob();
        if (world.getEntity(owner.id()) instanceof LivingEntity entity) return entity;
        return world.getServer().getPlayerList().getPlayer(owner.id());
    }

    @Override
    public Component getLocalizedDeathMessage(LivingEntity victim) {
        if (attackerName == null) {
            return Component.translatable("death.attack.ifn.link_storm.unknown", victim.getDisplayName());
        }
        return Component.translatable("death.attack.ifn.link_storm", victim.getDisplayName(), attackerName);
    }
}
