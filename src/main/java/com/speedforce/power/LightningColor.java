package com.speedforce.power;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * A speedster's "signature": the colour and style of the lightning (or wind) they leave behind. The renderer,
 * particles, sounds, HUD and screen tint all read from this enum, so adding a speedster type is one new entry plus a
 * lang key ({@code speedforce.color.<name>}). Ids are sent over the network by ordinal: only ever append.
 */
public enum LightningColor implements StringRepresentable {
    /** CW-style orange; reserved for a future power source. */
    ORANGE("orange", Style.ELECTRIC, 0xFFB040, 0xFF5E00, 0xFF2A00, 0xFF7A1A),
    /** White with a very faint blue tint (Savitar); granted by the Philosopher's Stone. */
    WHITE("white", Style.ELECTRIC, 0xFFFFFF, 0xE6EFFF, 0x9FC2FF, 0xE6EFFF),
    /** Granted by being struck by lightning while under several potion effects. */
    YELLOW("yellow", Style.ELECTRIC, 0xFFFBE0, 0xFFE02E, 0xFFB000, 0xFFD21F),
    /** Deep crimson. Drawn {@link Style#DEEP} so it can't wash out to orange over green/bright backgrounds. */
    RED("red", Style.DEEP, 0xFF3442, 0xB4000E, 0x9A0010, 0xC8001C),
    /** Pure white, no tint at all. */
    PURE_WHITE("pure_white", Style.ELECTRIC, 0xFFFFFF, 0xFFFFFF, 0xDADADA, 0xFFFFFF),
    /** Black bolts with a white outline. */
    BLACK("black", Style.DARK, 0x08080C, 0x000000, 0xFFFFFF, 0x3A3A3A),
    PURPLE("purple", Style.ELECTRIC, 0xF2DCFF, 0xB048FF, 0x6400D2, 0xA040F0),
    /** Dark blue; Velocity 9. Drawn {@link Style#DEEP} so it stays dark in daylight. */
    BLUE("blue", Style.DEEP, 0x5A86FF, 0x1030C0, 0x0A2AC0, 0x2050D8),
    /** No lightning at all: only a rush of wind and dust behind the runner. */
    WIND("wind", Style.WIND, 0xFFFFFF, 0xEEF3F8, 0xC8D6E4, 0xDDE6EE);

    /** How a colour is drawn. */
    public enum Style {
        /** Glowing additive lightning. */
        ELECTRIC,
        /** Dark bolts: a white additive outline with a black, normally-blended core on top. */
        DARK,
        /**
         * Saturated dark colours: a faint additive glow, with a solid normally-blended body and core on top. Pure
         * additive light can never look darker than what's behind it (and red over grass mixes to orange).
         */
        DEEP,
        /** No lightning: faint, smooth air streaks, dust and wind sounds only. */
        WIND
    }

    /** By name; also accepts the pre-rename id "savitar" (now {@link #WHITE}) so older saves keep their colour. */
    public static final Codec<LightningColor> CODEC = Codec.STRING.xmap(LightningColor::byName, LightningColor::getSerializedName);

    public static LightningColor byName(String name) {
        if ("savitar".equals(name)) return WHITE;
        for (LightningColor color : values()) {
            if (color.name.equals(name)) return color;
        }
        return WHITE;
    }

    private final String name;
    public final Style style;
    /** Hot core of each bolt. */
    public final int core;
    /** Main body colour of each bolt. */
    public final int mid;
    /** Wide outer glow (the outline for {@link Style#DARK}); also used for the screen tint. */
    public final int glow;
    /** Colour used by the HUD gauge and particles. */
    public final int ui;

    LightningColor(String name, Style style, int core, int mid, int glow, int ui) {
        this.name = name;
        this.style = style;
        this.core = core;
        this.mid = mid;
        this.glow = glow;
        this.ui = ui;
    }

    public boolean isElectric() {
        return style != Style.WIND;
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
