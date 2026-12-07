package br.tonydeferro;

import static br.tonydeferro.WorkbenchRenderer.FULL_BRIGHT;
import static br.tonydeferro.WorkbenchRenderer.WHITE;
import static br.tonydeferro.WorkbenchRenderer.box;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;

/**
 * Desenha as perninhas dos componentes, as soldas (cada resultado com uma forma e cor bem diferentes), o calor
 * na perninha, o fluxo e as ferramentas flutuando: o ferro, o fio de estanho e o sugador.
 *
 * <p>As formas são montadas em coordenadas da peça (placa ou bateria) em volta de cada perninha e levadas para a
 * mesa com {@link Assembly#onHost}, então aparecem certas nos dois lados espelhados e com a mesa girada.
 */
final class SolderRenderer {
    private static final int LEG = 0xC8CCD0, COPPER_PAD = 0xD9B44A, SHINY = 0xE8ECF0, MOLTEN = 0xFFFFFF, DULL = 0x8A8A84,
            DULL_DARK = 0x6E6E68, BURNT = 0x4A3A28, SCORCH = 0x2E1E10, BLOB = 0xC4C8CC, FLUX = 0xD8A838,
            IRON_TIP = 0xB8BCC0, IRON_DIRTY = 0x3A3028, IRON_SLEEVE = 0x70757C, IRON_GRIP = 0xA82424, WIRE = 0xB0B4B8,
            PUMP_BODY = 0xE4E4E4, PUMP_BUTTON = 0xC83232;

    private SolderRenderer() {}

