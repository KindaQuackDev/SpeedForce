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

    /**
     * Ticks after leaving the ground during which {@link #groundSpeed} still counts as the runner's speed. Air drag
     * bleeds most of a speedster's horizontal speed during even a short fall, so without this a runner who jumps or
     * drops onto water arrives too slow to stay on it, even though they get back to full speed a few ticks after
     * landing.
     */
    public static final int LANDING_GRACE_TICKS = 10;
    /** Smoothed speed (blocks per tick) the last time they were on the ground; held while airborne. */
    public double groundSpeed;
    /** Ticks of landing grace left: refilled every airborne tick, counts down once back on the ground. */
    public int landingGrace;

    /** Phase key held (client: local key state; server: last value the client sent; other clients: replicated). */
    public boolean phaseHeld;
    /** Still inside blocks after phasing: keeps phasing (no suffocation, no push-out) until clear, even if released. */
    public boolean phasingInside;
    /** Feet height when the speedster last entered blocks: they can't sink below it while inside them. */
    public double phaseLaneY = Double.NaN;

    public double metersPerSecond() {
        return speed * 20.0;
    }

    /**
     * The speed that decides running on water and lava (m/s): what they're doing now, or while airborne and just after
     * landing, the speed they left the ground at.
     */
    public double runningMetersPerSecond() {
        return Math.max(speed, landingGrace > 0 ? groundSpeed : 0) * 20.0;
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
        boolean teleported = raw > maxLegit;
        if (teleported) {
            raw = 0;
            motion.prevPos = pos;
        }
        motion.raw = raw;
        motion.speed += (raw - motion.speed) * 0.5;
        if (teleported) {
            // Teleported: don't carry the old run speed to wherever they landed.
            motion.groundSpeed = 0;
            motion.landingGrace = 0;
        } else if (player.onGround() || player.isInWater() || player.isInLava()) {
            if (motion.landingGrace > 0) {
                // Just landed: keep the take-off speed while they get back up to speed.
                motion.groundSpeed = Math.max(motion.groundSpeed, motion.speed);
                motion.landingGrace--;
            } else {
                motion.groundSpeed = motion.speed;
            }
        } else {
            motion.landingGrace = LANDING_GRACE_TICKS;
        }
        motion.lastPos = pos;
        return motion;
    }
}
