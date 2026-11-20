package com.speedforce.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.speedforce.network.SpeedControlPayload;
import com.speedforce.power.SpeedPowerHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Default binds: V toggles super speed, G / B step the speed level up / down (a tight cluster next to WASD, none of
 * which vanilla uses). All rebindable in Controls.
 */
public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.speedforce";

    public static final KeyMapping TOGGLE = new KeyMapping("key.speedforce.toggle", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping SPEED_UP = new KeyMapping("key.speedforce.speed_up", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping SPEED_DOWN = new KeyMapping("key.speedforce.speed_down", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(SPEED_UP);
        event.register(SPEED_DOWN);
    }

    /** Called every client tick. */
    static void handleInput(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) return;
        while (TOGGLE.consumeClick()) send(SpeedPowerHandler.Action.TOGGLE);
        while (SPEED_UP.consumeClick()) send(SpeedPowerHandler.Action.SPEED_UP);
        while (SPEED_DOWN.consumeClick()) send(SpeedPowerHandler.Action.SPEED_DOWN);
    }

    private static void send(SpeedPowerHandler.Action action) {
        PacketDistributor.sendToServer(new SpeedControlPayload(action));
    }

    private ModKeyMappings() {}
}
