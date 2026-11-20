package com.speedforce.client.fx;

import com.speedforce.SpeedForce;
import com.speedforce.client.SpeedForceClientConfig;
import com.speedforce.client.sound.SpeedLoopSound;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedLevels;
import com.speedforce.power.SpeedStates;
import com.speedforce.registry.ModSounds;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Drives every speedster effect on the client: tracks each visible speedster's motion, spawns lightning bolts,
 * particles and positional sounds, and detects state changes (power up/down, level shifts, sound barrier).
 */
public final class SpeedFxManager {
    /** Blocks/tick (~60 m/s) at which the "sound barrier" boom fires; re-arms below {@link #BOOM_REARM}. */
    private static final double BOOM_SPEED = 3.0;
    private static final double BOOM_REARM = 1.2;
    /** Must stay below {@link #BOOM_REARM} this long before another boom can fire. */
    private static final int BOOM_REARM_TICKS = 20;
    private static final int BOOM_COOLDOWN_TICKS = 100;
    private static final int MAX_BOLTS = 600;

    private static final Int2ObjectMap<SpeedsterFx> SPEEDSTERS = new Int2ObjectOpenHashMap<>();
    private static final List<LightningBolt> BOLTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    public static List<LightningBolt> bolts() {
        return BOLTS;
    }

    /** Effect state of the local player, or null. */
    public static SpeedsterFx local() {
        Player p = Minecraft.getInstance().player;
        return p == null ? null : SPEEDSTERS.get(p.getId());
    }

    public static void clear() {
        for (SpeedsterFx fx : SPEEDSTERS.values()) stopLoops(fx);
        SPEEDSTERS.clear();
        BOLTS.clear();
    }

