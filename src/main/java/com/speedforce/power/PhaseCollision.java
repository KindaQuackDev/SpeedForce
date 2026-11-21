package com.speedforce.power;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Movement resolution for a phasing speedster: walls (X/Z) are passed through, floors and ceilings are not.
 * <p>
 * Vanilla's collision sweep ignores any block the body already overlaps, so naively dropping horizontal collision
 * lets a speedster sink: one small dip (a trapdoor, farmland, a path block, a gap under a wall) puts their feet below
 * the surrounding ground, which they then overlap and fall straight through, running on inside the floor. Two rules
 * stop that:
 * <ol>
 *   <li><b>Lift:</b> when the destination overlaps a block whose top is within a step (at least one block) of the
 *       feet, and there is room to stand on it, step up onto it, so the speedster climbs out of dips and onto low
 *       ground instead of running into it;</li>
 *   <li><b>Lane:</b> while inside blocks they can't fall below the height they entered at, so a gap under a wall
 *       doesn't drop them into the ground on the far side. Jumping inside a wall is fine; gravity brings them back
 *       down to the lane.</li>
 * </ol>
 */
public final class PhaseCollision {
    private static final double EPSILON = 1.0E-7;

    /** Whether {@code box} overlaps any block collision shape (touching doesn't count). */
    public static boolean overlapsBlocks(Entity entity, AABB box) {
        return entity.level().getBlockCollisions(entity, box.deflate(EPSILON)).iterator().hasNext();
    }

    /**
     * Resolves {@code movement} for a phasing entity. {@code laneY} is the lowest feet height allowed while inside
     * blocks (NaN for none).
     */
    public static Vec3 resolve(Entity entity, Vec3 movement, double laneY) {
        AABB box = entity.getBoundingBox();
        AABB moved = box.move(movement.x, 0, movement.z);

        double lift = liftOnto(entity, moved);
        double dy;
        if (lift > 0 && movement.y < lift) {
            dy = lift;
        } else {
            dy = movement.y == 0 ? 0
                    : Entity.collideBoundingBox(entity, new Vec3(0, movement.y, 0), moved, entity.level(), List.of()).y;
        }

        if (dy < 0 && !Double.isNaN(laneY) && overlapsBlocks(entity, moved.move(0, dy, 0))) {
            // Only ever stops a descent at the lane; never pushes upward.
            dy = Math.max(dy, Math.min(0, laneY - moved.minY));
        }
        return new Vec3(movement.x, dy, movement.z);
    }

    /**
     * How far to raise {@code box} to stand on top of the blocks its feet are in, or 0 if it shouldn't. Only blocks
     * whose top is within {@code max(1, step height)} of the feet count, and only if the raised box is clear (a wall
     * taller than that stays a wall and is phased through).
     */
    static double liftOnto(Entity entity, AABB box) {
        double reach = Math.max(1.0, entity.maxUpStep()) + 1.0E-4;
        double top = Double.NEGATIVE_INFINITY;
        for (VoxelShape shape : entity.level().getBlockCollisions(entity, box.deflate(EPSILON))) {
            for (AABB part : shape.toAabbs()) {
                if (!part.intersects(box)) continue;
                if (part.maxY > box.minY + EPSILON && part.maxY <= box.minY + reach) top = Math.max(top, part.maxY);
            }
        }
        if (top == Double.NEGATIVE_INFINITY) return 0;
        double lift = top - box.minY;
        return overlapsBlocks(entity, box.move(0, lift, 0)) ? 0 : lift;
    }

    private PhaseCollision() {}
}
