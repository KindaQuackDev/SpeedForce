package com.speedforce.client.fx;

import com.speedforce.client.sound.SpeedLoopSound;
import com.speedforce.power.SpeedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Per-speedster client-side effect state (one per visible player). */
public final class SpeedsterFx {
    public static final int TRAIL_LENGTH = 24;

    public final int entityId;
    /** Recent foot positions, newest first. */
    public final List<Vec3> trail = new ArrayList<>(TRAIL_LENGTH + 1);
    public Vec3 lastPos;
    /** Distance moved in the last tick, blocks. */
    public double lastStep;
    /** Smoothed speed in blocks per tick. */
    public double speed;
    public boolean moving;
    /** Body currently overlaps blocks (phasing through a wall). */
    public boolean insideBlocks;
    /** Shaking this tick: phasing through blocks, or (red) the idle vibration visual while standing still. */
    public boolean vibrating;
    /** Horizontal unit direction of travel (last meaningful one). */
    public Vec3 direction = new Vec3(0, 0, 1);
    public SpeedData lastState;
    /** Highest Mach barrier already broken in the current run (0 = none). */
    public int boomTier;
    public int slowTicks;
    public SpeedLoopSound runLoop;
    public SpeedLoopSound windLoop;
    public int idleTicks;
    /** Remaining ticks of the current unstable-crackle burst. */
    public int burstTicks;
    /** Unstable crackle: drifting instability level, current burst strength, and a pending second strike. */
    public float instability = 0.3f;
    public float burstPower;
    public int echoTicks;
    /** Vibration hum (speedsters with the VIBRATION trait). */
    public SpeedLoopSound vibrationLoop;

    SpeedsterFx(int entityId) {
        this.entityId = entityId;
    }

    public boolean isActive() {
        return lastState != null && lastState.active();
    }

    public int level() {
        return lastState == null ? 0 : lastState.effectiveLevel();
    }
}
