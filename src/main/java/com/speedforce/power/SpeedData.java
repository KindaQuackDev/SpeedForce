package com.speedforce.power;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Immutable speedster state.
 *
 * @param speedster permanently bonded to the Speed Force (granted by consuming the Philosopher's Stone)
 * @param active    whether super speed is currently switched on
 * @param level     selected speed level, {@code 1..SpeedLevels.MAX_LEVEL}; remembered while inactive
 * @param color     lightning colour
 */
public record SpeedData(boolean speedster, boolean active, int level, LightningColor color) {
    public static final SpeedData DEFAULT = new SpeedData(false, false, 1, LightningColor.ORANGE);

    public static final Codec<SpeedData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("speedster", false).forGetter(SpeedData::speedster),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(SpeedData::active),
            Codec.INT.optionalFieldOf("level", 1).forGetter(SpeedData::level),
            LightningColor.CODEC.optionalFieldOf("color", LightningColor.ORANGE).forGetter(SpeedData::color)
    ).apply(i, SpeedData::new));

    public SpeedData {
        level = SpeedLevels.clamp(level);
        if (color == null) color = LightningColor.ORANGE;
        if (!speedster) active = false;
    }

    public SpeedData withSpeedster(boolean value) {
        return new SpeedData(value, active, level, color);
    }

    public SpeedData withActive(boolean value) {
        return new SpeedData(speedster, value, level, color);
    }

    public SpeedData withLevel(int value) {
        return new SpeedData(speedster, active, value, color);
    }

    public SpeedData withColor(LightningColor value) {
        return new SpeedData(speedster, active, level, value);
    }

    /** Current effective level: 0 when powered down. */
    public int effectiveLevel() {
        return active ? level : 0;
    }
}