    // ------------------------------------------------------------------ tick

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) return;

        // Age bolts first so freshly spawned ones get a full first frame.
        for (Iterator<LightningBolt> it = BOLTS.iterator(); it.hasNext(); ) {
            LightningBolt bolt = it.next();
            if (++bolt.age >= bolt.maxAge) it.remove();
        }

        for (Player player : level.players()) {
            SpeedData data = SpeedStates.get(player);
            SpeedsterFx fx = SPEEDSTERS.get(player.getId());
            if (fx == null) {
                if (!data.active()) continue;
                fx = new SpeedsterFx(player.getId());
                SPEEDSTERS.put(player.getId(), fx);
            }
            tickSpeedster(mc, level, player, fx, data);
        }

        // Forget players that left / went out of range, or have been powered down for a while.
        for (Iterator<Int2ObjectMap.Entry<SpeedsterFx>> it = SPEEDSTERS.int2ObjectEntrySet().iterator(); it.hasNext(); ) {
            SpeedsterFx fx = it.next().getValue();
            boolean present = level.getEntity(fx.entityId) instanceof Player;
            if (!present || (!fx.isActive() && fx.idleTicks > 100)) {
                stopLoops(fx);
                it.remove();
            }
        }

        if (BOLTS.size() > MAX_BOLTS) BOLTS.subList(0, BOLTS.size() - MAX_BOLTS).clear();
    }

    private static void tickSpeedster(Minecraft mc, ClientLevel level, Player player, SpeedsterFx fx, SpeedData data) {
        boolean isLocal = player == mc.player;
        Vec3 pos = player.position();

        // --- motion tracking
        double raw = 0;
        if (fx.lastPos != null) {
            Vec3 delta = pos.subtract(fx.lastPos);
            raw = delta.length();
            // Anything well beyond the fastest legitimate sprint-jump at this level is a teleport/respawn: don't draw
            // a bolt across the map or count it as breaking the sound barrier.
            double maxLegit = 0.3 * SpeedLevels.multiplier(Math.max(1, data.level())) * 1.8 + 1.5;
            if (raw > maxLegit) {
                fx.trail.clear();
                raw = 0;
            } else {
                Vec3 horizontal = new Vec3(delta.x, 0, delta.z);
                if (horizontal.lengthSqr() > 1.0E-4) fx.direction = horizontal.normalize();
            }
        }
        fx.lastPos = pos;
        fx.speed = Mth.lerp(0.5, fx.speed, raw);

        // --- state transitions
        SpeedData previous = fx.lastState;
        fx.lastState = data;
        if (previous == null) previous = data.active() ? data.withActive(false) : data;
        if (!previous.active() && data.active()) onActivate(mc, level, player, fx, isLocal);
        else if (previous.active() && !data.active()) onDeactivate(level, player, fx, isLocal);
        else if (data.active() && previous.level() != data.level() && isLocal) {
            boolean up = data.level() > previous.level();
            mc.player.playSound(up ? ModSounds.LEVEL_UP.get() : ModSounds.LEVEL_DOWN.get(), 0.6f,
                    0.85f + 0.04f * data.level());
            SpeedHud.onLevelChanged(data.level(), up);
            CameraEffects.punch(up ? 3.0f : -2.0f, 0.3f);
        } else if (!data.active() && previous.level() != data.level() && isLocal) {
            mc.player.playSound(ModSounds.LEVEL_DOWN.get(), 0.35f, 0.7f + 0.04f * data.level());
            SpeedHud.onLevelChanged(data.level(), data.level() > previous.level());
        }

        if (!data.active()) {
            fx.idleTicks++;
            fx.trail.clear();
            return;
        }
        fx.idleTicks = 0;

        // --- trail history (newest first)
        fx.trail.add(0, pos);
        if (fx.trail.size() > SpeedsterFx.TRAIL_LENGTH) fx.trail.remove(fx.trail.size() - 1);

        ensureLoops(mc, player, fx, isLocal);

        float density = SpeedForceClientConfig.get(SpeedForceClientConfig.LIGHTNING_DENSITY, 1.0).floatValue();
        int lvl = data.level();
        boolean moving = fx.speed > 0.12;
        boolean firstPerson = isLocal && mc.options.getCameraType().isFirstPerson();

        if (density > 0) {
            if (moving && fx.trail.size() >= 3) {
                float trailRate = density * (float) (0.8 + lvl * 0.22 + Math.min(fx.speed, 5.0) * 0.7);
                for (int n = roll(trailRate); n > 0; n--) spawnTrailBolt(player, fx, data.color(), firstPerson);
            }
            float arcRate = density * (moving ? 0.6f + lvl * 0.08f : 0.18f);
            for (int n = roll(arcRate); n > 0; n--) spawnBodyArc(player, data.color(), firstPerson, 0.25f, 0.8f, 2 + RANDOM.nextInt(2));
        }

        if (SpeedForceClientConfig.get(SpeedForceClientConfig.PARTICLES, true)) {
            spawnParticles(level, player, fx, data, moving);
        }

        // Random arc snaps around the runner.
        if (RANDOM.nextFloat() < (moving ? 0.06f + (float) Math.min(fx.speed, 4.0) * 0.05f : 0.015f)) {
            level.playLocalSound(player.getX() + RANDOM.nextGaussian() * 0.6, player.getY() + 1.0, player.getZ() + RANDOM.nextGaussian() * 0.6,
                    ModSounds.CRACKLE.get(), SoundSource.PLAYERS, 0.25f + RANDOM.nextFloat() * 0.25f, 0.8f + RANDOM.nextFloat() * 0.6f, false);
        }

        // --- the sound barrier
        // Re-arming needs a sustained slowdown plus a cooldown: at top speed you outrun chunk loading and the client
        // briefly freezes you at chunk borders, which must not count as "breaking the barrier" again.
        if (fx.boomCooldown > 0) fx.boomCooldown--;
        fx.slowTicks = fx.speed < BOOM_REARM ? fx.slowTicks + 1 : 0;
        if (fx.boomArmed && fx.speed > BOOM_SPEED) {
            fx.boomArmed = false;
            fx.boomCooldown = BOOM_COOLDOWN_TICKS;
            sonicBoom(level, player, fx, isLocal);
        } else if (!fx.boomArmed && fx.boomCooldown == 0 && fx.slowTicks >= BOOM_REARM_TICKS) {
            fx.boomArmed = true;
        }
    }

    // ------------------------------------------------------------------ events

    private static void onActivate(Minecraft mc, ClientLevel level, Player player, SpeedsterFx fx, boolean isLocal) {
        SpeedForce.LOGGER.debug("SpeedForce: {} powered up", player.getName().getString());
        level.playLocalSound(player.getX(), player.getY() + 1, player.getZ(), ModSounds.ACTIVATE.get(), SoundSource.PLAYERS,
                1.0f, 1.0f, false);
        LightningColor color = SpeedStates.get(player).color();
        boolean firstPerson = isLocal && mc.options.getCameraType().isFirstPerson();
        for (int i = 0; i < 14; i++) spawnBodyArc(player, color, firstPerson, 0.6f, 1.6f, 4 + RANDOM.nextInt(5));
        if (SpeedForceClientConfig.get(SpeedForceClientConfig.PARTICLES, true)) {
            for (int i = 0; i < 30; i++) {
                Vec3 v = LightningBolt.randomUnit(RANDOM).scale(0.25);
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(), v.x, v.y, v.z);
            }
            DustParticleOptions dust = dust(color, 1.3f);
            for (int i = 0; i < 20; i++) {
                level.addParticle(dust, player.getRandomX(0.8), player.getRandomY(), player.getRandomZ(0.8), 0, 0.05, 0);
            }
        }
        fx.boomArmed = true;
        if (isLocal) {
            SpeedHud.onActivated(true);
            CameraEffects.punch(6.0f, 0.8f);
        }
    }

    private static void onDeactivate(ClientLevel level, Player player, SpeedsterFx fx, boolean isLocal) {
        level.playLocalSound(player.getX(), player.getY() + 1, player.getZ(), ModSounds.DEACTIVATE.get(), SoundSource.PLAYERS,
                0.9f, 1.0f, false);
        if (SpeedForceClientConfig.get(SpeedForceClientConfig.PARTICLES, true)) {
            for (int i = 0; i < 12; i++) {
                level.addParticle(ParticleTypes.SMOKE, player.getRandomX(0.6), player.getRandomY(), player.getRandomZ(0.6), 0, 0.03, 0);
            }
        }
        stopLoops(fx);
        if (isLocal) {
            SpeedHud.onActivated(false);
            CameraEffects.punch(-3.0f, 0.2f);
        }
    }

    private static void sonicBoom(ClientLevel level, Player player, SpeedsterFx fx, boolean isLocal) {
        SpeedForce.LOGGER.debug("SpeedForce: sonic boom for {} at {} blocks/tick", player.getName().getString(), fx.speed);
        level.playLocalSound(player.getX(), player.getY() + 1, player.getZ(), ModSounds.SONIC_BOOM.get(), SoundSource.PLAYERS,
                isLocal ? 0.9f : 2.5f, 0.9f + RANDOM.nextFloat() * 0.2f, false);
        if (SpeedForceClientConfig.get(SpeedForceClientConfig.PARTICLES, true)) {
            // A shock ring perpendicular to the direction of travel, just behind the runner.
            Vec3 forward = fx.direction;
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            Vec3 up = new Vec3(0, 1, 0);
            Vec3 center = player.position().add(0, 1.0, 0).subtract(forward.scale(1.5));
            for (int i = 0; i < 36; i++) {
                double a = i / 36.0 * Math.PI * 2;
                Vec3 radial = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 p = center.add(radial.scale(0.6));
                Vec3 v = radial.scale(0.45).subtract(forward.scale(0.1));
                level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, v.x, v.y, v.z);
            }
            level.addParticle(ParticleTypes.FLASH, center.x, center.y, center.z, 0, 0, 0);
        }
        LightningColor color = SpeedStates.get(player).color();
        for (int i = 0; i < 8; i++) spawnBodyArc(player, color, isLocal, 0.8f, 2.0f, 5 + RANDOM.nextInt(4));
        if (isLocal) {
            CameraEffects.punch(14.0f, 1.6f);
            SpeedHud.onSonicBoom();
        }
    }

    // ------------------------------------------------------------------ lightning

    /**
     * A bolt that starts on the runner's body and snakes back along the path they just ran, so a stream of these
     * forms the classic speedster lightning trail. World-space, so it hangs in the air as the runner pulls away.
     */
    private static void spawnTrailBolt(Player player, SpeedsterFx fx, LightningColor color, boolean firstPerson) {
        List<Vec3> trail = fx.trail;
        int lvl = fx.level();

        // Bolts are measured in blocks along the path (not ticks), so they stay tight, crackling arcs hugging the
        // runner's wake even at top speed instead of becoming long straight streaks.
        double length = 1.8 + RANDOM.nextDouble() * (2.5 + lvl * 0.45);
        int segments = Math.max(3, (int) Math.ceil(length / 0.8));

        Vec3 side = new Vec3(-fx.direction.z, 0, fx.direction.x);
        double maxHeight = firstPerson ? 1.1 : 1.75;
        double h = 0.15 + RANDOM.nextDouble() * (maxHeight - 0.15);
        double s = (RANDOM.nextDouble() - 0.5) * 0.6;

        List<Vec3> control = new ArrayList<>();
        // Start slightly ahead of the newest trail point so the bolt visibly leaves the body.
        control.add(trail.get(0).add(fx.direction.scale(0.15)).add(side.scale(s)).add(0, h, 0));
        for (int k = 1; k <= segments; k++) {
            Vec3 base = pointAlongTrail(trail, length * k / segments);
            // Random walk in height and sideways offset: the up-and-down wiggle of a speedster's lightning.
            h = Mth.clamp(h + RANDOM.nextGaussian() * 0.38, 0.05, 1.95);
            s = Mth.clamp(s + RANDOM.nextGaussian() * 0.3, -0.5 - lvl * 0.05, 0.5 + lvl * 0.05);
            control.add(base.add(side.scale(s)).add(0, h, 0));
        }

        Vec3[] pts = LightningBolt.jagged(control, RANDOM, 0.4f, 2);
        float width = 0.022f + RANDOM.nextFloat() * 0.018f + lvl * 0.0015f;
        int life = 4 + RANDOM.nextInt(4);
        long seed = RANDOM.nextLong();
        addBolt(new LightningBolt(pts, width, life, -1, color, seed));

        // Occasional forks peel off the main channel.
        if (RANDOM.nextFloat() < 0.45f && pts.length > 4) {
            Vec3 from = pts[1 + RANDOM.nextInt(pts.length - 2)];
            Vec3 dir = LightningBolt.randomUnit(RANDOM).add(fx.direction.scale(-0.8)).normalize();
            Vec3 to = from.add(dir.scale(0.4 + RANDOM.nextDouble() * 0.9));
            addBolt(new LightningBolt(LightningBolt.jagged(List.of(from, to), RANDOM, 0.35f, 2),
                    width * 0.6f, Math.max(2, life - 1), -1, color, seed * 31));
        }
    }

    /** Point {@code distance} blocks back along the trail polyline (newest point first); clamps at the oldest point. */
    private static Vec3 pointAlongTrail(List<Vec3> trail, double distance) {
        double remaining = distance;
        for (int i = 0; i < trail.size() - 1; i++) {
            Vec3 a = trail.get(i);
            Vec3 b = trail.get(i + 1);
            double seg = a.distanceTo(b);
            if (seg >= remaining && seg > 1.0E-6) return a.add(b.subtract(a).scale(remaining / seg));
            remaining -= seg;
        }
        return trail.get(trail.size() - 1);
    }

    /** A short arc crackling over the body, stored relative to the player so it travels with them. */
    private static void spawnBodyArc(Player player, LightningColor color, boolean firstPerson, float minLen, float maxLen, int life) {
        double maxHeight = firstPerson ? 1.0 : 1.8;
        Vec3 start = new Vec3((RANDOM.nextDouble() - 0.5) * 0.7, RANDOM.nextDouble() * maxHeight, (RANDOM.nextDouble() - 0.5) * 0.7);
        Vec3 dir = LightningBolt.randomUnit(RANDOM);
        Vec3 end = start.add(dir.scale(minLen + RANDOM.nextDouble() * (maxLen - minLen)));
        if (firstPerson) end = new Vec3(end.x, Math.min(end.y, 1.1), end.z);
        Vec3 mid = start.add(end).scale(0.5).add(LightningBolt.randomUnit(RANDOM).scale(0.15));
        Vec3[] pts = LightningBolt.jagged(List.of(start, mid, end), RANDOM, 0.3f, 2);
        addBolt(new LightningBolt(pts, 0.014f + RANDOM.nextFloat() * 0.012f, life, player.getId(), color, RANDOM.nextLong()));
    }

    private static void addBolt(LightningBolt bolt) {
        BOLTS.add(bolt);
    }

    // ------------------------------------------------------------------ particles

    private static void spawnParticles(ClientLevel level, Player player, SpeedsterFx fx, SpeedData data, boolean moving) {
        LightningColor color = data.color();
        if (!moving) {
            if (RANDOM.nextFloat() < 0.15f) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, player.getRandomX(0.6), player.getRandomY(), player.getRandomZ(0.6), 0, 0, 0);
            }
            return;
        }
        double speed = Math.min(fx.speed, 6.0);
        Vec3 back = fx.direction.scale(-1);

        // Glowing embers shed along the trail.
        DustParticleOptions dust = dust(color, 0.9f + RANDOM.nextFloat() * 0.6f);
        int embers = 1 + (int) (speed * 1.2);
        for (int i = 0; i < embers; i++) {
            Vec3 p = fx.trail.get(Math.min(fx.trail.size() - 1, RANDOM.nextInt(3)));
            level.addParticle(dust, p.x + (RANDOM.nextDouble() - 0.5) * 0.8, p.y + RANDOM.nextDouble() * 1.8,
                    p.z + (RANDOM.nextDouble() - 0.5) * 0.8, 0, 0, 0);
        }
        if (RANDOM.nextFloat() < 0.5f) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, player.getRandomX(0.8), player.getRandomY(), player.getRandomZ(0.8),
                    back.x * 0.2, 0.05, back.z * 0.2);
        }

        // Ground interaction: debris off solid ground, spray off water.
        BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ());
        if (level.getFluidState(below).is(FluidTags.WATER) || level.getFluidState(below.below()).is(FluidTags.WATER)) {
            for (int i = 0; i < 2 + (int) (speed * 2); i++) {
                double sx = player.getX() + (RANDOM.nextDouble() - 0.5) * 0.8;
                double sz = player.getZ() + (RANDOM.nextDouble() - 0.5) * 0.8;
                level.addParticle(ParticleTypes.SPLASH, sx, player.getY() + 0.1, sz, back.x * 0.3, 0.3, back.z * 0.3);
                if (RANDOM.nextFloat() < 0.4f) {
                    level.addParticle(ParticleTypes.CLOUD, sx, player.getY() + 0.1, sz, back.x * 0.15, 0.05, back.z * 0.15);
                }
            }
        } else if (player.onGround()) {
            BlockState state = level.getBlockState(player.getOnPos());
            if (!state.isAir() && state.getRenderShape() != RenderShape.INVISIBLE) {
                BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, state);
                for (int i = 0; i < 1 + (int) speed; i++) {
                    level.addParticle(debris, player.getX() + (RANDOM.nextDouble() - 0.5) * 0.6, player.getY() + 0.05,
                            player.getZ() + (RANDOM.nextDouble() - 0.5) * 0.6,
                            back.x * (0.2 + speed * 0.1), 0.15 + RANDOM.nextDouble() * 0.2, back.z * (0.2 + speed * 0.1));
                }
            }
            if (speed > 2.0 && RANDOM.nextFloat() < 0.3f) {
                level.addParticle(ParticleTypes.POOF, player.getX(), player.getY() + 0.1, player.getZ(), back.x * 0.1, 0.02, back.z * 0.1);
            }
        }
    }

    private static DustParticleOptions dust(LightningColor color, float scale) {
        return new DustParticleOptions(new Vector3f(LightningColor.r(color.mid), LightningColor.g(color.mid), LightningColor.b(color.mid)), scale);
    }

    // ------------------------------------------------------------------ sounds

    private static void ensureLoops(Minecraft mc, Player player, SpeedsterFx fx, boolean isLocal) {
        var sounds = mc.getSoundManager();
        if (fx.runLoop == null || fx.runLoop.isStopped() || !sounds.isActive(fx.runLoop)) {
            fx.runLoop = new SpeedLoopSound(player, fx, SpeedLoopSound.Kind.ENERGY, isLocal);
            sounds.play(fx.runLoop);
        }
        if (isLocal && (fx.windLoop == null || fx.windLoop.isStopped() || !sounds.isActive(fx.windLoop))) {
            fx.windLoop = new SpeedLoopSound(player, fx, SpeedLoopSound.Kind.WIND, true);
            sounds.play(fx.windLoop);
        }
    }

    private static void stopLoops(SpeedsterFx fx) {
        if (fx.runLoop != null) fx.runLoop.fadeOut();
        if (fx.windLoop != null) fx.windLoop.fadeOut();
        fx.runLoop = null;
        fx.windLoop = null;
    }

    /** Integer count with the fractional part used as a probability (smooth spawn rates at any tick rate). */
    private static int roll(float rate) {
        int n = (int) rate;
        if (RANDOM.nextFloat() < rate - n) n++;
        return n;
    }

    /** 0..1 "how fast does this feel" factor for the local player, used by camera/HUD/post effects. */
    public static float localSpeedFactor() {
        SpeedsterFx fx = local();
        if (fx == null || !fx.isActive()) return 0f;
        return Mth.clamp((float) fx.speed / 3.0f, 0f, 1f);
    }

    public static float localLevelFactor() {
        SpeedsterFx fx = local();
        return fx == null || !fx.isActive() ? 0f : SpeedLevels.fraction(fx.level());
    }

    private SpeedFxManager() {}
}
