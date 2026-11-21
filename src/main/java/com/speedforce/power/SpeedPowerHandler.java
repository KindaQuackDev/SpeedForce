package com.speedforce.power;

import com.speedforce.SpeedForce;
import com.speedforce.config.SpeedForceConfig;
import com.speedforce.network.PhaseStatePayload;
import com.speedforce.network.SpeedStatePayload;
import com.speedforce.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side brain of the speedster power: validates requests, owns the attachment, applies attribute modifiers
 * and replicates state to clients. Clients only send control requests.
 */
public final class SpeedPowerHandler {
    private static final ResourceLocation SPEED_ID = SpeedForce.id("super_speed");
    private static final ResourceLocation STEP_ID = SpeedForce.id("speedster_step");
    private static final ResourceLocation SAFE_FALL_ID = SpeedForce.id("speedster_safe_fall");
    private static final ResourceLocation ATTACK_ID = SpeedForce.id("speedster_attack_speed");

    public enum Action { TOGGLE, SPEED_UP, SPEED_DOWN, TOGGLE_ABILITY, PHASE }

    /** Players within this distance get state updates immediately (beyond the max entity tracking range of 512). */
    private static final double SYNC_RANGE_SQ = 520.0 * 520.0;

    public static void registerEvents(IEventBus bus) {
        bus.addListener(SpeedPowerHandler::onPlayerTick);
        bus.addListener(SpeedPowerHandler::onStartTracking);
        bus.addListener(SpeedPowerHandler::onLogin);
        bus.addListener(SpeedPowerHandler::onRespawn);
        bus.addListener(SpeedPowerHandler::onChangeDimension);
    }

    // ------------------------------------------------------------------ requests

    public static void handle(ServerPlayer player, Action action, int arg) {
        switch (action) {
            case TOGGLE -> toggle(player);
            case SPEED_UP -> changeLevel(player, 1);
            case SPEED_DOWN -> changeLevel(player, -1);
            case TOGGLE_ABILITY -> {
                SpeedAbility ability = SpeedAbility.byId(arg);
                if (ability != null) toggleAbility(player, ability);
            }
            case PHASE -> setPhasing(player, arg != 0);
        }
    }

