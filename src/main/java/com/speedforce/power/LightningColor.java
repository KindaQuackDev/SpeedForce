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
    /** Reverse-Flash style: glowing red eyes, and vibrates while standing still (toggleable visual). */
    RED("red", Style.ELECTRIC, 0xFFD6CC, 0xFF2418, 0xC80000, 0xE8281C, Trait.GLOWING_EYES, Trait.IDLE_VIBRATION),
    /** Pure white, no tint at all. */
    PURE_WHITE("pure_white", Style.ELECTRIC, 0xFFFFFF, 0xFFFFFF, 0xDADADA, 0xFFFFFF),
    /** Black bolts with a white outline. */
    BLACK("black", Style.DARK, 0x08080C, 0x000000, 0xFFFFFF, 0x3A3A3A),
    PURPLE("purple", Style.ELECTRIC, 0xF2DCFF, 0xB048FF, 0x6400D2, 0xA040F0),
    /** Velocity 9: erratic, unstable crackling while standing still. */
    BLUE("blue", Style.ELECTRIC, 0xDCEEFF, 0x3A8CFF, 0x003CFF, 0x3A8CFF, Trait.UNSTABLE_CRACKLE),
    /** No lightning at all: only a rush of wind and dust behind the runner. */
    WIND("wind", Style.WIND, 0xFFFFFF, 0xEEF3F8, 0xC8D6E4, 0xDDE6EE),
    /** Mixed: each bolt is purple or orange. Own palette is the blend, used for the HUD and screen tint. */
    PURPLE_ORANGE("purple_orange", Style.ELECTRIC, 0xF8C69F, 0xD7537F, 0xB11569, 0xCF5D85, "purple", "orange"),
    /** Mixed: each bolt is purple or red. Shares red's glowing eyes. */
    PURPLE_RED("purple_red", Style.ELECTRIC, 0xF8D9E5, 0xD7368B, 0x960069, 0xC43486, "purple", "red", Trait.GLOWING_EYES);

    /** Extra signature effects a speedster type can have. */
    public enum Trait {
        /** Red glowing eyes while powered up. */
        GLOWING_EYES,
        /** Random, unstable bursts of crackling lightning over the body while powered up and standing still. */
        UNSTABLE_CRACKLE,
        /** Vibrates while powered up and standing still (can be switched off with the idle-vibration toggle). */
        IDLE_VIBRATION
    }

    /** How a colour is drawn. */
    public enum Style {
        /** Glowing additive lightning. */
        ELECTRIC,
        /** Dark bolts: a white additive outline with a black, normally-blended core on top. */
        DARK,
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
    private final java.util.Set<Trait> traits;
    /** For mixed colours: names of the palettes each bolt randomly picks from (null for single colours). */
    private final String[] mix;

    LightningColor(String name, Style style, int core, int mid, int glow, int ui) {
        this(name, style, core, mid, glow, ui, new Trait[0]);
    }

    LightningColor(String name, Style style, int core, int mid, int glow, int ui, Trait... traits) {
        this(name, style, core, mid, glow, ui, (String[]) null, traits);
    }

    LightningColor(String name, Style style, int core, int mid, int glow, int ui, String mixA, String mixB, Trait... traits) {
        this(name, style, core, mid, glow, ui, new String[]{mixA, mixB}, traits);
    }

    LightningColor(String name, Style style, int core, int mid, int glow, int ui, String[] mix, Trait... traits) {
        this.mix = mix;
        this.name = name;
        this.style = style;
        this.core = core;
        this.mid = mid;
        this.glow = glow;
        this.ui = ui;
        this.traits = traits.length == 0 ? java.util.EnumSet.noneOf(Trait.class) : java.util.EnumSet.copyOf(java.util.List.of(traits));
    }

    /** The palette to draw one bolt with: itself, or for mixed colours a random one of its components. */
    public LightningColor boltColor(net.minecraft.util.RandomSource random) {
        if (mix == null) return this;
        return byName(mix[random.nextInt(mix.length)]);
    }

    public boolean has(Trait trait) {
        return traits.contains(trait);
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
