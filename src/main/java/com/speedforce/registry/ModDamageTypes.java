package com.speedforce.registry;

import com.speedforce.SpeedForce;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

/**
 * Data-driven damage types ({@code data/speedforce/damage_type/}). Overdose behaves like magic damage (ignores armour,
 * no knockback, via the vanilla tags in {@code data/minecraft/tags/damage_type/}) but has its own death message,
 * "{@code <player> overdosed}".
 */
public final class ModDamageTypes {
    /** Velocity 9 doses. */
    public static final ResourceKey<DamageType> OVERDOSE = ResourceKey.create(Registries.DAMAGE_TYPE, SpeedForce.id("overdose"));

    public static DamageSource overdose(Entity victim) {
        return victim.damageSources().source(OVERDOSE);
    }

    private ModDamageTypes() {}
}