    /**
     * The phase key was pressed or released. Held state is transient (never saved) and only matters while powered up;
     * it is relayed to everyone near the player so they see the vibration.
     */
    public static void setPhasing(ServerPlayer player, boolean held) {
        SpeedMotion motion = SpeedMotion.of(player);
        if (motion.phaseHeld == held) return;
        motion.phaseHeld = held;
        PhaseStatePayload payload = new PhaseStatePayload(player.getId(), held);
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (other != player && other.level() == player.level() && other.distanceToSqr(player) < SYNC_RANGE_SQ
                    && other.connection != null && other.connection.hasChannel(payload)) {
                PacketDistributor.sendToPlayer(other, payload);
            }
        }
    }

    /** Switch a speedster ability on or off (any lightning colour). */
    public static void toggleAbility(ServerPlayer player, SpeedAbility ability) {
        SpeedData data = player.getData(ModAttachments.SPEED);
        if (!data.speedster()) {
            notConnected(player);
            return;
        }
        boolean enabled = !data.has(ability);
        set(player, data.withAbility(ability, enabled));
        player.displayClientMessage(Component.translatable(enabled ? "message.speedforce.ability.on" : "message.speedforce.ability.off",
                ability.displayName()).withStyle(enabled ? ChatFormatting.GOLD : ChatFormatting.GRAY), true);
    }

    /**
     * Permanently bond the player to the Speed Force with the given lightning colour (the colour marks how they got
     * their speed) and power them up. Returns false if they already were a permanent speedster.
     */
    public static boolean grantPowers(ServerPlayer player, LightningColor color) {
        SpeedData data = player.getData(ModAttachments.SPEED);
        // Borrowed (Velocity 9) powers become permanent, with the new origin's colour.
        if (data.speedster() && !Velocity9Handler.makePermanent(player)) return false;
        set(player, data.withSpeedster(true).withActive(true).withColor(color));
        return true;
    }

    /** Admin/testing: change a speedster's lightning colour. */
    public static void setColor(ServerPlayer player, LightningColor color) {
        set(player, player.getData(ModAttachments.SPEED).withColor(color));
    }

    /** Admin/testing: set a speedster's selected level (capped by the server's max level). */
    public static void setLevel(ServerPlayer player, int level) {
        set(player, player.getData(ModAttachments.SPEED).withLevel(Math.max(1, Math.min(SpeedLevels.maxLevel(), level))));
    }

    /** Admin/testing: remove a player's speed powers entirely. */
    public static void revoke(ServerPlayer player) {
        Velocity9Handler.clearTemporary(player);
        set(player, player.getData(ModAttachments.SPEED).withSpeedster(false));
    }

    public static void toggle(ServerPlayer player) {
        SpeedData data = player.getData(ModAttachments.SPEED);
        if (!data.speedster()) {
            notConnected(player);
            return;
        }
        set(player, data.withActive(!data.active()));
    }

    public static void changeLevel(ServerPlayer player, int delta) {
        SpeedData data = player.getData(ModAttachments.SPEED);
        if (!data.speedster()) {
            notConnected(player);
            return;
        }
        int level = Math.max(1, Math.min(SpeedLevels.maxLevel(), data.level() + delta));
        if (level != data.level()) {
            set(player, data.withLevel(level));
        }
    }

    private static void notConnected(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("message.speedforce.not_connected").withStyle(ChatFormatting.GRAY), true);
    }

    private static void set(ServerPlayer player, SpeedData data) {
        player.setData(ModAttachments.SPEED, data);
        applyModifiers(player, data);
        sync(player, data);
    }

    private static void sync(ServerPlayer player, SpeedData data) {
        // To the player and everyone near enough to see them; players further away get the state when they start
        // tracking. Only connections that negotiated the channel get it (NeoForge throws otherwise, e.g. for fake
        // players).
        SpeedStatePayload payload = SpeedStatePayload.of(player, data);
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (other == player || (other.level() == player.level() && other.distanceToSqr(player) < SYNC_RANGE_SQ)) {
                sendIfSupported(other, payload);
            }
        }
    }

    private static void sendIfSupported(ServerPlayer target, SpeedStatePayload payload) {
        if (target.connection != null && target.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(target, payload);
        }
    }

    // ------------------------------------------------------------------ ticking (both sides)

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        SpeedMotion.update(player);
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        SpeedData data = serverPlayer.getData(ModAttachments.SPEED);
        if (data.level() > SpeedLevels.maxLevel()) {
            data = data.withLevel(SpeedLevels.maxLevel());
            set(serverPlayer, data);
        }

        // Idempotent: only touches attributes when something actually changed (config reloads, relogs, ...).
        applyModifiers(serverPlayer, data);

        if (data.active()) {
            serverPlayer.resetFallDistance();
            double hunger = SpeedForceConfig.getOr(SpeedForceConfig.HUNGER_AT_TOP, 0.06);
            if (hunger > 0 && serverPlayer.isSprinting()) {
                serverPlayer.causeFoodExhaustion((float) (hunger * SpeedLevels.fraction(data.level())));
            }
        }
    }

    private static void applyModifiers(Player player, SpeedData data) {
        int level = data.effectiveLevel();
        boolean on = level > 0;
        float fraction = SpeedLevels.fraction(level);
        setModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID,
                on ? SpeedLevels.multiplier(level) - 1.0 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.STEP_HEIGHT, STEP_ID,
                on ? SpeedForceConfig.getOr(SpeedForceConfig.STEP_HEIGHT_BONUS, 0.5) : 0.0, AttributeModifier.Operation.ADD_VALUE);
        setModifier(player, Attributes.SAFE_FALL_DISTANCE, SAFE_FALL_ID,
                on ? SpeedForceConfig.getOr(SpeedForceConfig.SAFE_FALL_BONUS, 12.0) : 0.0, AttributeModifier.Operation.ADD_VALUE);
        setModifier(player, Attributes.ATTACK_SPEED, ATTACK_ID,
                on ? SpeedForceConfig.getOr(SpeedForceConfig.ATTACK_SPEED_BONUS_AT_TOP, 1.5) * fraction : 0.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void setModifier(Player player, Holder<Attribute> attribute, ResourceLocation id, double amount,
                                    AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier existing = instance.getModifier(id);
        if (amount == 0.0) {
            if (existing != null) instance.removeModifier(id);
            return;
        }
        if (existing != null) {
            if (existing.amount() == amount && existing.operation() == operation) return;
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }

    // ------------------------------------------------------------------ replication

    private static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            sendIfSupported(watcher, SpeedStatePayload.of(target, target.getData(ModAttachments.SPEED)));
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SpeedData data = player.getData(ModAttachments.SPEED);
            applyModifiers(player, data);
            sync(player, data);
        }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Dying knocks you out of the Speed Force for now; the bond and your chosen level are permanent.
            set(player, player.getData(ModAttachments.SPEED).withActive(false));
        }
    }

    private static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player, player.getData(ModAttachments.SPEED));
        }
    }

    private SpeedPowerHandler() {}
}
