package com.speedforce.registry;

import com.speedforce.SpeedForce;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, SpeedForce.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> ACTIVATE = register("activate");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEACTIVATE = register("deactivate");
    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL_UP = register("level_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL_DOWN = register("level_down");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUN_LOOP = register("run_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> WIND_LOOP = register("wind_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRACKLE = register("crackle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SONIC_BOOM = register("sonic_boom");
    public static final DeferredHolder<SoundEvent, SoundEvent> STONE_HUM = register("stone_hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIBRATION_LOOP = register("vibration_loop");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(SpeedForce.id(name)));
    }

    private ModSounds() {}
}
