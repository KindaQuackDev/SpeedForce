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
    /** Smoothed speed in blocks per tick. */
    public double speed;
    /** Horizontal unit direction of travel (last meaningful one). */
    public Vec3 direction = new Vec3(0, 0, 1);
    public SpeedData lastState;
    public boolean boomArmed = true;
    public int boomCooldown;
    public int slowTicks;
    public SpeedLoopSound runLoop;
    public SpeedLoopSound windLoop;
    public int idleTicks;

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
