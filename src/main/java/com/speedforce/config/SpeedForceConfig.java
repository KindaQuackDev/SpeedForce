package com.speedforce.config;

import com.speedforce.power.SpeedLevels;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Common (gameplay) config. Lives in {@code config/speedforce-common.toml}. */
public final class SpeedForceConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.DoubleValue[] LEVEL_MULTIPLIERS = new ModConfigSpec.DoubleValue[SpeedLevels.MAX_LEVEL];
    public static final ModConfigSpec.DoubleValue STEP_HEIGHT_BONUS;
    public static final ModConfigSpec.DoubleValue SAFE_FALL_BONUS;
    public static final ModConfigSpec.DoubleValue ATTACK_SPEED_BONUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue HUNGER_PER_LEVEL;
    public static final ModConfigSpec.IntValue WATER_RUNNING_MIN_LEVEL;
    public static final ModConfigSpec.BooleanValue RELAX_MOVEMENT_CHECK;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Total movement speed multiplier for each quantized speed level.").push("speedLevels");
        for (int i = 0; i < SpeedLevels.MAX_LEVEL; i++) {
            LEVEL_MULTIPLIERS[i] = b.defineInRange("level" + (i + 1), SpeedLevels.DEFAULT_MULTIPLIERS[i], 1.0, 100.0);
        }
        b.pop();

        b.push("abilities");
        STEP_HEIGHT_BONUS = b.comment("Extra step height while super speed is on, so you can run up full blocks.")
                .defineInRange("stepHeightBonus", 0.5, 0.0, 4.0);
        SAFE_FALL_BONUS = b.comment("Extra blocks you can fall without damage while super speed is on.")
                .defineInRange("safeFallBonus", 12.0, 0.0, 256.0);
        ATTACK_SPEED_BONUS_PER_LEVEL = b.comment("Attack speed bonus per speed level (fraction of base).")
                .defineInRange("attackSpeedBonusPerLevel", 0.1, 0.0, 2.0);
        HUNGER_PER_LEVEL = b.comment("Food exhaustion per tick per speed level while sprinting with super speed. 0 disables.")
                .defineInRange("hungerPerLevel", 0.003, 0.0, 1.0);
        WATER_RUNNING_MIN_LEVEL = b.comment("Minimum speed level needed to sprint across water. 0 disables water running.")
                .defineInRange("waterRunningMinLevel", 3, 0, SpeedLevels.MAX_LEVEL);
        RELAX_MOVEMENT_CHECK = b.comment("Stop the server's 'moved too quickly' check rubber-banding active speedsters (multiplayer).")
                .define("relaxMovementCheck", true);
        b.pop();

        SPEC = b.build();
    }

    public static double multiplier(int level) {
        if (!SPEC.isLoaded()) return SpeedLevels.DEFAULT_MULTIPLIERS[level - 1];
        return LEVEL_MULTIPLIERS[level - 1].get();
    }

    public static <T> T getOr(ModConfigSpec.ConfigValue<T> value, T fallback) {
        return SPEC.isLoaded() ? value.get() : fallback;
    }

    private SpeedForceConfig() {}
}
