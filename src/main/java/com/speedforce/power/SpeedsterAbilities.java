package com.speedforce.power;

import com.speedforce.config.SpeedForceConfig;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;

/** Side-neutral checks for passive speedster abilities (used by mixins on both client and server). */
public final class SpeedsterAbilities {
    /** Powered up, not sneaking, and actually moving at or above the water-running speed (80 m/s by default). */
    public static boolean canRunOnWater(Player player) {
        if (player.isShiftKeyDown() || player.isSpectator()) return false;
        double minSpeed = SpeedForceConfig.getOr(SpeedForceConfig.WATER_RUNNING_MIN_SPEED, 80.0);
        if (minSpeed <= 0) return false;
        if (!SpeedStates.get(player).active()) return false;
        return SpeedMotion.of(player).runningMetersPerSecond() >= minSpeed;
    }

    /**
     * Whether the speedster can run across this fluid: water at the water-running speed, and lava at the same speed
     * but only with Fire Resistance.
     */
    public static boolean canRunOnFluid(Player player, FluidState fluid) {
        if (fluid.is(FluidTags.WATER)) return canRunOnWater(player);
        if (fluid.is(FluidTags.LAVA)) return player.hasEffect(MobEffects.FIRE_RESISTANCE) && canRunOnWater(player);
        return false;
    }

    /**
     * Phasing: while powered up and holding the phase key, a speedster passes horizontally through blocks (see
     * {@link PhaseCollision}). Floors and ceilings still stop them. Once inside, phasing continues until they are
     * clear of blocks, even if the key is released, so letting go mid-wall never suffocates them.
     */
    public static boolean canPhase(Player player) {
        if (player.isSpectator()) return false;
        if (!SpeedStates.get(player).active()) return false;
        SpeedMotion motion = SpeedMotion.of(player);
        return motion.phaseHeld || motion.phasingInside;
    }

    private SpeedsterAbilities() {}
}
