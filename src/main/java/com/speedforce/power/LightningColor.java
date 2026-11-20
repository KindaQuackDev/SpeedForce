package com.speedforce.power;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * Colour of a speedster's lightning. The renderer, particles, HUD and screen tint all read from this enum; to add a
 * colour, append an entry (ids are sent by ordinal, so only ever append) plus its lang key.
 * <ul>
 *   <li>{@link #ORANGE}: CW-style; reserved for a future way of gaining speed.</li>
 *   <li>{@link #SAVITAR}: white with a very faint blue tint; granted by the Philosopher's Stone.</li>
 * </ul>
 */
public enum LightningColor implements StringRepresentable {
    ORANGE("orange", 0xFFB040, 0xFF5E00, 0xFF2A00),
    SAVITAR("savitar", 0xFFFFFF, 0xE6EFFF, 0x9FC2FF);

    public static final Codec<LightningColor> CODEC = StringRepresentable.fromEnum(LightningColor::values);

    private final String name;
    /** Hot core of each bolt. */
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
