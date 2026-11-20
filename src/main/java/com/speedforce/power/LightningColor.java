package com.speedforce.power;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * Colour of a speedster's lightning. Only orange (CW-style) exists for now. To add a colour, add an entry here
 * plus a lang key: the renderer, particles, HUD and post-processing tint all read from this enum.
 */
public enum LightningColor implements StringRepresentable {
    ORANGE("orange", 0xFFB040, 0xFF5E00, 0xFF2A00);

    public static final Codec<LightningColor> CODEC = StringRepresentable.fromEnum(LightningColor::values);

    private final String name;
    /** Near-white hot core of each bolt. */
    public final int core;
    /** Main body colour of each bolt. */
    public final int mid;
    /** Wide, faint outer glow (also used for particles and the screen tint). */
    public final int glow;

    LightningColor(String name, int core, int mid, int glow) {
        this.name = name;
        this.core = core;
        this.mid = mid;
        this.glow = glow;
    }

    public static LightningColor byId(int id) {
        LightningColor[] values = values();
        return id >= 0 && id < values.length ? values[id] : ORANGE;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public static float r(int rgb) { return ((rgb >> 16) & 0xFF) / 255f; }
    public static float g(int rgb) { return ((rgb >> 8) & 0xFF) / 255f; }
    public static float b(int rgb) { return (rgb & 0xFF) / 255f; }
}
