package com.speedforce.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.speedforce.SpeedForce;
import com.speedforce.power.LightningColor;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Per-speedster body traits ({@link LightningColor.Trait}) while powered up:
 * <ul>
 *   <li>{@code GLOWING_EYES}: emissive red eyes drawn on the face and hat layer (visible in the dark);</li>
 *   <li>{@code VIBRATION}: the body jitters by a fresh tiny offset every frame, reading as a rapid blur; the local
 *       player's first-person hands shake too.</li>
 * </ul>
 */
public final class SpeedsterTraitsRenderer {
    private static final ResourceLocation RED_EYES = SpeedForce.id("textures/entity/red_eyes.png");
    private static final RandomSource JITTER = RandomSource.create();
    private static final float BODY_JITTER = 0.045f;
    private static final float HAND_JITTER = 0.012f;

    private static boolean pushed;

    private static boolean hasTrait(Player player, LightningColor.Trait trait) {
        SpeedData data = SpeedStates.get(player);
        return data.active() && data.color().has(trait);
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
            // Same technique as vanilla spider/enderman eyes: an emissive, full-bright overlay of the whole model whose
            // texture is transparent except the eye pixels.
            VertexConsumer consumer = buffers.getBuffer(RenderType.eyes(RED_EYES));
            getParentModel().renderToBuffer(poseStack, consumer, 15728640, OverlayTexture.NO_OVERLAY);
        }
    }

    // ------------------------------------------------------------------ vibration

    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        pushed = false;
        if (!hasTrait(event.getEntity(), LightningColor.Trait.VIBRATION)) return;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(jitter(BODY_JITTER), jitter(BODY_JITTER * 0.5f), jitter(BODY_JITTER));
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
        if (player == null || !hasTrait(player, LightningColor.Trait.VIBRATION)) return;
        event.getPoseStack().translate(jitter(HAND_JITTER), jitter(HAND_JITTER), 0);
    }

    private static float jitter(float amount) {
        return (JITTER.nextFloat() * 2f - 1f) * amount;
    }

    private SpeedsterTraitsRenderer() {}
}
