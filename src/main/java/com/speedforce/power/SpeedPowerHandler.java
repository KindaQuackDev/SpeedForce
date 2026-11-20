package com.speedforce.power;

import com.speedforce.SpeedForce;
import com.speedforce.config.SpeedForceConfig;
import com.speedforce.network.SpeedStatePayload;
import com.speedforce.registry.ModAttachments;
import com.speedforce.registry.ModItems;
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
 * and replicates state to clients. Clients never decide anything on their own; they only send control requests.
 */
public final class SpeedPowerHandler {
    private static final ResourceLocation SPEED_ID = SpeedForce.id("super_speed");
    private static final ResourceLocation STEP_ID = SpeedForce.id("speedster_step");
    private static final ResourceLocation SAFE_FALL_ID = SpeedForce.id("speedster_safe_fall");
    private static final ResourceLocation ATTACK_ID = SpeedForce.id("speedster_attack_speed");

    public enum Action { TOGGLE, SPEED_UP, SPEED_DOWN }

    public static void registerEvents(IEventBus bus) {
        bus.addListener(SpeedPowerHandler::onPlayerTick);
        bus.addListener(SpeedPowerHandler::onStartTracking);
        bus.addListener(SpeedPowerHandler::onLogin);
        bus.addListener(SpeedPowerHandler::onRespawn);
        bus.addListener(SpeedPowerHandler::onChangeDimension);
    }

    // ------------------------------------------------------------------ requests

    public static void handle(ServerPlayer player, Action action) {
        switch (action) {
            case TOGGLE -> toggle(player);
            case SPEED_UP -> changeLevel(player, 1);
            case SPEED_DOWN -> changeLevel(player, -1);
        }
    }

    public static void toggle(ServerPlayer player) {
        SpeedData data = player.getData(ModAttachments.SPEED);
        if (!data.active() && !hasStone(player)) {
            player.displayClientMessage(Component.translatable("message.speedforce.no_stone").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        set(player, data.withActive(!data.active()));
    }

    public static void changeLevel(ServerPlayer player, int delta) {
        if (!hasStone(player)) {
            player.displayClientMessage(Component.translatable("message.speedforce.no_stone").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        SpeedData data = player.getData(ModAttachments.SPEED);
        int level = SpeedLevels.clamp(data.level() + delta);
        if (level != data.level()) {
            set(player, data.withLevel(level));
        }
    }

    public static boolean hasStone(Player player) {
        return player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.PHILOSOPHERS_STONE.get()));
    }

    private static void set(ServerPlayer player, SpeedData data) {
        player.setData(ModAttachments.SPEED, data);
        applyModifiers(player, data);
        sync(player, data);
    }

    private static void sync(ServerPlayer player, SpeedData data) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, SpeedStatePayload.of(player, data));
    }

    // ------------------------------------------------------------------ ticking

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SpeedData data = player.getData(ModAttachments.SPEED);

        if (data.active() && player.tickCount % 10 == 0 && !hasStone(player)) {
            data = data.withActive(false);
            set(player, data);
            player.displayClientMessage(Component.translatable("message.speedforce.lost_stone").withStyle(ChatFormatting.GOLD), true);
        }

        // Idempotent: only touches attributes when something actually changed (config reloads, relogs, ...).
        applyModifiers(player, data);

        if (data.active()) {
            player.resetFallDistance();
            double hunger = SpeedForceConfig.getOr(SpeedForceConfig.HUNGER_PER_LEVEL, 0.003);
            if (hunger > 0 && player.isSprinting()) {
                player.causeFoodExhaustion((float) (hunger * data.level()));
            }
        }
    }

    private static void applyModifiers(Player player, SpeedData data) {
        int level = data.effectiveLevel();
        boolean on = level > 0;
        setModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID,
                on ? SpeedLevels.multiplier(level) - 1.0 : 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.STEP_HEIGHT, STEP_ID,
                on ? SpeedForceConfig.getOr(SpeedForceConfig.STEP_HEIGHT_BONUS, 0.5) : 0.0, AttributeModifier.Operation.ADD_VALUE);
        setModifier(player, Attributes.SAFE_FALL_DISTANCE, SAFE_FALL_ID,
                on ? SpeedForceConfig.getOr(SpeedForceConfig.SAFE_FALL_BONUS, 12.0) : 0.0, AttributeModifier.Operation.ADD_VALUE);
        setModifier(player, Attributes.ATTACK_SPEED, ATTACK_ID,
                on ? SpeedForceConfig.getOr(SpeedForceConfig.ATTACK_SPEED_BONUS_PER_LEVEL, 0.1) * level : 0.0,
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
            PacketDistributor.sendToPlayer(watcher, SpeedStatePayload.of(target, target.getData(ModAttachments.SPEED)));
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
            // Dying knocks you out of the Speed Force; your chosen level is remembered.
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
