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

/** Screen-space effects: radial speed lines, impact flashes, level / Mach banners and the speedometer. */
public final class SpeedHud {
    private static final int BANNER_TICKS = 40;
    private static final int METER_LINGER_TICKS = 60;

    private static int bannerTicks;
    private static Component bannerText = Component.empty();
    private static boolean bannerBig;
    private static int activateFlash;
    private static int boomFlash;
    private static int meterTicks;

    public static void onLevelChanged(int level, boolean up) {
        int mach = SpeedLevels.machOf(level);
        Component speed = Component.translatable("hud.speedforce.mps", Math.round(SpeedLevels.speedMps(level)));
        bannerText = mach > 0
                ? Component.translatable("hud.speedforce.banner_mach", SpeedLevels.title(level), speed)
                : Component.translatable("hud.speedforce.banner", level, speed);
        bannerBig = mach > 0;
        bannerTicks = BANNER_TICKS;
        meterTicks = METER_LINGER_TICKS;
    }

    public static void onActivated(boolean on) {
        activateFlash = on ? 10 : 0;
        meterTicks = METER_LINGER_TICKS;
        if (on) onLevelChanged(SpeedStates.get(Minecraft.getInstance().player).level(), true);
    }

    public static void onSonicBoom(int mach) {
        boomFlash = 8;
        bannerText = Component.translatable("speedforce.mach." + mach);
        bannerBig = true;
        bannerTicks = BANNER_TICKS;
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

        if (!SpeedForceClientConfig.get(SpeedForceClientConfig.SHOW_HUD, true) || !data.speedster()) return;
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
        int count = 10 + (int) (50 * k);

        var pose = g.pose();
        for (int i = 0; i < count; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float r0 = maxR * (0.45f + random.nextFloat() * 0.35f) * (1.05f - 0.3f * k);
            float len = maxR * (0.15f + random.nextFloat() * 0.35f) * (0.6f + 0.7f * k);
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
        float t = (bannerTicks - pt) / BANNER_TICKS;
        float a = Mth.clamp(t * 3f, 0f, 1f);
        if (a < 0.03f) return;
        float rise = (1f - t) * 6f;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w / 2f, h / 2f + 28 - rise, 0);
        float scale = bannerBig ? 2.0f + 0.4f * Mth.clamp((t - 0.75f) * 4f, 0f, 1f) : 1.5f;
        pose.scale(scale, scale, 1f);
        int tw = font.width(bannerText);
        g.drawString(font, bannerText, -tw / 2, -font.lineHeight / 2, argb(a, bannerBig ? color.core : color.mid), true);
        pose.popPose();
    }

    private static void drawMeter(GuiGraphics g, Minecraft mc, int w, int h, float pt, SpeedData data) {
        float a = Mth.clamp((meterTicks - pt) / 20f, 0f, 1f);
        if (a < 0.03f) return;
        LightningColor color = data.color();
        Font font = mc.font;
        int width = 168;
        int x = w - width - 8;
        int y = h - 44;

        g.fill(x - 4, y - 4, x + width + 4, y + 34, argb(a * 0.45f, 0x000000));

        Component title = Component.translatable("hud.speedforce.title");
        g.drawString(font, title, x, y, argb(a, data.active() ? color.mid : 0x9A9A9A), true);
        Component levelText = SpeedLevels.title(data.level());
        g.drawString(font, levelText, x + width - font.width(levelText), y, argb(a, data.active() ? color.core : 0xBBBBBB), true);

        // Level bar: filled up to the selected level, with tick marks at Mach 1, 2 and 3.
        int barY = y + 11, barH = 5;
        int maxLevel = SpeedLevels.MAX_LEVEL;
        int filled = Math.round(width * data.level() / (float) maxLevel);
        float pulse = 0.75f + 0.25f * Mth.sin((mc.player.tickCount + pt) * 0.6f);
        g.fill(x, barY, x + width, barY + barH, argb(a * 0.8f, 0x3A3A3A));
        g.fill(x, barY, x + filled, barY + barH, argb(a * (data.active() ? pulse : 0.8f), data.active() ? color.mid : 0x8A6A4A));
        int cap = SpeedLevels.maxLevel();
        if (cap < maxLevel) {
            int capX = x + Math.round(width * cap / (float) maxLevel);
            g.fill(capX, barY, x + width, barY + barH, argb(a * 0.6f, 0x200000));
        }
        for (int machLevel : new int[]{SpeedLevels.MACH_1_LEVEL, SpeedLevels.MACH_2_LEVEL, SpeedLevels.MACH_3_LEVEL}) {
            int tx = x + Math.round(width * machLevel / (float) maxLevel) - 1;
            g.fill(tx, barY - 1, tx + 1, barY + barH + 1, argb(a, 0xFFFFFF));
        }

        // Selected top speed on the left, live speed (with Mach number once supersonic) on the right.
        SpeedsterFx fx = SpeedFxManager.local();
        double mps = fx == null ? 0 : fx.speed * 20.0;
        Component target = data.active()
                ? Component.translatable("hud.speedforce.target", Math.round(SpeedLevels.speedMps(data.level())))
                : Component.translatable("hud.speedforce.offline");
        g.drawString(font, target, x, y + 21, argb(a, 0xE0E0E0), true);
        String live = mps >= SpeedLevels.MACH_MPS
                ? String.format("M%.1f  %d m/s", mps / SpeedLevels.MACH_MPS, Math.round(mps))
                : String.format("%d m/s", Math.round(mps));
        g.drawString(font, live, x + width - font.width(live), y + 21, argb(a, 0xFFFFFF), true);
    }

    private static int argb(float alpha, int rgb) {
        int a = Mth.clamp((int) (alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private SpeedHud() {}
}
