package com.speedforce.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.speedforce.SpeedForce;
import com.speedforce.client.SpeedForceClientConfig;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedStates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Full-screen speed shader ({@code assets/speedforce/shaders/post/speed_blur.json}): radial motion blur that leaves
 * the centre of the screen sharp, chromatic fringing toward the edges and a lightning-coloured edge glow.
 * Applied after the world but before the hand and HUD. If the shader fails to load it disables itself.
 */
public final class SpeedPostEffect {
    private static final ResourceLocation CHAIN = SpeedForce.id("shaders/post/speed_blur.json");

    private static PostChain chain;
    private static boolean failed;
    private static int width = -1, height = -1;

    public static ResourceManagerReloadListener reloadListener() {
        return manager -> {
            close();
            failed = false;
        };
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || failed || !SpeedForceClientConfig.get(SpeedForceClientConfig.MOTION_BLUR, true)) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float intensity = CameraEffects.blurIntensity(partialTick);
        if (intensity < 0.02f) return;

        PostChain postChain = getOrLoad(mc);
        if (postChain == null) return;

        RenderTarget main = mc.getMainRenderTarget();
        if (main.width != width || main.height != height) {
            width = main.width;
            height = main.height;
            postChain.resize(width, height);
        }

        LightningColor color = SpeedStates.get(mc.player).color();
        postChain.setUniform("Intensity", intensity);
        postChain.setUniform("TintR", LightningColor.r(color.glow));
        postChain.setUniform("TintG", LightningColor.g(color.glow));
        postChain.setUniform("TintB", LightningColor.b(color.glow));

        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        postChain.process(event.getPartialTick().getGameTimeDeltaTicks());
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
    }

    private static PostChain getOrLoad(Minecraft mc) {
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), CHAIN);
                width = -1;
                height = -1;
            } catch (Exception e) {
                SpeedForce.LOGGER.error("SpeedForce: failed to load speed post effect, disabling it", e);
                failed = true;
                chain = null;
            }
        }
        return chain;
    }

    private static void close() {
        if (chain != null) {
            chain.close();
            chain = null;
        }
    }

    private SpeedPostEffect() {}
}
