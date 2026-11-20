package com.speedforce.power;

import com.speedforce.SpeedForce;
import com.speedforce.config.SpeedForceConfig;
import com.speedforce.network.SpeedStatePayload;
import com.speedforce.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side brain of the speedster power: validates requests, owns the attachment, applies attribute modifiers,
 * resolves supersonic collisions and replicates state to clients. Clients only send control requests.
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

    /**
     * Permanently bond the player to the Speed Force with the given lightning colour (the colour marks how they got
     * their speed) and power them up. Returns false if they already were a speedster.
     */
    public static boolean grantPowers(ServerPlayer player, LightningColor color) {
        SpeedData data = player.getData(ModAttachments.SPEED);
        if (data.speedster()) return false;
        set(player, data.withSpeedster(true).withActive(true).withColor(color));
        return true;
    }

    /** Admin/testing: change a speedster's lightning colour. */
    public static void setColor(ServerPlayer player, LightningColor color) {
        set(player, player.getData(ModAttachments.SPEED).withColor(color));
    }

    /** Admin/testing: remove a player's speed powers entirely. */
    public static void revoke(ServerPlayer player) {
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
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, SpeedStatePayload.of(player, data));
    }

    // ------------------------------------------------------------------ ticking (both sides)

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        SpeedMotion motion = SpeedMotion.update(player);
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
            supersonicCollisions(serverPlayer, motion);
        }
    }

    /**
     * Above the collision speed (Mach 1 by default), hostile mobs anywhere along the path swept this tick take heavy
     * damage and get flung aside: at these speeds you run straight through them.
     */
    private static void supersonicCollisions(ServerPlayer player, SpeedMotion motion) {
        double damage = SpeedForceConfig.getOr(SpeedForceConfig.COLLISION_DAMAGE, 50.0);
        double minSpeed = SpeedForceConfig.getOr(SpeedForceConfig.COLLISION_MIN_SPEED, 343.0);
        if (damage <= 0 || motion.prevPos == null || motion.raw * 20.0 < minSpeed) return;

        Vec3 to = player.position();
        Vec3 from = motion.prevPos;
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() < 1.0E-6) return;
        Vec3 dir = delta.normalize();
        double mid = player.getBbHeight() * 0.5;
        Vec3 a = from.add(0, mid, 0);
        Vec3 b = to.add(0, mid, 0);

        ServerLevel level = player.serverLevel();
        AABB swept = player.getBoundingBox().expandTowards(delta.scale(-1)).inflate(1.0);
        for (Entity entity : level.getEntities(player, swept, e -> isRunThroughTarget(player, e))) {
            AABB box = entity.getBoundingBox().inflate(player.getBbWidth() * 0.5 + 0.3);
            if (box.clip(a, b).isEmpty() && !box.contains(a) && !box.contains(b)) continue;
            LivingEntity target = (LivingEntity) entity;
            float healthBefore = target.getHealth();
            if (target.hurt(player.damageSources().playerAttack(player), (float) damage)) {
                SpeedForce.LOGGER.debug("SpeedForce: supersonic hit {} for {} damage at {} m/s (health {} -> {})",
                        target.getType().getDescriptionId(), damage, Math.round(motion.raw * 20.0), healthBefore, target.getHealth());
                Vec3 side = new Vec3(-dir.z, 0, dir.x);
                double sign = side.dot(target.position().subtract(from)) >= 0 ? 1 : -1;
                target.push(dir.x * 1.2 + side.x * sign * 0.8, 0.5, dir.z * 1.2 + side.z * sign * 0.8);
                target.hurtMarked = true;
                level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.5), target.getZ(), 20, 0.3, 0.4, 0.3, 0.6);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                        SoundSource.PLAYERS, 1.0f, 0.8f);
            }
        }
    }

    private static boolean isRunThroughTarget(ServerPlayer player, Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive() || living instanceof Player) return false;
        if (living instanceof Enemy) return true;
        return living instanceof Mob mob && mob.getTarget() == player;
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
