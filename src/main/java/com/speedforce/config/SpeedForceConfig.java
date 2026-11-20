package com.speedforce.config;

import com.speedforce.power.SpeedLevels;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Common (gameplay) config. Lives in {@code config/speedforce-common.toml}. */
public final class SpeedForceConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_LEVEL;
    public static final ModConfigSpec.DoubleValue STEP_HEIGHT_BONUS;
    public static final ModConfigSpec.DoubleValue SAFE_FALL_BONUS;
    public static final ModConfigSpec.DoubleValue ATTACK_SPEED_BONUS_AT_TOP;
    public static final ModConfigSpec.DoubleValue HUNGER_AT_TOP;
    public static final ModConfigSpec.DoubleValue WATER_RUNNING_MIN_SPEED;
    public static final ModConfigSpec.DoubleValue COLLISION_DAMAGE;
    public static final ModConfigSpec.DoubleValue COLLISION_MIN_SPEED;
    public static final ModConfigSpec.BooleanValue RELAX_MOVEMENT_CHECK;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("speed");
        MAX_LEVEL = b.comment("Highest selectable speed level. Level " + SpeedLevels.MACH_1_LEVEL + " = Mach 1, "
                        + SpeedLevels.MACH_2_LEVEL + " = Mach 2, " + SpeedLevels.MACH_3_LEVEL + " = Mach 3 (the maximum).")
                .defineInRange("maxLevel", SpeedLevels.MAX_LEVEL, 1, SpeedLevels.MAX_LEVEL);
        b.pop();

        b.push("abilities");
        STEP_HEIGHT_BONUS = b.comment("Extra step height while super speed is on, so you can run up full blocks.")
                .defineInRange("stepHeightBonus", 0.5, 0.0, 4.0);
        SAFE_FALL_BONUS = b.comment("Extra blocks you can fall without damage while super speed is on.")
                .defineInRange("safeFallBonus", 12.0, 0.0, 256.0);
        ATTACK_SPEED_BONUS_AT_TOP = b.comment("Attack speed bonus (fraction of base) at the top level; scales down with level.")
                .defineInRange("attackSpeedBonusAtTop", 1.5, 0.0, 10.0);
        HUNGER_AT_TOP = b.comment("Food exhaustion per tick while sprinting at the top level; scales down with level. 0 disables.")
                .defineInRange("hungerAtTop", 0.06, 0.0, 1.0);
        WATER_RUNNING_MIN_SPEED = b.comment("Actual speed (m/s) needed to run across water. 0 disables water running.")
                .defineInRange("waterRunningMinSpeed", 200.0, 0.0, 2000.0);
        COLLISION_DAMAGE = b.comment("Damage dealt to hostile mobs you run through at or above collisionMinSpeed. 0 disables.")
                .defineInRange("collisionDamage", 50.0, 0.0, 1000.0);
        COLLISION_MIN_SPEED = b.comment("Actual speed (m/s) needed for collision damage. 343 = Mach 1 (supersonic).")
                .defineInRange("collisionMinSpeed", 343.0, 0.0, 2000.0);
        RELAX_MOVEMENT_CHECK = b.comment("Stop the server's 'moved too quickly' check rubber-banding active speedsters (multiplayer).")
                .define("relaxMovementCheck", true);
        b.pop();

        SPEC = b.build();
    }

    public static <T> T getOr(ModConfigSpec.ConfigValue<T> value, T fallback) {
        return SPEC.isLoaded() ? value.get() : fallback;
    }

    private SpeedForceConfig() {}
}
