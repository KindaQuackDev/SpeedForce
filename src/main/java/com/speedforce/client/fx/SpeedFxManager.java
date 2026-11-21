package com.speedforce.client.fx;

import com.speedforce.SpeedForce;
import com.speedforce.client.SpeedForceClientConfig;
import com.speedforce.client.sound.SpeedLoopSound;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedAbility;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedLevels;
import com.speedforce.power.SpeedMotion;
import com.speedforce.power.SpeedStates;
import com.speedforce.registry.ModSounds;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Drives every speedster effect on the client: tracks each visible speedster's motion, spawns lightning bolts,
 * particles and positional sounds, and detects state changes (power up/down, level shifts, Mach barriers).
 */
public final class SpeedFxManager {
    /** Must stay below the barrier this long before crossing it again counts as a new boom. */
    private static final int BOOM_REARM_TICKS = 20;
    private static final int MAX_BOLTS = 800;
    /** Bolts per run are capped in segment count so Mach 3 trails stay cheap. */
    private static final int MAX_SEGMENTS = 40;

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

    /** Effect state for a given player entity id, or null. */
    public static SpeedsterFx get(int entityId) {
        return SPEEDSTERS.get(entityId);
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
            // Well beyond the fastest legitimate move at this level = teleport/respawn: no bolt across the map.
            double maxLegit = SpeedLevels.speedMps(Math.max(1, data.level())) / 20.0 * 1.8 + 2.0;
            if (raw > maxLegit) {
                fx.trail.clear();
                raw = 0;
            } else {
                Vec3 horizontal = new Vec3(delta.x, 0, delta.z);
                if (horizontal.lengthSqr() > 1.0E-4) fx.direction = horizontal.normalize();
            }
        }
        fx.lastPos = pos;
        fx.lastStep = raw;
        fx.speed = Mth.lerp(0.5, fx.speed, raw);
        fx.moving = fx.speed > 0.12;
        fx.insideBlocks = !level.noCollision(player, player.getBoundingBox().deflate(0.05));
        // Any colour vibrates while phasing through blocks; idle-vibration colours (red) also while standing still,
        // unless the visual is toggled off.
        SpeedMotion motion = SpeedMotion.of(player);
        boolean phasing = fx.insideBlocks && (motion.phaseHeld || motion.phasingInside);
        boolean idle = !fx.moving && data.color().has(LightningColor.Trait.IDLE_VIBRATION) && data.has(SpeedAbility.VIBRATION);
        fx.vibrating = data.active() && (phasing || idle);

        // --- state transitions
        SpeedData previous = fx.lastState;
        fx.lastState = data;
        if (previous == null) previous = data.active() ? data.withActive(false) : data;
        if (!previous.active() && data.active()) onActivate(mc, level, player, fx, isLocal);
        else if (previous.active() && !data.active()) onDeactivate(level, player, fx, isLocal);
        else if (previous.level() != data.level() && isLocal) {
            boolean up = data.level() > previous.level();
            float pitch = 0.8f + 0.5f * SpeedLevels.fraction(data.level());
            mc.player.playSound(up ? ModSounds.LEVEL_UP.get() : ModSounds.LEVEL_DOWN.get(), data.active() ? 0.5f : 0.3f, pitch);
            SpeedHud.onLevelChanged(data.level(), up);
            if (data.active()) CameraEffects.punch(up ? 2.0f : -1.5f, 0.2f);
        }

        if (!data.active()) {
            fx.idleTicks++;
            fx.trail.clear();
            return;
        }
        fx.idleTicks = 0;

        fx.trail.add(0, pos);
        if (fx.trail.size() > SpeedsterFx.TRAIL_LENGTH) fx.trail.remove(fx.trail.size() - 1);

        ensureLoops(mc, player, fx, isLocal);

        float density = SpeedForceClientConfig.get(SpeedForceClientConfig.LIGHTNING_DENSITY, 1.0).floatValue();
        float levelFactor = SpeedLevels.fraction(data.level());
        float speedFactor = SpeedLevels.effectFactor(fx.speed);
        boolean firstPerson = isLocal && mc.options.getCameraType().isFirstPerson();

