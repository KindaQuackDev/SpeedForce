package com.speedforce.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.speedforce.SpeedForce;
import com.speedforce.client.fx.LightningBolt;
import com.speedforce.client.fx.SpeedFxManager;
import com.speedforce.client.fx.SpeedsterFx;
import com.speedforce.power.LightningColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Renders every live {@link LightningBolt} as camera-facing ribbons in three additive layers: a wide faint glow,
 * a saturated body and a thin white-hot core. Adjacent segments share their edge vertices so bolts read as one
 * continuous channel rather than a chain of sticks.
 */
public final class LightningRenderer {
    /** One ribbon layer: colour source, width multiplier and alpha. */
    private record Layer(int which, float width, float alpha) {
        static final int GLOW = 0, MID = 1, CORE = 2;
    }

    // Additive layers (light) and normally-blended layers (dark / wind) for each style.
    private static final Layer[] ELECTRIC_ADD = {new Layer(Layer.GLOW, 3.6f, 0.26f), new Layer(Layer.MID, 1.5f, 0.5f), new Layer(Layer.CORE, 0.45f, 0.6f)};
    private static final Layer[] DARK_ADD = {new Layer(Layer.GLOW, 2.6f, 0.6f)};
    private static final Layer[] DARK_BLEND = {new Layer(Layer.MID, 1.5f, 0.95f), new Layer(Layer.CORE, 0.6f, 1.0f)};
    private static final Layer[] DEEP_ADD = {new Layer(Layer.GLOW, 3.4f, 0.22f)};
    private static final Layer[] DEEP_BLEND = {new Layer(Layer.MID, 1.4f, 0.9f), new Layer(Layer.CORE, 0.5f, 1.0f)};
    private static final Layer[] WIND_BLEND = {new Layer(Layer.GLOW, 2.4f, 0.10f), new Layer(Layer.MID, 1.0f, 0.2f)};
    private static final Layer[] NONE = {};

    /** Camera-relative ribbon geometry of one bolt for this frame. */
    private record Geometry(LightningBolt bolt, float[] px, float[] py, float[] pz, float[] sx, float[] sy, float[] sz,
                            float[] fade, float brightness) {}

    private static final java.util.List<Geometry> FRAME = new java.util.ArrayList<>();

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        List<LightningBolt> bolts = SpeedFxManager.bolts();
        if (bolts.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        // In 1.21.1 the view rotation lives in the model-view matrix; the stage pose stack is identity, so we feed
        // camera-relative positions straight through.
        Matrix4f pose = event.getPoseStack().last().pose();

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        FRAME.clear();
        frameMaxAhead = Double.NEGATIVE_INFINITY;
        frameClippedBolts = 0;

        for (LightningBolt bolt : bolts) {
            float brightness = bolt.brightness(partialTick);
            if (brightness <= 0.01f) continue;
            Vec3 origin;
            Vec3 clipPos = null;
            Vec3 clipDir = null;
            if (bolt.attachedTo >= 0) {
                Entity owner = mc.level.getEntity(bolt.attachedTo);
                if (owner == null) continue;
                origin = owner.getPosition(partialTick).subtract(cam);
            } else {
                origin = cam.scale(-1);
                // Trail bolts are spawned at the runner's newest tick position, but the runner is drawn at an
                // interpolated position up to one tick behind that (tens of blocks at Mach speeds). Clip everything
                // ahead of where the runner is actually drawn so lightning only ever trails behind them.
                SpeedsterFx fx = bolt.ownerId >= 0 ? SpeedFxManager.get(bolt.ownerId) : null;
                Entity owner = bolt.ownerId >= 0 ? mc.level.getEntity(bolt.ownerId) : null;
                if (fx != null && owner != null && fx.moving) {
                    clipPos = owner.getPosition(partialTick);
                    clipDir = fx.direction;
                }
            }
            Geometry geo = buildGeometry(bolt, origin, brightness, clipPos, clipDir);
            if (geo != null) FRAME.add(geo);
        }
        if (!FRAME.isEmpty()) {
            // Pass 1: everything that emits light. Pass 2: dark bolt bodies and wind streaks, blended normally on top.
            VertexConsumer additive = buffers.getBuffer(SFRenderTypes.LIGHTNING);
            for (Geometry geo : FRAME) emit(additive, pose, geo, additiveLayers(geo.bolt().color));
            buffers.endBatch(SFRenderTypes.LIGHTNING);
            VertexConsumer blended = buffers.getBuffer(SFRenderTypes.LIGHTNING_BLENDED);
            for (Geometry geo : FRAME) emit(blended, pose, geo, blendedLayers(geo.bolt().color));
            buffers.endBatch(SFRenderTypes.LIGHTNING_BLENDED);
            FRAME.clear();
        }
        logTrailCheck();
    }

    // --- debug measurement: how far ahead of the runner any visible trail lightning is drawn (should be < 0) ---
    private static double frameMaxAhead;
    private static int frameClippedBolts;
    private static double windowMaxAhead = Double.NEGATIVE_INFINITY;
    private static double windowMaxSpeed;
    private static long windowStart;

