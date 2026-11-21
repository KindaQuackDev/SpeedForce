package com.speedforce.power;

import com.speedforce.config.SpeedForceConfig;
import net.minecraft.world.entity.player.Player;

/** Side-neutral checks for passive speedster abilities (used by mixins on both client and server). */
public final class SpeedsterAbilities {
    /** Powered up, not sneaking, and actually moving at or above the water-running speed (80 m/s by default). */
    public static boolean canRunOnWater(Player player) {
        if (player.isShiftKeyDown() || player.isSpectator()) return false;
        double minSpeed = SpeedForceConfig.getOr(SpeedForceConfig.WATER_RUNNING_MIN_SPEED, 80.0);
        if (minSpeed <= 0) return false;
        if (!SpeedStates.get(player).active()) return false;
        return SpeedMotion.of(player).metersPerSecond() >= minSpeed;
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
