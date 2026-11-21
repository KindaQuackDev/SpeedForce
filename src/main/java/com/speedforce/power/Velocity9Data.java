package com.speedforce.power;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Per-player Velocity 9 state, saved with the player.
 *
 * @param tempTicks ticks of temporary Speed Force left; {@code 0} when the player's powers (if any) are not borrowed
 *                  from Velocity 9
 * @param doses     Velocity 9 doses taken since the player last died; each one hurts more than the last
 */
public record Velocity9Data(int tempTicks, int doses) {
    public static final Velocity9Data DEFAULT = new Velocity9Data(0, 0);

    public static final Codec<Velocity9Data> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("temp_ticks", 0).forGetter(Velocity9Data::tempTicks),
            Codec.INT.optionalFieldOf("doses", 0).forGetter(Velocity9Data::doses)
    ).apply(i, Velocity9Data::new));

    public Velocity9Data {
        tempTicks = Math.max(0, tempTicks);
        doses = Math.max(0, doses);
    }

    /** Whether the player's current speed powers are temporary, borrowed from Velocity 9. */
    public boolean temporary() {
        return tempTicks > 0;
    }

    public Velocity9Data withTempTicks(int value) {
        return new Velocity9Data(value, doses);
    }

    public Velocity9Data withDoses(int value) {
        return new Velocity9Data(tempTicks, value);
    }
}
