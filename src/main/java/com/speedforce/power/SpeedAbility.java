package com.speedforce.power;

import net.minecraft.network.chat.Component;

/**
 * Toggleable speedster abilities, independent of lightning colour. Each one has its own keybind; the enabled set is
 * saved with the player and synced to everyone who can see them (sent as a bitmask, so only ever append).
 */
public enum SpeedAbility {
    /**
     * Idle vibration visual for colours with {@link LightningColor.Trait#IDLE_VIBRATION} (red): the body vibrates
     * while powered up and standing still. On by default. Phasing (hold the phase key) vibrates any speedster
     * regardless of this toggle.
     */
    VIBRATION("vibration");

    private final String name;

    SpeedAbility(String name) {
        this.name = name;
    }

    public String id() {
        return name;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public Component displayName() {
        return Component.translatable("speedforce.ability." + name);
    }

    /** Abilities that start switched on for new speedsters (and for saves that never stored the field). */
    public static int defaults() {
        return VIBRATION.bit();
    }

    public static SpeedAbility byId(int id) {
        SpeedAbility[] values = values();
        return id >= 0 && id < values.length ? values[id] : null;
    }

    public static SpeedAbility byName(String name) {
        for (SpeedAbility ability : values()) {
            if (ability.name.equals(name)) return ability;
        }
        return null;
    }
}
