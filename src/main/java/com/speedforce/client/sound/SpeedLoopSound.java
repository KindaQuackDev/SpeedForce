package com.speedforce.client.sound;

import com.speedforce.client.fx.SpeedsterFx;
import com.speedforce.power.SpeedLevels;
import com.speedforce.registry.ModSounds;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Continuous speedster audio that follows a player and is modulated by their speed: an electric "energy" hum
 * (heard on everyone) and rushing wind (local player only). Fades smoothly instead of cutting off.
 */
public final class SpeedLoopSound extends AbstractTickableSoundInstance {
    public enum Kind { ENERGY, WIND, VIBRATION }

    private final Player player;
    private final SpeedsterFx fx;
    private final Kind kind;
    private boolean fading;

    public SpeedLoopSound(Player player, SpeedsterFx fx, Kind kind, boolean local) {
        super(switch (kind) {
            case WIND -> ModSounds.WIND_LOOP.get();
            case VIBRATION -> ModSounds.VIBRATION_LOOP.get();
            default -> ModSounds.RUN_LOOP.get();
        }, SoundSource.PLAYERS,
                SoundInstance.createUnseededRandom());
        this.player = player;
        this.fx = fx;
        this.kind = kind;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.0f;
        this.pitch = 1.0f;
        // The local player's own loops play "in their head" so they don't pan as the camera turns.
        this.relative = local;
        if (local) {
            this.x = 0;
            this.y = 0;
            this.z = 0;
            this.attenuation = Attenuation.NONE;
        } else {
            this.x = player.getX();
            this.y = player.getY();
            this.z = player.getZ();
        }
    }

    public Kind kind() {
        return kind;
    }

    public void fadeOut() {
        fading = true;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (player.isRemoved()) {
            stop();
            return;
        }
        if (!relative) {
            x = player.getX();
            y = player.getY() + 1.0;
            z = player.getZ();
        }

        float speed = SpeedLevels.effectFactor(fx.speed);
        float levelFrac = SpeedLevels.fraction(fx.level());
        float targetVolume;
        float targetPitch;
        if (kind == Kind.VIBRATION) {
            // Only while standing still: fades out as soon as the speedster starts running.
            targetVolume = fx.isActive() && (!fx.moving || fx.insideBlocks) ? 0.9f : 0f;
            targetPitch = 1.0f;
        } else if (kind == Kind.WIND) {
            targetVolume = Mth.clamp((speed - 0.15f) / 0.6f, 0f, 1f) * 0.85f;
            targetPitch = 0.7f + speed * 0.8f;
        } else {
            targetVolume = 0.18f + speed * 0.6f;
            targetPitch = 0.85f + levelFrac * 0.3f + speed * 0.25f;
        }
        if (fading) targetVolume = 0f;

        volume += (targetVolume - volume) * (fading ? 0.25f : 0.15f);
        pitch += (targetPitch - pitch) * 0.2f;

        if (fading && volume < 0.01f) stop();
    }
}
