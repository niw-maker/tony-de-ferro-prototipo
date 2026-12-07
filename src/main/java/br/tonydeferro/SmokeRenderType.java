package br.tonydeferro;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * Tipo de desenho da fumaça e do ar quente: translúcido como o das peças, mas sem gravar profundidade. Uma nuvem quase
 * transparente que grava profundidade apaga o que é desenhado atrás dela depois (os fios ficavam com buracos).
 * Estende RenderType só para alcançar as peças de estado protegidas; nunca é instanciado.
 */
abstract class SmokeRenderType extends RenderType {
    static final RenderType SMOKE = create("tonydeferro_smoke", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(WorkbenchRenderer.WHITE, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true));

    /** Brilho: soma luz ao que está atrás (como um raio), sem gravar profundidade. Serve para a bobina acesa e as ondas. */
    static final RenderType GLOW = create("tonydeferro_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                    .setTextureState(new TextureStateShard(WorkbenchRenderer.WHITE, false, false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(true));

    private SmokeRenderType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                            Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }
}
