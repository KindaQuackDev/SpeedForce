package com.speedforce.client;

import com.speedforce.SpeedForce;
import com.speedforce.client.fx.CameraEffects;
import com.speedforce.client.fx.SpeedFxManager;
import com.speedforce.client.fx.SpeedHud;
import com.speedforce.client.fx.SpeedPostEffect;
import com.speedforce.client.render.LightningRenderer;
import com.speedforce.client.render.SpeedsterTraitsRenderer;
import com.speedforce.power.SpeedStates;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only entry point: input, rendering, audio and camera effects. */
@Mod(value = SpeedForce.MODID, dist = Dist.CLIENT)
public final class SpeedForceClient {
    public SpeedForceClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SpeedForceClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modBus.addListener(ModKeyMappings::register);
        modBus.addListener(SpeedsterTraitsRenderer::addLayers);
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(SpeedForce.id("speed_hud"), SpeedHud::render));
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(SpeedPostEffect.reloadListener()));

        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(SpeedForceClient::onClientTick);
        game.addListener(LightningRenderer::onRenderLevelStage);
        game.addListener(SpeedsterTraitsRenderer::onRenderPlayerPre);
        game.addListener(SpeedsterTraitsRenderer::onRenderPlayerPost);
        game.addListener(SpeedsterTraitsRenderer::onRenderHand);
        game.addListener(SpeedPostEffect::onRenderLevelStage);
        game.addListener(CameraEffects::onComputeFovModifier);
        game.addListener(CameraEffects::onComputeFov);
        game.addListener(CameraEffects::onComputeCameraAngles);
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            SpeedStates.clearClient();
            SpeedFxManager.clear();
        });
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ModKeyMappings.handleInput(mc);
        if (mc.level == null || mc.player == null) {
            SpeedFxManager.clear();
            return;
        }
        if (mc.isPaused()) return;
        SpeedFxManager.tick(mc);
        CameraEffects.tick(mc);
        SpeedHud.tick(mc);
    }
}