    private static void logTrailCheck() {
        if (!SpeedForce.LOGGER.isDebugEnabled() || frameClippedBolts == 0) return;
        SpeedsterFx local = SpeedFxManager.local();
        windowMaxAhead = Math.max(windowMaxAhead, frameMaxAhead);
        if (local != null) windowMaxSpeed = Math.max(windowMaxSpeed, local.speed * 20.0);
        long now = System.currentTimeMillis();
        if (now - windowStart >= 1000) {
            if (windowStart != 0 && windowMaxAhead > Double.NEGATIVE_INFINITY) {
                SpeedForce.LOGGER.debug("SpeedForce: trail check: furthest visible trail lightning {} blocks ahead of runner"
                        + " (negative = behind), peak speed {} m/s", String.format("%.2f", windowMaxAhead), Math.round(windowMaxSpeed));
            }
            windowStart = now;
            windowMaxAhead = Double.NEGATIVE_INFINITY;
            windowMaxSpeed = 0;
        }
    }

    private static Geometry buildGeometry(LightningBolt bolt, Vec3 origin, float brightness, Vec3 clipPos, Vec3 clipDir) {
        Vec3[] src = bolt.points;
        int n = src.length;
        if (n < 2) return null;

        // Camera-relative positions, per-point ribbon side vectors and per-point alpha.
        float[] px = new float[n], py = new float[n], pz = new float[n];
        float[] sx = new float[n], sy = new float[n], sz = new float[n];
        float[] fade = new float[n];
        for (int i = 0; i < n; i++) {
            px[i] = (float) (src[i].x + origin.x);
            py[i] = (float) (src[i].y + origin.y);
            pz[i] = (float) (src[i].z + origin.z);
        }
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            float tx = px[b] - px[a], ty = py[b] - py[a], tz = pz[b] - pz[a];
            // side = tangent x viewDir (camera sits at the origin)
            float cx = ty * pz[i] - tz * py[i];
            float cy = tz * px[i] - tx * pz[i];
            float cz = tx * py[i] - ty * px[i];
            float len = Mth.sqrt(cx * cx + cy * cy + cz * cz);
            if (len < 1.0E-6f) { cx = 0; cy = 1; cz = 0; len = 1; }
            // Taper both ends so bolts look like they arc out of and into thin air.
            float u = i / (float) (n - 1);
            float taper = 0.3f + 0.7f * Mth.sin((float) Math.PI * Mth.clamp(u * 1.15f, 0f, 1f));
            float w = bolt.halfWidth * taper / len;
            sx[i] = cx * w;
            sy[i] = cy * w;
            sz[i] = cz * w;
            // Fade geometry that comes close to the camera (first person: bolts leaving your own body).
            float dist = Mth.sqrt(px[i] * px[i] + py[i] * py[i] + pz[i] * pz[i]);
            fade[i] = Mth.clamp((dist - 0.45f) / 1.1f, 0f, 1f);
            if (clipPos != null) {
                // Horizontal distance of this point ahead of the runner: > 0 is in front. Fully hidden from just
                // behind the runner forwards, fading in over the first half block behind them.
                double ahead = (src[i].x - clipPos.x) * clipDir.x + (src[i].z - clipPos.z) * clipDir.z;
                fade[i] *= (float) Mth.clamp((-ahead - 0.05) / 0.5, 0.0, 1.0);
                if (fade[i] * brightness > 0.01f) frameMaxAhead = Math.max(frameMaxAhead, ahead);
            }
        }

        if (clipPos != null) frameClippedBolts++;
        return new Geometry(bolt, px, py, pz, sx, sy, sz, fade, brightness);
    }

    private static Layer[] additiveLayers(LightningColor color) {
        return switch (color.style) {
            case ELECTRIC -> ELECTRIC_ADD;
            case DARK -> DARK_ADD;
            case DEEP -> DEEP_ADD;
            case WIND -> NONE;
        };
    }

    private static Layer[] blendedLayers(LightningColor color) {
        return switch (color.style) {
            case ELECTRIC -> NONE;
            case DARK -> DARK_BLEND;
            case DEEP -> DEEP_BLEND;
            case WIND -> WIND_BLEND;
        };
    }

    private static void emit(VertexConsumer consumer, Matrix4f pose, Geometry geo, Layer[] layers) {
        if (layers.length == 0) return;
        LightningColor color = geo.bolt().color;
        float[] px = geo.px(), py = geo.py(), pz = geo.pz(), sx = geo.sx(), sy = geo.sy(), sz = geo.sz(), fade = geo.fade();
        int n = px.length;
        for (Layer layer : layers) {
            int rgb = layer.which() == Layer.GLOW ? color.glow : layer.which() == Layer.MID ? color.mid : color.core;
            float r = LightningColor.r(rgb), g = LightningColor.g(rgb), b = LightningColor.b(rgb);
            float wm = layer.width();
            float baseAlpha = layer.alpha() * geo.brightness();
            for (int i = 0; i < n - 1; i++) {
                int j = i + 1;
                float a0 = baseAlpha * fade[i], a1 = baseAlpha * fade[j];
                if (a0 <= 0.002f && a1 <= 0.002f) continue;
                consumer.addVertex(pose, px[i] - sx[i] * wm, py[i] - sy[i] * wm, pz[i] - sz[i] * wm).setColor(r, g, b, a0);
                consumer.addVertex(pose, px[i] + sx[i] * wm, py[i] + sy[i] * wm, pz[i] + sz[i] * wm).setColor(r, g, b, a0);
                consumer.addVertex(pose, px[j] + sx[j] * wm, py[j] + sy[j] * wm, pz[j] + sz[j] * wm).setColor(r, g, b, a1);
                consumer.addVertex(pose, px[j] - sx[j] * wm, py[j] - sy[j] * wm, pz[j] - sz[j] * wm).setColor(r, g, b, a1);
            }
        }
    }

    private LightningRenderer() {}
}
