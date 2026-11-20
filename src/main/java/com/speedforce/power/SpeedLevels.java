package com.speedforce.power;

import com.speedforce.config.SpeedForceConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Speed levels, defined by the top sprint speed they give (m/s). Steps are fine-grained (~14% apart below Mach 1,
 * ~7-9% above it) and land exactly on Mach 1, 2 and 3, which are the only levels with titles.
 */
public final class SpeedLevels {
    /** Vanilla sprinting speed on flat ground, m/s; the movement-speed attribute scales this linearly. */
    public static final double SPRINT_MPS = 5.612;
    public static final double MACH_MPS = 343.0;

    public static final int MACH_1_LEVEL = 30;
    public static final int MACH_2_LEVEL = 38;
    public static final int MACH_3_LEVEL = 44;
    public static final int MAX_LEVEL = MACH_3_LEVEL;

    private static final double FIRST_LEVEL_MPS = 8.0;
    private static final double[] SPEEDS = buildTable();

    private static double[] buildTable() {
        double[] speeds = new double[MAX_LEVEL];
        for (int level = 1; level <= MAX_LEVEL; level++) {
            double v;
            if (level <= MACH_1_LEVEL) {
                v = FIRST_LEVEL_MPS * Math.pow(MACH_MPS / FIRST_LEVEL_MPS, (level - 1) / (double) (MACH_1_LEVEL - 1));
            } else if (level <= MACH_2_LEVEL) {
                v = MACH_MPS * Math.pow(2.0, (level - MACH_1_LEVEL) / (double) (MACH_2_LEVEL - MACH_1_LEVEL));
            } else {
                v = 2 * MACH_MPS * Math.pow(1.5, (level - MACH_2_LEVEL) / (double) (MACH_3_LEVEL - MACH_2_LEVEL));
            }
            speeds[level - 1] = Math.round(v);
        }
        return speeds;
    }

    /** Clamp to the absolute level range (server config may cap it lower, see {@link #maxLevel()}). */
    public static int clamp(int level) {
        return Mth.clamp(level, 1, MAX_LEVEL);
    }

    /** Highest level this server allows. */
    public static int maxLevel() {
        return Mth.clamp(SpeedForceConfig.getOr(SpeedForceConfig.MAX_LEVEL, MAX_LEVEL), 1, MAX_LEVEL);
    }

    /** Top sprint speed at this level in m/s (0 when powered down). */
    public static double speedMps(int level) {
        return level <= 0 ? 0 : SPEEDS[clamp(level) - 1];
    }

    /** Total movement speed multiplier at the given level (1.0 at level 0). */
    public static double multiplier(int level) {
        return level <= 0 ? 1.0 : speedMps(level) / SPRINT_MPS;
    }

    /** 0..1 position of this level on a log scale from the first level to Mach 3. */
    public static float fraction(int level) {
        return level <= 0 ? 0f : effectFactor(speedMps(level) / 20.0);
    }

    /**
     * 0..1 intensity for visual/audio effects at an actual speed in blocks per tick. Logarithmic, so effects keep
     * building all the way from a jog to Mach 3 instead of maxing out early.
     */
    public static float effectFactor(double blocksPerTick) {
        double mps = blocksPerTick * 20.0;
        if (mps <= 4.0) return 0f;
        return (float) Mth.clamp(Math.log(mps / 4.0) / Math.log(3 * MACH_MPS / 4.0), 0.0, 1.0);
    }

    /** Mach number (1, 2 or 3) if this level is exactly a Mach level, else 0. */
    public static int machOf(int level) {
        return switch (level) {
            case MACH_1_LEVEL -> 1;
            case MACH_2_LEVEL -> 2;
            case MACH_3_LEVEL -> 3;
            default -> 0;
        };
    }

    /** "Mach 2" for Mach levels, otherwise "Level 17". */
    public static Component title(int level) {
        int mach = machOf(level);
        return mach > 0 ? Component.translatable("speedforce.mach." + mach)
                : Component.translatable("speedforce.level", level);
    }

    private SpeedLevels() {}
}
