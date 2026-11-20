package com.speedforce.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Custom render types. Extends {@link RenderType} only to reach its protected state shards; never instantiated.
 */
public final class SFRenderTypes extends RenderType {
    /**
     * Additive, untextured, double-sided, depth-tested but not depth-writing: overlapping bolts brighten each other
     * like real light, and terrain still occludes them. Drawn into the particles target so Fabulous graphics
     * composites it correctly with translucent geometry.
     */
    public static final RenderType LIGHTNING = create("speedforce_lightning",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));

    /**
     * Same geometry, normally alpha-blended: used for things that must darken or stay faint (black lightning bodies,
     * wind streaks), which additive blending cannot draw.
     */
    public static final RenderType LIGHTNING_BLENDED = create("speedforce_lightning_blended",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16, false, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(PARTICLES_TARGET)
                    .createCompositeState(false));

    private SFRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling,
                          boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
        throw new UnsupportedOperationException();
    }
}
