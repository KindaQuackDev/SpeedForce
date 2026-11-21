package com.speedforce.power;

import com.speedforce.config.SpeedForceConfig;
import net.minecraft.world.entity.player.Player;

/** Side-neutral checks for passive speedster abilities (used by mixins on both client and server). */
public final class SpeedsterAbilities {
    /** Powered up, not sneaking, and actually moving at or above the water-running speed (200 m/s by default). */
    public static boolean canRunOnWater(Player player) {
        if (player.isShiftKeyDown() || player.isSpectator()) return false;
        double minSpeed = SpeedForceConfig.getOr(SpeedForceConfig.WATER_RUNNING_MIN_SPEED, 200.0);
        if (minSpeed <= 0) return false;
        if (!SpeedStates.get(player).active()) return false;
        return SpeedMotion.of(player).metersPerSecond() >= minSpeed;
    }

    /**
     * Phasing (currently part of the Vibration ability): while powered up with Vibration on, a speedster passes
     * horizontally through blocks. Floors and ceilings still stop them.
     */
    public static boolean canPhase(Player player) {
        if (player.isSpectator()) return false;
        SpeedData data = SpeedStates.get(player);
        return data.active() && data.has(SpeedAbility.VIBRATION);
    }

    private SpeedsterAbilities() {}
}