        if (density > 0) {
            if (fx.moving && fx.trail.size() >= 2) {
                float trailRate = density * (1.0f + levelFactor * 1.5f + speedFactor * 2.5f);
                for (int n = roll(trailRate); n > 0; n--) spawnTrailBolt(player, fx, data.color(), firstPerson, levelFactor);
            }
            float arcRate = density * (fx.moving ? 0.6f + levelFactor * 0.8f : 0.18f);
            for (int n = roll(arcRate); n > 0; n--) {
                spawnBodyArc(player, fx, data.color(), firstPerson, 0.25f, 0.8f, 2 + RANDOM.nextInt(2));
            }
        }


        // Unstable speedsters (blue) crackle erratically while standing still; never while running, so the trail
        // stays clean.
        if (!fx.moving && density > 0 && data.color().has(LightningColor.Trait.UNSTABLE_CRACKLE)) {
            unstableCrackle(level, player, fx, data.color(), firstPerson, density);
        } else {
            fx.burstTicks = 0;
        }

        float snapChance = fx.moving ? 0.06f + speedFactor * 0.2f : 0.015f;
        if (data.color().isElectric() && RANDOM.nextFloat() < snapChance) {
            level.playLocalSound(player.getX() + RANDOM.nextGaussian() * 0.6, player.getY() + 1.0, player.getZ() + RANDOM.nextGaussian() * 0.6,
                    ModSounds.CRACKLE.get(), SoundSource.PLAYERS, 0.5f + RANDOM.nextFloat() * 0.4f, 0.8f + RANDOM.nextFloat() * 0.6f, false);
        }

