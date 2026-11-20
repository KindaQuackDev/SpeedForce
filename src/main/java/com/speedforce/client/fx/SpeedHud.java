package com.speedforce.client.fx;

import com.mojang.math.Axis;
import com.speedforce.client.SpeedForceClientConfig;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedLevels;
import com.speedforce.power.SpeedStates;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Speed HUD: one slim vertical gauge on the right edge, drawn like vanilla's own bars (flat colours, 1px black
 * outline, a lit and a shaded column, plain font with shadow). The fill is your live speed on a linear 0..Mach 3
 * scale with M1/M2/M3 marks, a notch shows the selected level's top speed, and the speed readout sits under the bar.
 * Level changes and Mach barriers are reported on the vanilla action bar. Also draws the radial speed lines and
 * impact flashes.
 */
public final class SpeedHud {
    private static final int LINGER_TICKS = 60;
    private static final double SCALE_MPS = 3 * SpeedLevels.MACH_MPS;

    /** Inner width of the gauge in GUI pixels (the XP bar is 5 tall, so this matches its weight). */
    private static final int BAR_WIDTH = 3;

    private static int activateFlash;
    private static int boomFlash;
    private static int visibleTicks;

    public static void onLevelChanged(int level, boolean up) {
        int mach = SpeedLevels.machOf(level);
        Component speed = Component.translatable("hud.speedforce.mps", Math.round(SpeedLevels.speedMps(level)));
        Component text = mach > 0
                ? Component.translatable("hud.speedforce.level_mach", SpeedLevels.title(level), speed)
                : Component.translatable("hud.speedforce.level", level, speed);
        actionBar(text);
        visibleTicks = LINGER_TICKS;
    }

    public static void onActivated(boolean on) {
        activateFlash = on ? 10 : 0;
        visibleTicks = LINGER_TICKS;
        if (on) onLevelChanged(SpeedStates.get(Minecraft.getInstance().player).level(), true);
    }

    public static void onSonicBoom(int mach) {
        boomFlash = 8;
        actionBar(Component.translatable("speedforce.mach." + mach));
    }

    private static void actionBar(Component text) {
        if (!SpeedForceClientConfig.get(SpeedForceClientConfig.SHOW_HUD, true)) return;
        Minecraft.getInstance().gui.setOverlayMessage(text, false);
    }

    public static void tick(Minecraft mc) {
        if (activateFlash > 0) activateFlash--;
        if (boomFlash > 0) boomFlash--;
        if (SpeedStates.isActive(mc.player)) visibleTicks = LINGER_TICKS;
        else if (visibleTicks > 0) visibleTicks--;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        float pt = delta.getGameTimeDeltaPartialTick(false);
        SpeedData data = SpeedStates.get(mc.player);
        LightningColor color = data.color();
        int w = g.guiWidth(), h = g.guiHeight();

        if (SpeedForceClientConfig.get(SpeedForceClientConfig.SPEED_LINES, true)) {
            drawSpeedLines(g, mc, w, h, CameraEffects.speedFactor(pt), color);
        }
        if (activateFlash > 0) {
            float a = (activateFlash - pt) / 10f;
            g.fill(0, 0, w, h, argb(a * 0.35f, color.glow));
        }
        if (boomFlash > 0) {
            float a = (boomFlash - pt) / 8f;
            g.fill(0, 0, w, h, argb(a * a * 0.5f, color.core));
        }

        if (!SpeedForceClientConfig.get(SpeedForceClientConfig.SHOW_HUD, true) || !data.speedster()) return;
        if (visibleTicks > 0 && !mc.getDebugOverlay().showDebugScreen()) drawGauge(g, mc, w, h, pt, data);
    }

    // ------------------------------------------------------------------ gauge

