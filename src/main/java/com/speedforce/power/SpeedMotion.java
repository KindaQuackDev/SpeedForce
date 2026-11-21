package com.speedforce.power;

import com.speedforce.registry.ModAttachments;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Measured movement of a player, tracked on both sides every tick (transient attachment, never saved). Abilities that
 * depend on how fast you are <em>actually</em> going (e.g. water running) read this rather than
 * the selected level.
 */
public final class SpeedMotion {
    /** Position at the end of the previous tick (null until the first tick). */
    public Vec3 lastPos;
    /** Position at the end of the tick before that, i.e. the start of this tick's movement. */
    public Vec3 prevPos;
    /** Distance moved this tick, in blocks. 0 after a teleport. */
    public double raw;
    /** Smoothed speed in blocks per tick. */
    public double speed;

    /** Phase key held (client: local key state; server: last value the client sent; other clients: replicated). */
    public boolean phaseHeld;
    /** Still inside blocks after phasing: keeps phasing (no suffocation, no push-out) until clear, even if released. */
    public boolean phasingInside;
    /** Feet height when the speedster last entered blocks: they can't sink below it while inside them. */
    public double phaseLaneY = Double.NaN;

    public double metersPerSecond() {
        return speed * 20.0;
    }

    public static SpeedMotion of(Player player) {
        return player.getData(ModAttachments.MOTION);
    }

    /** Call once per tick after the player has moved. */
    public static SpeedMotion update(Player player) {
        SpeedMotion motion = of(player);
        Vec3 pos = player.position();
        motion.prevPos = motion.lastPos;
        double raw = motion.lastPos == null ? 0 : pos.distanceTo(motion.lastPos);
        // Anything far beyond the fastest legitimate move at the current level is a teleport/respawn.
        double maxLegit = SpeedLevels.speedMps(Math.max(1, SpeedStates.get(player).effectiveLevel())) / 20.0 * 1.8 + 2.0;
        if (raw > maxLegit) {
            raw = 0;
            motion.prevPos = pos;
        }
        motion.raw = raw;
        motion.speed += (raw - motion.speed) * 0.5;
        motion.lastPos = pos;
        return motion;
    }
}
