package com.speedforce.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.speedforce.network.SpeedControlPayload;
import com.speedforce.power.SpeedAbility;
import com.speedforce.power.SpeedMotion;
import com.speedforce.power.SpeedPowerHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Default binds: V toggles super speed, G / B step the speed level up / down (a tight cluster next to WASD, none of
 * which vanilla uses). Holding G or B keeps stepping, so sweeping across all the levels is quick. H (hold) phases
 * through walls; J toggles the idle vibration visual. All rebindable.
 */
public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.speedforce";

    /** Ticks a level key must be held before it starts repeating, and the repeat interval. */
    private static final int REPEAT_DELAY = 8;
    private static final int REPEAT_INTERVAL = 2;

    public static final KeyMapping TOGGLE = new KeyMapping("key.speedforce.toggle", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping SPEED_UP = new KeyMapping("key.speedforce.speed_up", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping SPEED_DOWN = new KeyMapping("key.speedforce.speed_down", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    /** Hold to phase horizontally through walls (any lightning colour); you vibrate while passing through. */
    public static final KeyMapping PHASE = new KeyMapping("key.speedforce.phase",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    /** Toggleable speedster abilities, one key each (more will join this list). */
    public static final KeyMapping ABILITY_VIBRATION = new KeyMapping("key.speedforce.ability.idle_vibration",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY);

    private static int upHeld;
    private static int downHeld;

    static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(SPEED_UP);
        event.register(SPEED_DOWN);
        event.register(PHASE);
        event.register(ABILITY_VIBRATION);
    }

    /** Called every client tick. */
    static void handleInput(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) return;
        while (TOGGLE.consumeClick()) send(SpeedPowerHandler.Action.TOGGLE);
        while (SPEED_UP.consumeClick()) send(SpeedPowerHandler.Action.SPEED_UP);
        while (SPEED_DOWN.consumeClick()) send(SpeedPowerHandler.Action.SPEED_DOWN);
        while (ABILITY_VIBRATION.consumeClick()) {
            PacketDistributor.sendToServer(new SpeedControlPayload(SpeedPowerHandler.Action.TOGGLE_ABILITY,
                    SpeedAbility.VIBRATION.ordinal()));
        }
        // Phase is held, not toggled. The local player predicts with the same state it sends, and the packet is
        // sent before the next movement packet, so client and server resolve the same moves.
        SpeedMotion motion = SpeedMotion.of(mc.player);
        boolean phase = PHASE.isDown();
        if (phase != motion.phaseHeld) {
            motion.phaseHeld = phase;
            PacketDistributor.sendToServer(new SpeedControlPayload(SpeedPowerHandler.Action.PHASE, phase ? 1 : 0));
        }
        upHeld = repeat(SPEED_UP, upHeld, SpeedPowerHandler.Action.SPEED_UP);
        downHeld = repeat(SPEED_DOWN, downHeld, SpeedPowerHandler.Action.SPEED_DOWN);
    }

    private static int repeat(KeyMapping key, int held, SpeedPowerHandler.Action action) {
        if (!key.isDown()) return 0;
        held++;
        if (held > REPEAT_DELAY && (held - REPEAT_DELAY) % REPEAT_INTERVAL == 0) send(action);
        return held;
    }

    private static void send(SpeedPowerHandler.Action action) {
        PacketDistributor.sendToServer(new SpeedControlPayload(action));
    }

    private ModKeyMappings() {}
}