    private static void drawGauge(GuiGraphics g, Minecraft mc, int w, int h, float pt, SpeedData data) {
        float alpha = Mth.clamp((visibleTicks - pt) / 20f, 0f, 1f);
        if (alpha < 0.03f) return;
        Font font = mc.font;
        LightningColor color = data.color();

        // Geometry (GUI pixels): inner bar is BAR_WIDTH wide; 1px black outline around it.
        int innerH = Mth.clamp(h - 110, 60, 120);
        int right = w - 6;                       // outline's right edge
        int x0 = right - BAR_WIDTH - 1;          // inner left
        int x1 = right - 1;                      // inner right (exclusive)
        int bottom = h / 2 + innerH / 2 + 4;     // inner bottom (exclusive)
        int top = bottom - innerH;               // inner top

        // Outline + empty track.
        g.fill(x0 - 1, top - 1, x1 + 1, bottom + 1, argb(alpha, 0x000000));
        g.fill(x0, top, x1, bottom, argb(alpha, 0x2A2A2A));

        // Live speed fill, with a lit left column and shaded right column like vanilla's bars.
        SpeedsterFx fx = SpeedFxManager.local();
        double mps = fx == null || !data.active() ? 0 : fx.speed * 20.0;
        int fill = (int) Math.round(Mth.clamp(mps / SCALE_MPS, 0, 1) * innerH);
        if (fill > 0) {
            int fy = bottom - fill;
            g.fill(x0, fy, x1, bottom, argb(alpha, color.ui));
            g.fill(x0, fy, x0 + 1, bottom, argb(alpha, lighten(color.ui, 0.45f)));
            g.fill(x1 - 1, fy, x1, bottom, argb(alpha, shade(color.ui, 0.72f)));
        }

        // Mach marks: a line across the bar plus a short tick outside it, labelled M1..M3.
        for (int mach = 1; mach <= 3; mach++) {
            int y = bottom - (int) Math.round(innerH * mach / 3.0);
            g.fill(x0, y, x1, y + 1, argb(alpha * 0.85f, 0x000000));
            g.fill(x0 - 3, y, x0 - 1, y + 1, argb(alpha, 0xFFFFFF));
            String label = "M" + mach;
            g.drawString(font, label, x0 - 4 - font.width(label), y - 3, argb(alpha, 0xFFFFFF), true);
        }

        // Selected level's top speed: a small notch on the right of the bar.
        if (data.active()) {
            double target = SpeedLevels.speedMps(data.level());
            int ty = bottom - (int) Math.round(Mth.clamp(target / SCALE_MPS, 0, 1) * innerH);
            int nx = x1 + 1;
            g.fill(nx, ty - 1, nx + 1, ty + 2, argb(alpha, 0xFFFFFF));
            g.fill(nx + 1, ty, nx + 2, ty + 1, argb(alpha, 0xFFFFFF));
        }

        // Live speed readout under the bar, right-aligned to it.
        String speed = Math.round(mps) + " m/s";
        g.drawString(font, speed, right - font.width(speed), bottom + 4, argb(alpha, data.active() ? 0xFFFFFF : 0xA0A0A0), true);
    }

    /** Streaks radiating from the screen centre, rerolled every tick so they flicker past like scenery. */
    private static void drawSpeedLines(GuiGraphics g, Minecraft mc, int w, int h, float speed, LightningColor color) {
        if (speed < 0.12f) return;
        float k = (speed - 0.12f) / 0.88f;
        RandomSource random = RandomSource.create(mc.player.tickCount * 341873128712L);
        float cx = w / 2f, cy = h / 2f;
        float maxR = Mth.sqrt(cx * cx + cy * cy);
        int count = 10 + (int) (50 * k);

        var pose = g.pose();
        for (int i = 0; i < count; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float r0 = maxR * (0.45f + random.nextFloat() * 0.35f) * (1.05f - 0.3f * k);
            float len = maxR * (0.15f + random.nextFloat() * 0.35f) * (0.6f + 0.7f * k);
            int thickness = random.nextFloat() < 0.25f ? 2 : 1;
            int rgb = random.nextFloat() < 0.35f ? color.ui : 0xFFFFFF;
            float a = k * (0.12f + random.nextFloat() * 0.3f);

            pose.pushPose();
            pose.translate(cx, cy, 0);
            pose.mulPose(Axis.ZP.rotation(angle));
            g.fillGradient(0, (int) r0, thickness, (int) (r0 + len), argb(0, rgb), argb(a, rgb));
            pose.popPose();
        }
    }

    /** Mix towards white by {@code f} (0..1). */
    private static int lighten(int rgb, float f) {
        int r = (rgb >> 16) & 0xFF, gr = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        r += (int) ((255 - r) * f);
        gr += (int) ((255 - gr) * f);
        b += (int) ((255 - b) * f);
        return (r << 16) | (gr << 8) | b;
    }

    private static int shade(int rgb, float f) {
        int r = (int) (((rgb >> 16) & 0xFF) * f), gr = (int) (((rgb >> 8) & 0xFF) * f), b = (int) ((rgb & 0xFF) * f);
        return (r << 16) | (gr << 8) | b;
    }

    private static int argb(float alpha, int rgb) {
        int a = Mth.clamp((int) (alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private SpeedHud() {}
}
