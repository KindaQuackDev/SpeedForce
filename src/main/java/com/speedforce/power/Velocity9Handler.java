package com.speedforce.power;

import com.speedforce.registry.ModAttachments;
import com.speedforce.registry.ModBrewing;
import com.speedforce.registry.ModDamageTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Velocity 9 rules (server side): each dose costs a quarter of max health plus {@link #DAMAGE_PER_PREVIOUS_DOSE} for
 * every earlier dose since the player last died. A speedster's lightning turns blue; anyone else borrows the Speed
 * Force (blue lightning) for {@link #TEMP_TICKS_PER_DOSE} ticks per dose, after which the powers fade again. Gaining
 * powers for real ({@link SpeedPowerHandler#grantPowers}) makes borrowed powers permanent.
 */
public final class Velocity9Handler {
    /** Five minutes of borrowed speed per vial. */
    public static final int TEMP_TICKS_PER_DOSE = 5 * 60 * 20;
    /** Extra damage (half a heart) for every dose taken before this one. */
    public static final float DAMAGE_PER_PREVIOUS_DOSE = 1.0f;

    public static void registerEvents(IEventBus bus) {
        bus.addListener(Velocity9Handler::onPlayerTick);
        // Lowest priority so a death another mod cancels (and that therefore never happens) is ignored.
        bus.addListener(EventPriority.LOWEST, Velocity9Handler::onDeath);
        bus.addListener(Velocity9Handler::onRespawn);
        bus.addListener(ModBrewing::onRegisterBrewingRecipes);
    }

    // ------------------------------------------------------------------ state

    public static Velocity9Data get(Player player) {
        return player.hasData(ModAttachments.VELOCITY_9) ? player.getData(ModAttachments.VELOCITY_9) : Velocity9Data.DEFAULT;
    }

    /** Whether the player's speed powers are temporary ones from Velocity 9 (server side only). */
    public static boolean isTemporary(Player player) {
        return get(player).temporary();
    }

    /** Drops any temporary-powers timer without touching the powers themselves. */
    public static void clearTemporary(Player player) {
        Velocity9Data data = get(player);
        if (data.temporary()) player.setData(ModAttachments.VELOCITY_9, data.withTempTicks(0));
    }

    /**
     * Called when the player gains powers for real: if their current powers were borrowed from Velocity 9, they are
     * now permanent. Returns whether they were temporary.
     */
    public static boolean makePermanent(Player player) {
        if (!isTemporary(player)) return false;
        clearTemporary(player);
        return true;
    }

    /** Damage the next dose will do to this player. */
    public static float nextDoseDamage(Player player) {
        return player.getMaxHealth() / 4f + DAMAGE_PER_PREVIOUS_DOSE * get(player).doses();
    }

    // ------------------------------------------------------------------ drinking

    /** Applies one dose of Velocity 9 to the player. */
    public static void drink(ServerPlayer player) {
        // Every dose counts and hurts more than the last, powers or not.
        float damage = nextDoseDamage(player);
        Velocity9Data data = get(player);
        player.setData(ModAttachments.VELOCITY_9, data.withDoses(data.doses() + 1));
        // Own damage type so a fatal dose reads "<player> overdosed".
        player.hurt(ModDamageTypes.overdose(player), damage);
        if (player.isDeadOrDying()) return;

        if (SpeedStates.get(player).speedster() && !isTemporary(player)) {
            SpeedPowerHandler.setColor(player, LightningColor.BLUE);
            player.displayClientMessage(Component.translatable("message.speedforce.velocity9.blue")
                    .withStyle(ChatFormatting.BLUE), true);
        } else if (SpeedStates.get(player).speedster()) {
            // Already on borrowed speed: another five minutes on top of what's left.
            Velocity9Data now = get(player);
            int left = now.tempTicks() + TEMP_TICKS_PER_DOSE;
            player.setData(ModAttachments.VELOCITY_9, now.withTempTicks(left));
            SpeedPowerHandler.setColor(player, LightningColor.BLUE);
            player.displayClientMessage(Component.translatable("message.speedforce.velocity9.extended", formatTicks(left))
                    .withStyle(ChatFormatting.BLUE), true);
        } else {
            SpeedPowerHandler.grantPowers(player, LightningColor.BLUE);
            player.setData(ModAttachments.VELOCITY_9, get(player).withTempTicks(TEMP_TICKS_PER_DOSE));
            player.displayClientMessage(Component.translatable("message.speedforce.velocity9.temporary",
                    formatTicks(TEMP_TICKS_PER_DOSE)).withStyle(ChatFormatting.BLUE), true);
        }
    }

    /** {@code m:ss} for a tick count. */
    private static String formatTicks(int ticks) {
        int seconds = (ticks + 19) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    // ------------------------------------------------------------------ timer

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    /** One server tick of the temporary-powers timer. */
    public static void tick(ServerPlayer player) {
        Velocity9Data data = get(player);
        if (!data.temporary()) return;
        if (!SpeedStates.get(player).speedster()) {
            // Powers were taken away some other way; nothing left to time.
            clearTemporary(player);
            return;
        }
        int left = data.tempTicks() - 1;
        player.setData(ModAttachments.VELOCITY_9, data.withTempTicks(left));
        if (left <= 0) expire(player);
    }

    private static void expire(ServerPlayer player) {
        SpeedPowerHandler.revoke(player);
        player.displayClientMessage(Component.translatable("message.speedforce.velocity9.faded")
                .withStyle(ChatFormatting.GRAY), true);
    }

    // ------------------------------------------------------------------ death

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) resetAfterDeath(player);
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player) resetAfterDeath(player);
    }

    /** Death wipes Velocity 9 from the body: borrowed powers are lost and the dose count starts again. */
    public static void resetAfterDeath(ServerPlayer player) {
        if (!player.hasData(ModAttachments.VELOCITY_9)) return;
        if (isTemporary(player)) SpeedPowerHandler.revoke(player);
        player.removeData(ModAttachments.VELOCITY_9);
    }

    private Velocity9Handler() {}
}
