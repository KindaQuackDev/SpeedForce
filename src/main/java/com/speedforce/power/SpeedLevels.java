package com.speedforce.power;

import com.speedforce.config.SpeedForceConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Quantized speed tiers. Multipliers come from the common config so servers can tune them. */
public final class SpeedLevels {
    public static final int MAX_LEVEL = 10;

    /**
     * Default total movement-speed multipliers per level. Vanilla sprinting is ~5.6 m/s, so level 10 is ~150 m/s
     * (~540 km/h). Going much higher outruns chunk loading.
     */
    public static final double[] DEFAULT_MULTIPLIERS = {1.5, 2.0, 3.0, 4.5, 6.5, 9.0, 12.0, 16.0, 21.0, 27.0};

    public static int clamp(int level) {
        return Mth.clamp(level, 1, MAX_LEVEL);
    }

    /** Total movement speed multiplier at the given level (1.0 at level 0). */
    public static double multiplier(int level) {
        if (level <= 0) return 1.0;
        return SpeedForceConfig.multiplier(clamp(level));
    }

    /** 0..1 progress through the tiers, handy for scaling effects. */
    public static float fraction(int level) {
        return Mth.clamp(level / (float) MAX_LEVEL, 0f, 1f);
    }

    public static Component name(int level) {
        return Component.translatable("speedforce.level." + clamp(level));
    }

    private SpeedLevels() {}
}
