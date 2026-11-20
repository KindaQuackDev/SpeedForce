package com.speedforce.power;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Immutable speedster state.
 *
 * @param active whether super speed is currently switched on
 * @param level  selected speed level, {@code 1..SpeedLevels.MAX_LEVEL}; remembered while inactive
 * @param color  lightning colour
 */
public record SpeedData(boolean active, int level, LightningColor color) {
    public static final SpeedData DEFAULT = new SpeedData(false, 1, LightningColor.ORANGE);

    public static final Codec<SpeedData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("active", false).forGetter(SpeedData::active),
            Codec.INT.optionalFieldOf("level", 1).forGetter(SpeedData::level),
            LightningColor.CODEC.optionalFieldOf("color", LightningColor.ORANGE).forGetter(SpeedData::color)
    ).apply(i, SpeedData::new));

    public SpeedData {
        level = SpeedLevels.clamp(level);
        if (color == null) color = LightningColor.ORANGE;
    }

    public SpeedData withActive(boolean value) {
        return new SpeedData(value, level, color);
    }

    public SpeedData withLevel(int value) {
        return new SpeedData(active, value, color);
    }

    /** Current effective level: 0 when powered down. */
    public int effectiveLevel() {
        return active ? level : 0;
    }
}
