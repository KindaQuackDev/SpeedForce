package com.speedforce.client.fx;

import com.speedforce.client.SpeedForceClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Cinematic camera work for the local speedster: speed-scaled FOV widening, impact "punches" (power-up, gear shifts,
 * sound barrier), a low-frequency shake that grows with speed, and leaning into turns.
 * All values are ticked and interpolated with partial ticks so they stay smooth at any frame rate.
 */
public final class CameraEffects {
    private static float speed, prevSpeed;
    private static float punchFov, prevPunchFov;
    private static float shake, prevShake;
    private static float lean, prevLean;
    private static float lastYaw;
    private static boolean hasYaw;

    public static void tick(Minecraft mc) {
        prevSpeed = speed;
        prevPunchFov = punchFov;
        prevShake = shake;
        prevLean = lean;

        float target = SpeedFxManager.localSpeedFactor();
        speed += (target - speed) * 0.2f;
        punchFov *= 0.82f;
        shake *= 0.86f;

        float yaw = mc.player.getYRot();
        float yawRate = hasYaw ? Mth.wrapDegrees(yaw - lastYaw) : 0f;
        lastYaw = yaw;
        hasYaw = true;
        float targetLean = 0f;
        if (SpeedForceClientConfig.get(SpeedForceClientConfig.CAMERA_LEAN, true)) {
            targetLean = Mth.clamp(yawRate * 0.3f, -8f, 8f) * speed;
        }
        lean += (targetLean - lean) * 0.18f;
    }

    /**
     * Kick the camera.
     *
     * @param fovDegrees momentary FOV change (negative pulls in)
     * @param shakeAmount extra shake in degrees, decays quickly
     */
    public static void punch(float fovDegrees, float shakeAmount) {
        punchFov += fovDegrees;
        shake = Math.max(shake, shakeAmount);
    }

    /** 0..1 strength for the motion-blur post effect. */
    public static float blurIntensity(float partialTick) {
        float s = Mth.lerp(partialTick, prevSpeed, speed);
        float k = Mth.lerp(partialTick, prevShake, shake);
        return Mth.clamp(s * (0.35f + 0.65f * SpeedFxManager.localLevelFactor()) + k * 0.25f, 0f, 1f);
    }

    public static float speedFactor(float partialTick) {
        return Mth.lerp(partialTick, prevSpeed, speed);
    }

    // ------------------------------------------------------------------ events

    public static void onComputeFovModifier(ComputeFovModifierEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getPlayer() != mc.player) return;
        SpeedsterFx fx = SpeedFxManager.local();
        if (fx == null || !fx.isActive()) return;
        // Vanilla derives FOV from the movement speed attribute, which would max out instantly with super speed even
        // while standing still. Replace it with a curve driven by how fast you're actually going.
        float scale = mc.options.fovEffectScale().get().floatValue();
        float target = 1.0f;
        if (SpeedForceClientConfig.get(SpeedForceClientConfig.FOV_EFFECTS, true)) {
            float s = speed;
            target = 1.0f + 0.06f * Math.min(1f, (float) fx.speed * 4f) + 0.36f * s * s * (3 - 2 * s);
        }
        event.setNewFovModifier(Mth.lerp(scale, 1.0f, target));
    }

    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return; // leave the held-item FOV alone
        if (!SpeedForceClientConfig.get(SpeedForceClientConfig.FOV_EFFECTS, true)) return;
        float pt = (float) event.getPartialTick();
        float punch = Mth.lerp(pt, prevPunchFov, punchFov);
        if (Math.abs(punch) < 0.01f) return;
        float scale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
        event.setFOV(event.getFOV() + punch * scale);
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float pt = (float) event.getPartialTick();
        float s = Mth.lerp(pt, prevSpeed, speed);
        float k = Mth.lerp(pt, prevShake, shake);
        float l = Mth.lerp(pt, prevLean, lean);
        if (s < 0.001f && k < 0.001f && Math.abs(l) < 0.01f) return;

        float strength = SpeedForceClientConfig.get(SpeedForceClientConfig.CAMERA_SHAKE, 1.0).floatValue();
        float t = mc.player.tickCount + pt;
        // Sum of incommensurate sines = cheap smooth noise; a rumble, not a jitter.
        float amp = strength * (0.35f * s * s + k);
        float yawShake = amp * (0.6f * Mth.sin(t * 1.9f) + 0.4f * Mth.sin(t * 4.7f + 1.3f));
        float pitchShake = amp * (0.6f * Mth.sin(t * 2.3f + 0.7f) + 0.4f * Mth.sin(t * 5.3f + 2.1f));
        float rollShake = amp * 0.7f * Mth.sin(t * 3.1f + 0.4f);

        event.setYaw(event.getYaw() + yawShake);
        event.setPitch(event.getPitch() + pitchShake);
        event.setRoll(event.getRoll() + rollShake + l);
    }

    private CameraEffects() {}
}
