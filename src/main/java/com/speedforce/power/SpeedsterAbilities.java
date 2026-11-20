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

    private SpeedsterAbilities() {}
}
