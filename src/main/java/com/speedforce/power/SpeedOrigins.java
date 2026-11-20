package com.speedforce.power;

import com.speedforce.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent;

/**
 * Ways of gaining the Speed Force (other than the Philosopher's Stone, see
 * {@link com.speedforce.item.PhilosophersStoneItem}). Each origin grants its own lightning colour.
 */
public final class SpeedOrigins {
    /** Potion effects a player must have active when the lightning hits. */
    public static final int LIGHTNING_MIN_EFFECTS = 3;

    public static void registerEvents(IEventBus bus) {
        bus.addListener(SpeedOrigins::onStruckByLightning);
    }

    /**
     * The "chemical bath": a player struck by lightning while under at least three potion effects is bonded to the
     * Speed Force, with yellow lightning. A bolt hits for several ticks; only the first hit can grant powers.
     */
    private static void onStruckByLightning(EntityStruckByLightningEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.getActiveEffects().size() < LIGHTNING_MIN_EFFECTS) return;
        if (!SpeedPowerHandler.grantPowers(player, LightningColor.YELLOW)) return;

        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SONIC_BOOM.get(),
                SoundSource.PLAYERS, 1.0f, 1.2f);
        player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY(1.0), player.getZ(),
                80, 0.6, 0.9, 0.6, 0.6);
        player.displayClientMessage(Component.translatable("message.speedforce.granted_lightning",
                        Component.keybind("key.speedforce.toggle").withStyle(ChatFormatting.YELLOW),
                        Component.keybind("key.speedforce.speed_up").withStyle(ChatFormatting.YELLOW),
                        Component.keybind("key.speedforce.speed_down").withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GOLD), false);
    }

    private SpeedOrigins() {}
}
