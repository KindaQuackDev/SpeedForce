package com.speedforce.client.fx;

import com.speedforce.power.LightningColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * One short-lived, jagged lightning arc. Points are either world-space (trail bolts, left hanging in the air behind a
 * runner) or relative to the owning entity (body arcs that crackle around the speedster and move with them).
 */
public final class LightningBolt {
    public final Vec3[] points;
    public final float halfWidth;
    public final int maxAge;
    /** Entity this bolt is attached to, or -1 for a world-space bolt. */
    public final int attachedTo;
    /** Speedster that produced this bolt (used to keep trail lightning behind them), or -1. */
    public final int ownerId;
    public final LightningColor color;
    public final long seed;
    public int age;

    public LightningBolt(Vec3[] points, float halfWidth, int maxAge, int attachedTo, int ownerId, LightningColor color, long seed) {
        this.points = points;
        this.halfWidth = halfWidth;
        this.maxAge = maxAge;
        this.attachedTo = attachedTo;
        this.ownerId = ownerId;
        this.color = color;
        this.seed = seed;
    }

    public boolean isDead() {
        return age >= maxAge;
    }

    /** 0..1 brightness at the given (partial) age, with the characteristic lightning flicker. */
    public float brightness(float partialTick) {
        float life = 1f - Mth.clamp((age + partialTick) / maxAge, 0f, 1f);
        // Deterministic per-tick flicker: some ticks the bolt "re-strikes" brighter, some it dims.
        long h = (seed ^ (age * 0x9E3779B97F4A7C15L)) * 0xBF58476D1CE4E5B9L;
        float flicker = ((h >>> 60) & 3) == 0 ? 0.45f : 1f;
        return (float) Math.pow(life, 0.6) * flicker;
    }

    // ------------------------------------------------------------------ geometry helpers

    /**
     * Midpoint displacement: every iteration splits each segment and kicks the midpoint sideways by up to
     * {@code roughness * segmentLength}, giving the self-similar zig-zag of real lightning.
     */
    public static Vec3[] jagged(List<Vec3> control, RandomSource random, float roughness, int iterations) {
        List<Vec3> pts = new ArrayList<>(control);
        for (int it = 0; it < iterations; it++) {
            List<Vec3> next = new ArrayList<>(pts.size() * 2);
            for (int i = 0; i < pts.size() - 1; i++) {
                Vec3 a = pts.get(i);
                Vec3 b = pts.get(i + 1);
                next.add(a);
                Vec3 dir = b.subtract(a);
                double len = dir.length();
                if (len < 1.0E-4) continue;
                Vec3 offset = randomPerpendicular(dir.scale(1.0 / len), random).scale(len * roughness * (random.nextDouble() * 2 - 1));
                next.add(a.add(b).scale(0.5).add(offset));
            }
            next.add(pts.get(pts.size() - 1));
            pts = next;
        }
        return pts.toArray(new Vec3[0]);
    }

    static Vec3 randomPerpendicular(Vec3 unitDir, RandomSource random) {
        Vec3 r = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
        Vec3 perp = r.subtract(unitDir.scale(r.dot(unitDir)));
        double l = perp.length();
        return l < 1.0E-5 ? new Vec3(0, 1, 0) : perp.scale(1.0 / l);
    }

    static Vec3 randomUnit(RandomSource random) {
        Vec3 v = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
        double l = v.length();
        return l < 1.0E-5 ? new Vec3(0, 1, 0) : v.scale(1.0 / l);
    }
}
