package com.speedforce.power;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable speedster state.
 *
 * @param speedster permanently bonded to the Speed Force
 * @param active    whether super speed is currently switched on
 * @param level     selected speed level, {@code 1..SpeedLevels.MAX_LEVEL}; remembered while inactive
 * @param color     lightning colour
 * @param abilities bitmask of enabled {@link SpeedAbility toggleable abilities}
 */
public record SpeedData(boolean speedster, boolean active, int level, LightningColor color, int abilities) {
    public static final SpeedData DEFAULT = new SpeedData(false, false, 1, LightningColor.ORANGE, SpeedAbility.defaults());

    /** Abilities are saved by name so their order can change without corrupting saves. */
    private static final Codec<Integer> ABILITIES_CODEC = Codec.STRING.listOf().xmap(names -> {
        int mask = 0;
        for (String name : names) {
            SpeedAbility ability = SpeedAbility.byName(name);
            if (ability != null) mask |= ability.bit();
        }
        return mask;
    }, mask -> {
        List<String> names = new ArrayList<>();
        for (SpeedAbility ability : SpeedAbility.values()) {
            if ((mask & ability.bit()) != 0) names.add(ability.id());
        }
        return names;
    });

    public static final Codec<SpeedData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("speedster", false).forGetter(SpeedData::speedster),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(SpeedData::active),
            Codec.INT.optionalFieldOf("level", 1).forGetter(SpeedData::level),
            LightningColor.CODEC.optionalFieldOf("color", LightningColor.ORANGE).forGetter(SpeedData::color),
            ABILITIES_CODEC.optionalFieldOf("abilities", SpeedAbility.defaults()).forGetter(SpeedData::abilities)
    ).apply(i, SpeedData::new));

    public SpeedData {
        level = SpeedLevels.clamp(level);
        if (color == null) color = LightningColor.ORANGE;
        if (!speedster) active = false;
    }

    public SpeedData withSpeedster(boolean value) {
        return new SpeedData(value, active, level, color, abilities);
    }

    public SpeedData withActive(boolean value) {
        return new SpeedData(speedster, value, level, color, abilities);
    }

    public SpeedData withLevel(int value) {
        return new SpeedData(speedster, active, value, color, abilities);
    }

    public SpeedData withColor(LightningColor value) {
        return new SpeedData(speedster, active, level, value, abilities);
    }

    public boolean has(SpeedAbility ability) {
        return (abilities & ability.bit()) != 0;
    }

    public SpeedData withAbility(SpeedAbility ability, boolean enabled) {
        int mask = enabled ? abilities | ability.bit() : abilities & ~ability.bit();
        return new SpeedData(speedster, active, level, color, mask);
    }

    /** Current effective level: 0 when powered down. */
    public int effectiveLevel() {
        return active ? level : 0;
    }
}