    /** Tudo da solda de um membro da mesa. */
    static void render(WorkbenchBlockEntity bench, Assembly.Area area, PoseStack pose, MultiBufferSource buffers, int turns,
                       int light, float time) {
        var pads = bench.pads(area);
        var closeUp = CloseUp.active != null && CloseUp.active.area == area && CloseUp.active.master.equals(bench.getBlockPos())
                ? CloseUp.active : null;
        var saved = bench.joints(area);
        var installed = bench.installed().getOrDefault(area.id(), java.util.Set.of());
        for (var pad : Assembly.PADS) {
            if (!Assembly.present(pads, pad) || !installed.contains(pad.host())) continue;
            for (int i = 0; i < pad.pins().size(); i++) {
                var ref = new Assembly.PinRef(pad, i);
                var sim = closeUp == null ? null : closeUp.sim(ref);
                var stored = saved.get(ref.id());
                Soldering.Quality quality;
                double amount;
                if (sim != null) {
                    // Na visão de perto, a gota cresce ao vivo enquanto o jogador solda.
                    amount = sim.amount;
                    quality = sim.quality(Assembly.bridgeTarget(pads, ref) != null);
                } else {
                    amount = stored == null ? 0 : stored.amount();
                    quality = stored == null ? Soldering.Quality.NONE : stored.quality();
                }
                var parts = new Parts(area, ref, pose, buffers, turns, light);
                parts.leg();
                boolean molten = sim != null && sim.molten();
                if (quality != Soldering.Quality.NONE) parts.solder(quality, amount, molten, pads, time, sim == null ? 0 : sim.burn);
                if (sim != null) parts.heat(sim, time);
            }
        }
        if (closeUp != null) {
            // Copinho escolhido como começo do fio: um contorno para lembrar de onde o fio sai.
            if (closeUp.wireStart != null) {
                var b = Assembly.pinBox(area, closeUp.wireStart, .3, .6).rotate(turns);
                LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), new AABB(b.minX() / 16, b.minY() / 16,
                        b.minZ() / 16, b.maxX() / 16, b.maxY() / 16, b.maxZ() / 16).inflate(.002), 1, .8f, .3f, 1);
            }
            tools(closeUp, area, pose, buffers, turns, light, time);
        }
    }

    /**
     * Fiapos de fumaça: crescem, sobem e somem; cinza-claro do fluxo, escuro quando a placa queima. O ar quente do
     * soprador é um sopro alaranjado bem fraco que desce do bocal e se espalha.
     */
    static void smoke(CloseUp closeUp, PoseStack pose, MultiBufferSource buffers, int turns) {
        if (closeUp.puffs.isEmpty()) return;
        var out = buffers.getBuffer(SmokeRenderType.SMOKE);
        for (var puff : closeUp.puffs) {
            double f = (double) puff.age / puff.life, size = (puff.hot ? .05 + .14 * f : .06 + .22 * f) * puff.size;
            // A fumaça grande (peça queimando) é um cinza mais claro: sobre a mesa escura, a fumaça escura sumiria.
            boolean big = puff.size > 1.5;
            float alpha = (float) ((puff.hot ? .14 : big ? .6 : puff.dark ? .55 : .3) * (1 - f) * Math.min(1, puff.age / 4.0));
            int color = puff.hot ? 0xFF9A50 : big ? 0x5E5A56 : puff.dark ? 0x3A3632 : 0xD8D8D4;
            box(pose, out, new Assembly.Box(puff.x - size, puff.y - size, puff.z - size, puff.x + size, puff.y + size, puff.z + size)
                    .rotate(turns), color, 1, alpha, puff.hot || big ? FULL_BRIGHT : light(puff.dark));
        }
    }

    private static int light(boolean dark) {
        return dark ? 0x00F000 : FULL_BRIGHT;
    }

    /** O ferro, o fio de estanho e o sugador flutuando em cima da perninha mirada (ou da que está sendo soldada). */
    private static void tools(CloseUp closeUp, Assembly.Area area, PoseStack pose, MultiBufferSource buffers, int turns, int light,
                              float time) {
        var ref = closeUp.hoveredPin;
        if (ref == null || closeUp.tool == null || !closeUp.tool.solder()) return;
        var parts = new Parts(area, ref, pose, buffers, turns, light);
        var lines = buffers.getBuffer(RenderType.lines());
        var b = Assembly.pinBox(area, ref, .3, .6).rotate(turns);
        LevelRenderer.renderLineBox(pose, lines, new AABB(b.minX() / 16, b.minY() / 16, b.minZ() / 16, b.maxX() / 16,
                b.maxY() / 16, b.maxZ() / 16).inflate(.002), 1, 1, 1, .8f);
        if (closeUp.tool == CloseUp.Tool.FLUX) {
            // O pincel do fluxo: cerdas âmbar e cabo.
            parts.solid(0, .4, 0, .07, .3, .07, FLUX, 1);
            parts.solid(0, .7, 0, .04, 1.2, .04, 0x5A3A20, 1);
            return;
        }
        boolean touching = closeUp.heating != null;
        var sim = closeUp.sim(ref);
        double base = touching ? .12 + (sim == null ? 0 : Math.min(.4, .16 * sim.amount)) : .6;
        var iron = closeUp.iron;
        int tip = lerp(IRON_TIP, IRON_DIRTY, (float) iron.dirt);
        parts.solid(0, base, 0, .035, .4, .035, tip, 1);
        // A ponta brilha um pouco quando está bem quente.
        if (iron.temp > 300) parts.glow(0, base, 0, .05, .22, .05, 0xFF6020, (float) Math.min(.35, (iron.temp - 300) / 400));
        parts.solid(0, base + .4, 0, .07, .8, .07, IRON_SLEEVE, 1);
        parts.solid(0, base + 1.2, 0, .11, 1.4, .11, IRON_GRIP, 1);
        if (closeUp.tool == CloseUp.Tool.SOLDER) {
            // O fio de estanho chega pelo lado; encosta na perninha enquanto o espaço está apertado.
            double reach = closeUp.feeding && touching ? .08 : .45;
            parts.solidBox(reach, .12, -.035, reach + 1.3, .19, .035, WIRE, 1);
        } else {
            // O sugador fica de pé ao lado, com o bico encostado quando o ferro está na perninha.
            double gap = touching ? .12 : .5;
            parts.solid(0, base, gap + .2, .05, .35, .05, PUMP_BODY, .8f);
            parts.solid(0, base + .35, gap + .2, .15, 1.6, .15, PUMP_BODY, 1);
            parts.solid(0, base + 1.95, gap + .2, .09, .2, .09, PUMP_BUTTON, 1);
        }
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    /** Cor da solda escurecendo durante o desenho de uma perninha (-1 = cor normal); só a thread de desenho usa. */
    private static int tint = -1;

    /** Caixas em volta de uma perninha, em coordenadas da peça (centro da perninha = 0, 0, 0). */
    private record Parts(Assembly.Area area, Assembly.PinRef ref, PoseStack pose, MultiBufferSource buffers, int turns, int light) {
        /** Caixa centrada (meia largura `hx`/`hz`) a partir da altura `y`, com altura `h`. */
        void solid(double x, double y, double z, double hx, double h, double hz, int color, float shade) {
            solidBox(x - hx, y, z - hz, x + hx, y + h, z + hz, color, shade);
        }

        void solidBox(double x1, double y1, double z1, double x2, double y2, double z2, int color, float shade) {
            box(pose, buffers.getBuffer(RenderType.entitySolid(WHITE)), at(x1, y1, z1, x2, y2, z2), color, shade, 1, light);
        }

        void glow(double x, double y, double z, double hx, double h, double hz, int color, float alpha) {
            box(pose, buffers.getBuffer(RenderType.entityTranslucent(WHITE)), at(x - hx, y, z - hz, x + hx, y + h, z + hz),
                    color, 1, alpha, FULL_BRIGHT);
        }

        private Assembly.Box at(double x1, double y1, double z1, double x2, double y2, double z2) {
            var p = ref.pin();
            return Assembly.onHost(area, ref.pad().host(),
                    new Assembly.Box(p.x() + x1, p.y() + y1, p.z() + z1, p.x() + x2, p.y() + y2, p.z() + z2)).rotate(turns);
        }

        /** Ilha de cobre embaixo e a perninha de metal saindo do componente até ela. */
        void leg() {
            solid(0, 0, 0, .17, .03, .17, COPPER_PAD, 1);
            var p = ref.pin();
            var body = ref.pad().box();
            // Ponto do corpo do componente mais perto da perninha: a perninha liga os dois.
            double cx = Math.max(body.minX(), Math.min(body.maxX(), p.x())) - p.x();
            double cz = Math.max(body.minZ(), Math.min(body.maxZ(), p.z())) - p.z();
            solidBox(Math.min(0, cx) - .05, .02, Math.min(0, cz) - .05, Math.max(0, cx) + .05, .14, Math.max(0, cz) + .05, LEG, 1);
            solid(0, .02, 0, .05, .25, .05, LEG, 1);
        }

        /** A solda, com uma forma diferente para cada resultado (para o jogador entender na hora o que houve). */
        void solder(Soldering.Quality quality, double amount, boolean molten, java.util.Set<String> pads, float time, double burn) {
            double a = Math.min(amount, 2.6);
            // Enquanto esquenta demais, a solda vai escurecendo: o jogador vê a queima chegando antes de acontecer.
            if (burn > .15 && quality != Soldering.Quality.BURNT) {
                float t = (float) Math.min(.85, (burn - .15) * 1.2);
                solid(0, .004, 0, r0(a) * 1.9 * t, .015, r0(a) * 1.9 * t, SCORCH, 1);
                molten = false;
                quality = quality == Soldering.Quality.LITTLE ? quality : Soldering.Quality.GOOD;
                tint = lerp(SHINY, BURNT, t);
            } else {
                tint = -1;
            }
            double r = r0(a), h = .1 + .16 * Math.min(a, 1.6);
            switch (quality) {
                case GOOD -> {
                    // Cone brilhante (um "vulcãozinho"), com um reflexo branco.
                    int c = tint >= 0 ? tint : molten ? MOLTEN : SHINY;
                    solid(0, 0, 0, r, h * .45, r, c, 1);
                    solid(0, h * .45, 0, r * .7, h * .35, r * .7, c, .97f);
                    solid(0, h * .8, 0, r * .4, h * .3, r * .4, c, .94f);
                    glow(-r * .35, h * .5, -r * .35, r * .15, h * .3, r * .15, 0xFFFFFF, molten ? .7f : .45f);
                }
                case LITTLE -> {
                    // Só um anelzinho: a perninha continua aparecendo.
                    solid(0, 0, 0, r * .8, .06, r * .8, molten ? MOLTEN : SHINY, 1);
                }
                case COLD -> {
                    // Bolinha fosca e encaroçada, que não escorreu.
                    int c = molten ? MOLTEN : DULL;
                    solid(0, .05, 0, r * .85, h * .8, r * .85, c, 1);
                    solid(r * .35, .1, r * .3, r * .5, h * .7, r * .45, molten ? MOLTEN : DULL_DARK, 1);
                    solid(-r * .4, .02, -r * .25, r * .45, h * .55, r * .5, c, .9f);
                }
                case BURNT -> {
                    // Escura, com a placa queimada em volta.
                    solid(0, .005, 0, r * 1.9, .02, r * 1.9, SCORCH, 1);
                    solid(0, 0, 0, r, h * .7, r, BURNT, 1);
                    solid(0, h * .7, 0, r * .6, h * .3, r * .6, BURNT, .8f);
                }
                case EXCESS -> {
                    // Uma bolota grande e redonda que esconde a perninha.
                    int c = molten ? MOLTEN : BLOB;
                    solid(0, 0, 0, r * .9, h * .3, r * .9, c, 1);
                    solid(0, h * .3, 0, r * 1.15, h * .6, r * 1.15, c, 1);
                    solid(0, h * .9, 0, r * .8, h * .35, r * .8, c, 1);
                }
                case BRIDGE -> {
                    int c = molten ? MOLTEN : BLOB;
                    solid(0, 0, 0, r * 1.1, h * .8, r * 1.1, c, 1);
                    var other = Assembly.bridgeTarget(pads, ref);
                    if (other != null) {
                        // O estanho escorre até a perninha vizinha (curto!), com um brilho vermelho de alerta.
                        var p = ref.pin();
                        var q = other.pin();
                        double dx = q.x() - p.x(), dz = q.z() - p.z();
                        solidBox(Math.min(0, dx) - .1, 0, Math.min(0, dz) - .1, Math.max(0, dx) + .1, h * .45, Math.max(0, dz) + .1, c, 1);
                        float pulse = .25f + .2f * (float) Math.sin(time * .3f);
                        glow(dx / 2, 0, dz / 2, Math.abs(dx) / 2 + .2, h * .6, Math.abs(dz) / 2 + .2, 0xFF2020, pulse);
                    }
                }
                default -> { }
            }
        }

        private static double r0(double a) {
            return .12 + .12 * Math.sqrt(a);
        }

        /** O calor na perninha (do vermelho escuro ao amarelo) e o fluxo passado nela. */
        void heat(Soldering.Joint sim, float time) {
            // Sutis, para não esconder a cor da solda: o fluxo é uma película âmbar fina, o calor um leve brilho alaranjado.
            if (sim.flux > 0) glow(0, 0, 0, .24, .02, .24, FLUX, (float) (.3 * sim.flux));
            if (sim.temp < 120) return;
            double t = Math.min(1, (sim.temp - 120) / 300);
            int color = lerp(0x601000, 0xFF7020, (float) t);
            float flicker = .9f + .1f * (float) Math.sin(time * .9f);
            glow(0, 0, 0, .19, .2, .19, color, (float) (.05 + .2 * t) * flicker);
        }
    }
}
