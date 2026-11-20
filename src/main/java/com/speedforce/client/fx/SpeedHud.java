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

/** Screen-space effects: radial speed lines, impact flashes, the level-shift banner and the speedometer. */
public final class SpeedHud {
    private static final int LEVEL_BANNER_TICKS = 40;
    private static final int METER_LINGER_TICKS = 60;

    private static int bannerTicks;
    private static int bannerLevel;
    private static boolean bannerUp;
    private static int activateFlash;
    private static int boomFlash;
    private static int meterTicks;

    public static void onLevelChanged(int level, boolean up) {
        bannerTicks = LEVEL_BANNER_TICKS;
        bannerLevel = level;
        bannerUp = up;
        meterTicks = METER_LINGER_TICKS;
    }

    public static void onActivated(boolean on) {
        activateFlash = on ? 10 : 0;
        meterTicks = METER_LINGER_TICKS;
        if (on) {
            bannerTicks = LEVEL_BANNER_TICKS;
            bannerLevel = SpeedStates.get(Minecraft.getInstance().player).level();
            bannerUp = true;
        }
    }

    public static void onSonicBoom() {
        boomFlash = 8;
    }

    public static void tick(Minecraft mc) {
        if (bannerTicks > 0) bannerTicks--;
        if (activateFlash > 0) activateFlash--;
        if (boomFlash > 0) boomFlash--;
        if (SpeedStates.isActive(mc.player)) meterTicks = METER_LINGER_TICKS;
        else if (meterTicks > 0) meterTicks--;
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

        if (!SpeedForceClientConfig.get(SpeedForceClientConfig.SHOW_HUD, true)) return;
        if (bannerTicks > 0) drawBanner(g, mc.font, w, h, pt, color);
        if (meterTicks > 0) drawMeter(g, mc, w, h, pt, data);
    }

    // ------------------------------------------------------------------ pieces

    /** Streaks radiating from the screen centre, rerolled every tick so they flicker past like scenery. */
    private static void drawSpeedLines(GuiGraphics g, Minecraft mc, int w, int h, float speed, LightningColor color) {
        if (speed < 0.12f) return;
        float k = (speed - 0.12f) / 0.88f;
        RandomSource random = RandomSource.create(mc.player.tickCount * 341873128712L);
        float cx = w / 2f, cy = h / 2f;
        float maxR = Mth.sqrt(cx * cx + cy * cy);
        int count = 10 + (int) (40 * k);

        var pose = g.pose();
        for (int i = 0; i < count; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float r0 = maxR * (0.45f + random.nextFloat() * 0.35f) * (1.05f - 0.25f * k);
            float len = maxR * (0.15f + random.nextFloat() * 0.35f) * (0.6f + 0.6f * k);
            int thickness = random.nextFloat() < 0.25f ? 2 : 1;
            int rgb = random.nextFloat() < 0.35f ? color.mid : 0xFFFFFF;
            float alpha = k * (0.12f + random.nextFloat() * 0.3f);

            pose.pushPose();
            pose.translate(cx, cy, 0);
            pose.mulPose(Axis.ZP.rotation(angle));
            // Gradient runs along +Y in the rotated frame: transparent near the centre, solid toward the edge.
            g.fillGradient(0, (int) r0, thickness, (int) (r0 + len), argb(0, rgb), argb(alpha, rgb));
            pose.popPose();
        }
    }

    private static void drawBanner(GuiGraphics g, Font font, int w, int h, float pt, LightningColor color) {
        float t = (bannerTicks - pt) / LEVEL_BANNER_TICKS;
        float a = Mth.clamp(t * 3f, 0f, 1f);
        if (a < 0.03f) return;
        float rise = (1f - t) * 6f;
        Component text = Component.translatable("hud.speedforce.banner", bannerLevel, SpeedLevels.name(bannerLevel));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2f, h / 2f + 28 - rise, 0);
        float scale = 1.5f + (bannerUp ? 0.25f : 0f) * Mth.clamp((t - 0.75f) * 4f, 0f, 1f);
        pose.scale(scale, scale, 1f);
        int tw = font.width(text);
        g.drawString(font, text, -tw / 2, -font.lineHeight / 2, argb(a, color.mid), true);
        pose.popPose();
    }

    private static void drawMeter(GuiGraphics g, Minecraft mc, int w, int h, float pt, SpeedData data) {
        float a = Mth.clamp((meterTicks - pt) / 20f, 0f, 1f);
        if (a < 0.03f) return;
        LightningColor color = data.color();
        Font font = mc.font;
        int pipW = 9, pipH = 5, gap = 2;
        int width = SpeedLevels.MAX_LEVEL * (pipW + gap) - gap;
        int x = w - width - 8;
        int y = h - 44;

        g.fill(x - 4, y - 4, x + width + 4, y + 34, argb(a * 0.45f, 0x000000));

        Component title = Component.translatable("hud.speedforce.title");
        g.drawString(font, title, x, y, argb(a, data.active() ? color.mid : 0x9A9A9A), true);
        String lv = "LV " + data.level();
        g.drawString(font, lv, x + width - font.width(lv), y, argb(a, data.active() ? color.core : 0xBBBBBB), true);

        int pipY = y + 11;
        float pulse = 0.65f + 0.35f * Mth.sin((mc.player.tickCount + pt) * 0.6f);
        for (int i = 0; i < SpeedLevels.MAX_LEVEL; i++) {
            int px = x + i * (pipW + gap);
            boolean filled = i < data.level();
            int rgb;
            float pa;
            if (!filled) { rgb = 0x3A3A3A; pa = a * 0.8f; }
            else if (!data.active()) { rgb = 0x8A6A4A; pa = a; }
            else if (i == data.level() - 1) { rgb = color.core; pa = a * pulse; }
            else { rgb = color.mid; pa = a; }
            g.fill(px, pipY, px + pipW, pipY + pipH, argb(pa, rgb));
        }

        SpeedsterFx fx = SpeedFxManager.local();
        double kmh = fx == null ? 0 : fx.speed * 20.0 * 3.6;
        Component name = data.active() ? SpeedLevels.name(data.level()) : Component.translatable("hud.speedforce.offline");
        g.drawString(font, name, x, y + 21, argb(a, 0xE0E0E0), true);
        String speedText = String.format("%d km/h", Math.round(kmh));
        g.drawString(font, speedText, x + width - font.width(speedText), y + 21, argb(a, 0xFFFFFF), true);
    }

    private static int argb(float alpha, int rgb) {
        int a = Mth.clamp((int) (alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private SpeedHud() {}
}
