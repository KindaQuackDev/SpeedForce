package com.speedforce.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.speedforce.SpeedForce;
import com.speedforce.client.fx.SpeedFxManager;
import com.speedforce.client.fx.SpeedsterFx;
import com.speedforce.client.SpeedForceClientConfig;
import com.speedforce.power.LightningColor;
import com.speedforce.power.SpeedAbility;
import com.speedforce.power.SpeedData;
import com.speedforce.power.SpeedStates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Per-speedster body traits ({@link LightningColor.Trait}) while powered up:
 * <ul>
 *   <li>{@code GLOWING_EYES}: emissive red eyes drawn on the face and hat layer (visible in the dark);</li>
 *   <li>the {@link SpeedAbility#VIBRATION} ability (any colour): while standing still, the body jitters by a fresh tiny offset every frame (a rapid
 *       blur, with a humming loop played by {@link SpeedFxManager}); the local player's first-person hands shake
 *       too. Stops while running so it never fights the running effects.</li>
 * </ul>
 */
public final class SpeedsterTraitsRenderer {
    private static final ResourceLocation RED_EYES = SpeedForce.id("textures/entity/red_eyes.png");
    /** Eye pixels plus a dim halo ring, drawn only in the additive emissive pass so the red seems to light the face. */
    private static final ResourceLocation RED_EYES_GLOW = SpeedForce.id("textures/entity/red_eyes_glow.png");
    private static final RandomSource JITTER = RandomSource.create();
    /** Jitter amplitude in blocks at intensity 1.0 (scaled by the client "vibrationIntensity" option). */
    private static final float BODY_JITTER = 0.07f;
    private static final float HAND_JITTER = 0.02f;
    private static final int FULL_BRIGHT = 0xF000F0;

    private static boolean pushed;

    private static boolean hasTrait(Player player, LightningColor.Trait trait) {
        SpeedData data = SpeedStates.get(player);
        return data.active() && data.color().has(trait);
    }

    /**
     * The VIBRATION ability (any lightning colour) shows only while powered up and standing still, so it never fights
     * the running effects.
     */
    private static boolean vibrating(Player player) {
        SpeedData data = SpeedStates.get(player);
        if (!data.active() || !data.has(SpeedAbility.VIBRATION)) return false;
        SpeedsterFx fx = SpeedFxManager.get(player.getId());
        // Also while phasing through a wall, even when moving.
        return fx == null || !fx.moving || fx.insideBlocks;
    }

    // ------------------------------------------------------------------ glowing eyes

    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            EntityRenderer<? extends Player> renderer = event.getSkin(skin);
            if (renderer instanceof PlayerRenderer playerRenderer) {
                playerRenderer.addLayer(new GlowingEyesLayer(playerRenderer));
            }
        }
    }

    private static final class GlowingEyesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        GlowingEyesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
                           float headPitch) {
            if (player.isInvisible() || !hasTrait(player, LightningColor.Trait.GLOWING_EYES)) return;
            // Two passes over the model with a texture that is transparent except two pixels per eye:
            // 1) solid and full-bright, so the eyes are pure bright red whatever the skin underneath;
            // 2) the emissive "eyes" pass (as spiders/endermen use) on top for the glow.
            VertexConsumer solid = buffers.getBuffer(RenderType.entityCutoutNoCull(RED_EYES));
            getParentModel().renderToBuffer(poseStack, solid, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            // Glow: additive halo that gently pulses, so the eyes look lit rather than painted on.
            float pulse = 0.78f + 0.22f * Mth.sin(ageInTicks * 0.25f);
            int c = Mth.clamp((int) (pulse * 255), 0, 255);
            int tint = 0xFF000000 | (c << 16) | (c << 8) | c;
            VertexConsumer glow = buffers.getBuffer(RenderType.eyes(RED_EYES_GLOW));
            getParentModel().renderToBuffer(poseStack, glow, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
        }
    }

    // ------------------------------------------------------------------ vibration

    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        pushed = false;
        if (!vibrating(event.getEntity())) return;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        float k = intensity();
        if (k <= 0) return;
        pose.translate(jitter(BODY_JITTER * k), jitter(BODY_JITTER * 0.5f * k), jitter(BODY_JITTER * k));
        pushed = true;
    }

    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (pushed) {
            event.getPoseStack().popPose();
            pushed = false;
        }
    }

    public static void onRenderHand(RenderHandEvent event) {
        Player player = Minecraft.getInstance().player;
        if (player == null || !vibrating(player)) return;
        float k = intensity();
        event.getPoseStack().translate(jitter(HAND_JITTER * k), jitter(HAND_JITTER * k), 0);
    }

    private static float intensity() {
        return SpeedForceClientConfig.get(SpeedForceClientConfig.VIBRATION_INTENSITY, 1.0).floatValue();
    }

    private static float jitter(float amount) {
        return (JITTER.nextFloat() * 2f - 1f) * amount;
    }

    private SpeedsterTraitsRenderer() {}
}