        // --- Mach barriers: one boom each time you break Mach 1, 2 or 3. Re-arms only after a sustained slowdown, so
        // the brief stalls you get when outrunning chunk loading don't retrigger it.
        int tier = (int) Math.min(3, Math.floor(fx.speed * 20.0 / SpeedLevels.MACH_MPS));
        if (tier > fx.boomTier) {
            fx.boomTier = tier;
            fx.slowTicks = 0;
            sonicBoom(level, player, fx, isLocal, tier);
        } else if (tier < fx.boomTier) {
            if (++fx.slowTicks >= BOOM_REARM_TICKS) {
                fx.boomTier = tier;
                fx.slowTicks = 0;
            }
        } else {
            fx.slowTicks = 0;
        }
    }

    // ------------------------------------------------------------------ events

    private static void onActivate(Minecraft mc, ClientLevel level, Player player, SpeedsterFx fx, boolean isLocal) {
        SpeedForce.LOGGER.debug("SpeedForce: {} powered up", player.getName().getString());
        level.playLocalSound(player.getX(), player.getY() + 1, player.getZ(), ModSounds.ACTIVATE.get(), SoundSource.PLAYERS,
                1.0f, 1.0f, false);
        LightningColor color = SpeedStates.get(player).color();
        boolean firstPerson = isLocal && mc.options.getCameraType().isFirstPerson();
        for (int i = 0; i < 14; i++) spawnBodyArc(player, fx, color, firstPerson, 0.6f, 1.6f, 4 + RANDOM.nextInt(5));
        fx.boomTier = 0;
        if (isLocal) {
            SpeedHud.onActivated(true);
            CameraEffects.punch(6.0f, 0.8f);
        }
    }

    private static void onDeactivate(ClientLevel level, Player player, SpeedsterFx fx, boolean isLocal) {
        level.playLocalSound(player.getX(), player.getY() + 1, player.getZ(), ModSounds.DEACTIVATE.get(), SoundSource.PLAYERS,
                0.9f, 1.0f, false);
        stopLoops(fx);
        if (isLocal) {
            SpeedHud.onActivated(false);
            CameraEffects.punch(-3.0f, 0.2f);
        }
    }

    private static void sonicBoom(ClientLevel level, Player player, SpeedsterFx fx, boolean isLocal, int mach) {
        SpeedForce.LOGGER.debug("SpeedForce: Mach {} boom for {} at {} m/s", mach, player.getName().getString(), fx.speed * 20.0);
        level.playLocalSound(player.getX(), player.getY() + 1, player.getZ(), ModSounds.SONIC_BOOM.get(), SoundSource.PLAYERS,
                isLocal ? 0.9f : 2.5f, 1.05f - mach * 0.1f + RANDOM.nextFloat() * 0.1f, false);
        LightningColor color = SpeedStates.get(player).color();
        for (int i = 0; i < 6 + mach * 3; i++) spawnBodyArc(player, fx, color, isLocal, 0.8f, 2.0f, 5 + RANDOM.nextInt(4));
        if (isLocal) {
            CameraEffects.punch(10.0f + mach * 4.0f, 1.2f + mach * 0.4f);
            SpeedHud.onSonicBoom(mach);
        }
    }

    // ------------------------------------------------------------------ lightning

    /**
     * A bolt that starts on the runner and snakes back along the path they just ran. It is long enough to cover at
     * least the distance travelled per tick (so the trail stays continuous even at Mach 3), lives in world space so it
     * hangs in the air as the runner pulls away, and is tagged with its owner so the renderer can clip anything that
     * would appear ahead of the runner's interpolated position.
     */
    private static void spawnTrailBolt(Player player, SpeedsterFx fx, LightningColor color, boolean firstPerson, float levelFactor) {
        List<Vec3> trail = fx.trail;
        boolean wind = !color.isElectric();

        double length = Math.max(2.5 + RANDOM.nextDouble() * (2.0 + levelFactor * 4.5), fx.lastStep * (1.1 + RANDOM.nextDouble() * 0.6));
        int segments = Mth.clamp((int) Math.ceil(length / 0.8), 3, MAX_SEGMENTS);

        Vec3 side = new Vec3(-fx.direction.z, 0, fx.direction.x);
        double maxHeight = firstPerson ? 1.1 : 1.75;
        double h = 0.15 + RANDOM.nextDouble() * (maxHeight - 0.15);
        double s = (RANDOM.nextDouble() - 0.5) * 0.6;
        double sideLimit = 0.5 + levelFactor * 0.5;

        List<Vec3> control = new ArrayList<>();
        control.add(trail.get(0).add(side.scale(s)).add(0, h, 0));
        for (int k = 1; k <= segments; k++) {
            Vec3 base = pointAlongTrail(trail, length * k / segments);
            h = Mth.clamp(h + RANDOM.nextGaussian() * (wind ? 0.1 : 0.38), 0.05, 1.95);
            s = Mth.clamp(s + RANDOM.nextGaussian() * (wind ? 0.08 : 0.3), -sideLimit, sideLimit);
            control.add(base.add(side.scale(s)).add(0, h, 0));
        }

        // Wind: long, smooth, slow-fading air streaks instead of jagged bolts.
        Vec3[] pts = wind ? LightningBolt.jagged(control, RANDOM, 0.05f, 1) : LightningBolt.jagged(control, RANDOM, 0.4f, 2);
        float width = wind ? 0.05f + RANDOM.nextFloat() * 0.05f : 0.022f + RANDOM.nextFloat() * 0.018f + levelFactor * 0.015f;
        int life = wind ? 6 + RANDOM.nextInt(6) : 4 + RANDOM.nextInt(4);
        long seed = RANDOM.nextLong();
        LightningColor palette = color.boltColor(RANDOM);
        BOLTS.add(new LightningBolt(pts, width, life, -1, player.getId(), palette, seed));

        // Occasional forks peel off the main channel, angled backwards.
        if (!wind && RANDOM.nextFloat() < 0.45f && pts.length > 4) {
            Vec3 from = pts[1 + RANDOM.nextInt(pts.length - 2)];
            Vec3 dir = LightningBolt.randomUnit(RANDOM).add(fx.direction.scale(-1.2)).normalize();
            Vec3 to = from.add(dir.scale(0.4 + RANDOM.nextDouble() * 0.9));
            BOLTS.add(new LightningBolt(LightningBolt.jagged(List.of(from, to), RANDOM, 0.35f, 2),
                    width * 0.6f, Math.max(2, life - 1), -1, player.getId(), palette, seed * 31));
        }
    }

    /**
     * Erratic, sporadic crackling. An "instability" level drifts at random, so there are calm stretches and frantic
     * ones; bursts vary from a lone spark to a storm of arcs; strikes sometimes double up a couple of ticks apart; and
     * stray single sparks pop between bursts. Arcs live only 1-3 ticks, so it reads as unstable sparking.
     */
    private static void unstableCrackle(ClientLevel level, Player player, SpeedsterFx fx, LightningColor color,
                                        boolean firstPerson, float density) {
        // Random walk of instability in [0, 1], occasionally jolted.
        fx.instability = Mth.clamp(fx.instability + (RANDOM.nextFloat() - 0.5f) * 0.18f, 0f, 1f);
        if (RANDOM.nextFloat() < 0.01f) fx.instability = RANDOM.nextFloat();

        if (fx.burstTicks <= 0) {
            float chance = (0.015f + 0.2f * fx.instability * fx.instability) * density;
            if (RANDOM.nextFloat() < chance || (fx.echoTicks > 0 && --fx.echoTicks == 0)) {
                // Heavy-tailed burst length: mostly short, sometimes long.
                fx.burstTicks = RANDOM.nextFloat() < 0.75f ? 1 + RANDOM.nextInt(2) : 3 + RANDOM.nextInt(5);
                fx.burstPower = 0.3f + RANDOM.nextFloat() * (0.4f + fx.instability);
                if (RANDOM.nextFloat() < 0.25f) fx.echoTicks = 2 + RANDOM.nextInt(5); // a second strike soon after
                level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), ModSounds.CRACKLE.get(), SoundSource.PLAYERS,
                        0.5f + fx.burstPower * 0.5f, 0.55f + RANDOM.nextFloat() * 1.0f, false);
            } else {
                if (RANDOM.nextFloat() < 0.02f * density) {
                    spawnBodyArc(player, fx, color, firstPerson, 0.15f, 0.5f, 2); // stray spark
                }
                return;
            }
        }
        fx.burstTicks--;
        int arcs = RANDOM.nextFloat() < 0.15f ? 0 : 1 + RANDOM.nextInt(1 + Math.round(fx.burstPower * 5));
        for (int i = 0; i < arcs; i++) {
            float roll = RANDOM.nextFloat();
            float max = roll < 0.15f ? 2.0f : roll < 0.5f ? 1.1f : 0.6f;
            spawnBodyArc(player, fx, color, firstPerson, 0.15f, max, 2 + RANDOM.nextInt(3));
        }
        if (RANDOM.nextFloat() < 0.3f) {
            level.playLocalSound(player.getX(), player.getY() + 1.0, player.getZ(), ModSounds.CRACKLE.get(), SoundSource.PLAYERS,
                    0.25f + RANDOM.nextFloat() * 0.4f, 0.9f + RANDOM.nextFloat() * 0.8f, false);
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
        // Not enough history yet (just started running): keep extending straight back.
        Vec3 last = trail.get(trail.size() - 1);
        return trail.size() == 1 ? last : last.add(last.subtract(trail.get(trail.size() - 2)).normalize().scale(remaining));
    }

    /**
     * A short arc crackling over the body, stored relative to the player so it travels with them. While running,
     * arcs are bent backwards so nothing reaches out in front of the speedster.
     */
    private static void spawnBodyArc(Player player, SpeedsterFx fx, LightningColor color, boolean firstPerson,
                                     float minLen, float maxLen, int life) {
        // Lightning crackling over the body is blue's signature (Velocity 9); other colours only leave a trail.
        if (!color.has(LightningColor.Trait.UNSTABLE_CRACKLE)) return;
        double maxHeight = firstPerson ? 1.0 : 1.8;
        Vec3 start = new Vec3((RANDOM.nextDouble() - 0.5) * 0.7, RANDOM.nextDouble() * maxHeight, (RANDOM.nextDouble() - 0.5) * 0.7);
        Vec3 dir = LightningBolt.randomUnit(RANDOM);
        if (fx.moving) {
            Vec3 f = fx.direction;
            double ahead = start.x * f.x + start.z * f.z;
            if (ahead > 0) start = start.subtract(f.scale(ahead));
            double forward = dir.x * f.x + dir.z * f.z;
            if (forward > -0.3) dir = dir.subtract(f.scale(forward + 0.6)).normalize();
        }
        Vec3 end = start.add(dir.scale(minLen + RANDOM.nextDouble() * (maxLen - minLen)));
        if (firstPerson) end = new Vec3(end.x, Math.min(end.y, 1.1), end.z);
        Vec3 mid = start.add(end).scale(0.5).add(LightningBolt.randomUnit(RANDOM).scale(0.15));
        Vec3[] pts = LightningBolt.jagged(List.of(start, mid, end), RANDOM, 0.3f, 2);
        BOLTS.add(new LightningBolt(pts, 0.014f + RANDOM.nextFloat() * 0.012f, life, player.getId(), player.getId(),
                color.boltColor(RANDOM), RANDOM.nextLong()));
    }



    // ------------------------------------------------------------------ sounds

    private static void ensureLoops(Minecraft mc, Player player, SpeedsterFx fx, boolean isLocal) {
        var sounds = mc.getSoundManager();
        // Electric speedsters hum and crackle; wind-only speedsters just roar. The local player always hears wind.
        boolean electric = fx.lastState == null || fx.lastState.color().isElectric();
        SpeedLoopSound.Kind mainKind = electric ? SpeedLoopSound.Kind.ENERGY : SpeedLoopSound.Kind.WIND;
        if (fx.runLoop != null && fx.runLoop.kind() != mainKind) {
            fx.runLoop.fadeOut();
            fx.runLoop = null;
        }
        if (fx.runLoop == null || fx.runLoop.isStopped() || !sounds.isActive(fx.runLoop)) {
            fx.runLoop = new SpeedLoopSound(player, fx, mainKind, isLocal);
            sounds.play(fx.runLoop);
        }
        if (!electric && fx.windLoop != null) {
            fx.windLoop.fadeOut();
            fx.windLoop = null;
        }
        boolean vibrates = fx.vibrating;
        if (!vibrates && fx.vibrationLoop != null) {
            fx.vibrationLoop.fadeOut();
            fx.vibrationLoop = null;
        }
        if (vibrates && (fx.vibrationLoop == null || fx.vibrationLoop.isStopped() || !sounds.isActive(fx.vibrationLoop))) {
            fx.vibrationLoop = new SpeedLoopSound(player, fx, SpeedLoopSound.Kind.VIBRATION, isLocal);
            sounds.play(fx.vibrationLoop);
        }
        if (electric && isLocal && (fx.windLoop == null || fx.windLoop.isStopped() || !sounds.isActive(fx.windLoop))) {
            fx.windLoop = new SpeedLoopSound(player, fx, SpeedLoopSound.Kind.WIND, true);
            sounds.play(fx.windLoop);
        }
    }

    private static void stopLoops(SpeedsterFx fx) {
        if (fx.runLoop != null) fx.runLoop.fadeOut();
        if (fx.windLoop != null) fx.windLoop.fadeOut();
        if (fx.vibrationLoop != null) fx.vibrationLoop.fadeOut();
        fx.runLoop = null;
        fx.windLoop = null;
        fx.vibrationLoop = null;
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
        return SpeedLevels.effectFactor(fx.speed);
    }

    public static float localLevelFactor() {
        SpeedsterFx fx = local();
        return fx == null || !fx.isActive() ? 0f : SpeedLevels.fraction(fx.level());
    }

    private SpeedFxManager() {}
}
