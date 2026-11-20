package com.speedforce.power;

import com.speedforce.config.SpeedForceConfig;
import net.minecraft.world.entity.player.Player;

/** Side-neutral checks for passive speedster abilities (used by mixins on both client and server). */
public final class SpeedsterAbilities {
    /** Sprinting, not sneaking, powered up and at or above the configured level: skims across water. */
    public static boolean canRunOnWater(Player player) {
        if (!player.isSprinting() || player.isShiftKeyDown() || player.isSpectator()) return false;
        int minLevel = SpeedForceConfig.getOr(SpeedForceConfig.WATER_RUNNING_MIN_LEVEL, 3);
        if (minLevel <= 0) return false;
        SpeedData data = SpeedStates.get(player);
        return data.active() && data.level() >= minLevel;
    }

    private SpeedsterAbilities() {}
}
