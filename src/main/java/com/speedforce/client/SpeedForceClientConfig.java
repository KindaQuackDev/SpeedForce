package com.speedforce.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-only visual/audio preferences. Lives in {@code config/speedforce-client.toml}; editable in-game via Mods → SpeedForce → Config. */
public final class SpeedForceClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue LIGHTNING_DENSITY;
    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE;
    public static final ModConfigSpec.BooleanValue CAMERA_LEAN;
    public static final ModConfigSpec.BooleanValue FOV_EFFECTS;
    public static final ModConfigSpec.BooleanValue SPEED_LINES;
    public static final ModConfigSpec.BooleanValue MOTION_BLUR;
    public static final ModConfigSpec.BooleanValue SHOW_HUD;
    public static final ModConfigSpec.DoubleValue VIBRATION_INTENSITY;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("visuals");
        LIGHTNING_DENSITY = b.comment("Multiplier for how many lightning bolts speedsters throw off. 0 disables lightning.")
                .defineInRange("lightningDensity", 1.0, 0.0, 3.0);
        SPEED_LINES = b.comment("Radial speed lines on screen while running fast.")
                .define("speedLines", true);
        MOTION_BLUR = b.comment("Radial motion blur, chromatic aberration and edge glow while running fast.")
                .define("motionBlur", true);
        SHOW_HUD = b.comment("Speed level / speedometer HUD.")
                .define("showHud", true);
        b.pop();

        b.push("abilities");
        VIBRATION_INTENSITY = b.comment("How strongly vibrating speedsters shake (body and first-person hands). 0 hides the shake.")
                .defineInRange("vibrationIntensity", 1.0, 0.0, 3.0);
        b.pop();

        b.push("camera");
        CAMERA_SHAKE = b.comment("Camera shake strength. 0 disables.")
                .defineInRange("cameraShake", 1.0, 0.0, 2.0);
        CAMERA_LEAN = b.comment("Lean the camera into turns at speed.")
                .define("cameraLean", true);
        FOV_EFFECTS = b.comment("Widen the field of view with speed (also scaled by vanilla's FOV Effects slider).")
                .define("fovEffects", true);
        b.pop();
        SPEC = b.build();
    }

    public static <T> T get(ModConfigSpec.ConfigValue<T> value, T fallback) {
        return SPEC.isLoaded() ? value.get() : fallback;
    }

    private SpeedForceClientConfig() {}
}
