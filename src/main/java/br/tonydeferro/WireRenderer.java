package br.tonydeferro;

import static br.tonydeferro.WorkbenchRenderer.FULL_BRIGHT;
import static br.tonydeferro.WorkbenchRenderer.WHITE;
import static br.tonydeferro.WorkbenchRenderer.box;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Desenha os fios do chicote como tubos redondos (com sombreado suave, não cubos): a capa colorida, o cobre
 * desencapado nas pontas, o tubo termo-retrátil (frouxo, encolhido ou queimado), o rolo de onde o fio sai, o holograma
 * das ligações do projeto e as ferramentas de fio flutuando (alicate, desencapador, tubo e soprador).
 */
final class WireRenderer {
    static final int RED = 0xB81A1A, BLACK = 0x1E1E22, COPPER = 0xD8884A, TUBE = 0x2A2A2E, TUBE_TIGHT = 0x141416,
            TUBE_BURNT = 0x5A3A1E, REEL = 0x8A8E96, HOLOGRAM = 0x50C8FF, STEEL = 0xA8AEB6, CUTTER_GRIP = 0xC02424,
            STRIPPER_GRIP = 0xE0B820, GUN_BODY = 0x3A3E46, GUN_ACCENT = 0xE06A20, HOT = 0xFF7A20;
    /** Grossura (raio, pixels) da capa do fio e do cobre. */
    static final double WIRE_RADIUS = .1, COPPER_RADIUS = .055;
    static final int MELTED = 0x3A2A1E;
    /** Lados do tubo: 10 já parece redondo de perto. */
    private static final int SIDES = 10;

    private WireRenderer() {}

    /** Caminhos já calculados (o desvio das peças é caro para refazer a cada quadro). */
    private static final Map<String, Wiring.Path> PATHS = new HashMap<>();

    static Wiring.Path path(Assembly.Area area, Collection<String> installed, Wiring.Wire wire) {
        var key = area.id() + "|" + wire.id() + "|" + wire.slack() + "|" + installed;
        if (PATHS.size() > 512) PATHS.clear();
        return PATHS.computeIfAbsent(key, k -> Wiring.route(area, installed, wire));
    }

    static Wiring.Path reelPath(Assembly.Area area, Collection<String> installed, Wiring.Wire wire) {
        var key = area.id() + "|" + wire.id() + "|reel|" + installed;
        return PATHS.computeIfAbsent(key, k -> Wiring.reel(area, installed, Wiring.cup(area, Assembly.pinRef(wire.b()))));
    }

    /** A ponta como deve aparecer agora: ao vivo enquanto o jogador desencapa ou esquenta, senão a salva. */
    static Wiring.End end(CloseUp closeUp, Wiring.Wire wire, int end) {
        if (closeUp != null && closeUp.working != null && closeUp.working.id().equals(wire.id()) && closeUp.workingEnd == end) {
            return closeUp.live;
        }
        return wire.end(end);
    }

    /** Todos os fios de um membro da mesa. */
    static void render(WorkbenchBlockEntity bench, Assembly.Area area, PoseStack pose, MultiBufferSource buffers, int turns,
                       int light, float time) {
        var closeUp = CloseUp.active != null && CloseUp.active.area == area && CloseUp.active.master.equals(bench.getBlockPos())
                ? CloseUp.active : null;
        var installed = bench.installed().getOrDefault(area.id(), java.util.Set.of());
        var solid = buffers.getBuffer(RenderType.entitySolid(WHITE));
        var joints = bench.joints(area);
        for (var wire : bench.wires(area)) {
            var path = path(area, installed, wire);
            double length = path.length();
            var endA = end(closeUp, wire, 0);
            var endB = end(closeUp, wire, 1);
            double copperA = endA.strip() * Wiring.MM, copperB = wire.cut() ? endB.strip() * Wiring.MM : 0;
            // Derretido por corrente demais: a capa fica torrada, da mesma cor nos dois fios.
            int color = bench.broken(area).contains(Overload.wire(wire)) ? MELTED : wire.red() ? RED : BLACK;
            tube(pose, solid, path.slice(copperA, length - copperB), WIRE_RADIUS, color, light, turns, true);
            if (copperA > 0) tube(pose, solid, path.slice(0, copperA), COPPER_RADIUS, COPPER, light, turns, true);
            if (copperB > 0) tube(pose, solid, path.slice(length - copperB, length), COPPER_RADIUS, COPPER, light, turns, true);
            for (int e = 0; e < 2; e++) {
                var end = e == 0 ? endA : endB;
                if (end.tube() != Wiring.Tube.NONE) heatShrink(area, pose, solid, buffers, path, wire, e, end, joints.containsKey(wire.pin(e)), light, turns);
            }
            if (!wire.cut()) {
                // Ainda preso no rolo: o fio sobe da ponta e desce até o rolo deitado no tampo.
                var tail = reelPath(area, installed, wire);
                tube(pose, solid, tail.points(), WIRE_RADIUS, color, light, turns, true);
                reel(pose, solid, Wiring.reelCenter(area, Wiring.cup(area, Assembly.pinRef(wire.b()))), color, light, turns);
            }
        }
        if (closeUp != null) {
            guides(closeUp, bench, area, installed, pose, buffers, turns, time);
            tools(closeUp, area, pose, buffers, turns, light, time);
        }
    }

    /** O tubo termo-retrátil de uma ponta: estacionado no fio ou por cima do copinho; frouxo, justo ou queimado. */
    private static void heatShrink(Assembly.Area area, PoseStack pose, VertexConsumer solid, MultiBufferSource buffers, Wiring.Path path,
                                   Wiring.Wire wire, int e, Wiring.End end, boolean soldered, int light, int turns) {
        double length = path.length();
        float shrink = end.shrink();
        int color = end.burnt() ? TUBE_BURNT : lerp(TUBE, TUBE_TIGHT, Math.min(1, shrink / (float) Wiring.SHRUNK));
        List<double[]> points;
        double radius;
        if (end.tube() == Wiring.Tube.OVER) {
            // Por cima do copinho: desce até a base da perninha e cobre a solda inteira.
            double s0 = 0, s1 = Wiring.TUBE_LENGTH;
            points = new ArrayList<>(e == 0 ? path.slice(s0, s1) : path.slice(length - s1, length - s0));
            var base = Assembly.pinCenter(area, Assembly.pinRef(wire.pin(e)));
            var bottom = new double[] {base[0], base[1] - .02, base[2]};
            if (e == 0) points.add(0, bottom);
            else points.add(bottom);
            radius = .3 - .05 * shrink;
        } else {
            double s0 = .9, s1 = .9 + Wiring.TUBE_LENGTH;
            points = e == 0 ? path.slice(s0, s1) : path.slice(length - s1, length - s0);
            radius = .17 - .05 * shrink;
        }
        tube(pose, solid, points, radius, color, light, turns, true);
        // Encolhido no ponto: um reflexo fino em cima (o tubo fica liso e brilhante).
        if (end.shrunk() && !end.burnt()) {
            var glow = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
            var shine = new ArrayList<double[]>();
            for (var p : points) shine.add(new double[] {p[0], p[1] + radius * .55, p[2]});
            tube(pose, glow, shine, radius * .5, 0xFFFFFF, .18f, FULL_BRIGHT, turns, false);
        }
        if (end.burnt()) {
            // Queimado: bolhas e rachaduras escuras.
            var mid = points.get(points.size() / 2);
            for (int i = 0; i < 3; i++) {
                double ox = (i - 1) * .12, oz = (i % 2 == 0 ? 1 : -1) * radius * .7;
                box(pose, solid, new Assembly.Box(mid[0] + ox - .06, mid[1] + radius * .5, mid[2] + oz - .06, mid[0] + ox + .06,
                        mid[1] + radius * .5 + .1, mid[2] + oz + .06).rotate(turns), 0x2A1A0C, 1, 1, light);
            }
        }
    }

    /** O rolo de fio deitado no tampo: o fio enrolado no meio, as abas de plástico e o furo do eixo. */
    private static void reel(PoseStack pose, VertexConsumer solid, double[] center, int color, int light, int turns) {
        double r = Wiring.REEL_RADIUS, h = Wiring.REEL_HEIGHT / 2;
        tube(pose, solid, List.of(new double[] {center[0], center[1] - h + .1, center[2]}, new double[] {center[0], center[1] + h - .1, center[2]}),
                r, color, light, turns, true);
        for (double y : new double[] {-h, h - .1}) {
            tube(pose, solid, List.of(new double[] {center[0], center[1] + y, center[2]}, new double[] {center[0], center[1] + y + .1, center[2]}),
                    r + .22, REEL, light, turns, true);
        }
        tube(pose, solid, List.of(new double[] {center[0], center[1] + h, center[2]}, new double[] {center[0], center[1] + h + .01, center[2]}),
                .3, 0x2A2C30, light, turns, true);
    }

    /** Com fio na mão: o holograma das ligações do projeto que ainda faltam, e o fio que está sendo estendido. */
    private static void guides(CloseUp closeUp, WorkbenchBlockEntity bench, Assembly.Area area, Collection<String> installed,
                               PoseStack pose, MultiBufferSource buffers, int turns, float time) {
        if (closeUp.tool == null || !closeUp.tool.wire()) return;
        var glow = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        float pulse = .5f + .5f * (float) Math.sin(time * .15f);
        var pads = bench.pads(area);
        var wires = bench.wires(area);
        for (var link : Assembly.HARNESS) {
            var a = Assembly.pinRef(link.a());
            var b = Assembly.pinRef(link.b());
            if (!usable(area, installed, pads, a) || !usable(area, installed, pads, b)) continue;
            if (Wiring.at(wires, a.id()) != null || Wiring.at(wires, b.id()) != null) continue;
            var start = closeUp.wireStart;
            if (start != null && !start.id().equals(a.id()) && !start.id().equals(b.id())) continue;
            var path = Wiring.route(area, installed, a, b, Wiring.SLACK);
            tube(pose, glow, path.points(), WIRE_RADIUS * 1.2, link.red() ? 0xFF6060 : HOLOGRAM, .2f + .15f * pulse, FULL_BRIGHT, turns, false);
        }
        var start = closeUp.wireStart;
        if (start == null) return;
        // O fio novo sai do primeiro copinho e vai até o copinho embaixo do mouse (ou fica de pé, esperando).
        var hovered = closeUp.hoveredPin;
        int color = closeUp.tool == CloseUp.Tool.WIRE_RED ? RED : BLACK;
        List<double[]> points;
        if (hovered != null && !hovered.id().equals(start.id())) {
            points = Wiring.route(area, installed, start, hovered, Wiring.SLACK).points();
        } else {
            var c = Wiring.cup(area, start);
            points = List.of(c, new double[] {c[0], c[1] + 1.2, c[2]});
        }
        tube(pose, glow, points, WIRE_RADIUS, color, .75f, FULL_BRIGHT, turns, true);
    }

    private static boolean usable(Assembly.Area area, Collection<String> installed, Collection<String> pads, Assembly.PinRef ref) {
        return Assembly.present(pads, ref.pad()) && installed.contains(ref.pad().host());
    }

    /** O alicate, o desencapador, o tubo e o soprador flutuando em cima do ponto mirado no fio. */
    private static void tools(CloseUp closeUp, Assembly.Area area, PoseStack pose, MultiBufferSource buffers, int turns, int light, float time) {
        var tool = closeUp.tool;
        var p = closeUp.hoveredPoint;
        if (tool == null || !tool.onWire() || p == null) return;
        var solid = buffers.getBuffer(RenderType.entitySolid(WHITE));
        boolean working = closeUp.working != null;
        switch (tool) {
            case CUTTER -> {
                // Bico de aço aberto em V em volta do fio e os dois cabos vermelhos.
                double open = .14;
                part(pose, solid, p, -open - .05, .02, -.05, -open + .03, .32, .05, STEEL, light, turns);
                part(pose, solid, p, open - .03, .02, -.05, open + .05, .32, .05, STEEL, light, turns);
                part(pose, solid, p, -.08, .32, -.07, .08, .42, .07, STEEL, light, turns);
                part(pose, solid, p, -.2, .42, -.06, -.06, 1.7, .06, CUTTER_GRIP, light, turns);
                part(pose, solid, p, .06, .42, -.06, .2, 1.7, .06, CUTTER_GRIP, light, turns);
            }
            case STRIPPER -> {
                // As garras prendem a capa e, segurando, vão puxando para fora da ponta.
                double pull = working ? closeUp.live.strip() * Wiring.MM * .6 : 0;
                part(pose, solid, p, -.12 - pull, -.08, -.13, .12 - pull, .26, -.06, STEEL, light, turns);
                part(pose, solid, p, -.12 - pull, -.08, .06, .12 - pull, .26, .13, STEEL, light, turns);
                part(pose, solid, p, -.07 - pull, .26, -.13, .07 - pull, 1.65, -.04, STRIPPER_GRIP, light, turns);
                part(pose, solid, p, -.07 - pull, .26, .04, .07 - pull, 1.65, .13, STRIPPER_GRIP, light, turns);
            }
            case TUBE -> {
                // Um pedaço de tubo preto, pronto para enfiar.
                tube(pose, solid, List.of(new double[] {p[0] - .35, p[1] + .6, p[2]}, new double[] {p[0] + .35, p[1] + .6, p[2]}),
                        .17, TUBE, light, turns, true);
            }
            case HEAT_GUN -> {
                // Bocal de metal apontado para o tubo, corpo cinza com faixa laranja e o cabo.
                double gap = working ? .45 : .8;
                tube(pose, solid, List.of(new double[] {p[0], p[1] + gap, p[2]}, new double[] {p[0], p[1] + gap + .7, p[2]}),
                        .16, STEEL, light, turns, true);
                part(pose, solid, p, -.3, gap + .7, -.3, .3, gap + 1.5, .3, GUN_BODY, light, turns);
                part(pose, solid, p, -.31, gap + 1.05, -.31, .31, gap + 1.15, .31, GUN_ACCENT, light, turns);
                part(pose, solid, p, .3, gap + 1.1, -.12, 1.25, gap + 1.35, .12, GUN_BODY, light, turns);
                if (working) {
                    // A boca do bocal fica em brasa.
                    var glow = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
                    float flicker = .45f + .15f * (float) Math.sin(time * 1.3f);
                    box(pose, glow, new Assembly.Box(p[0] - .17, p[1] + gap - .02, p[2] - .17, p[0] + .17, p[1] + gap + .12, p[2] + .17)
                            .rotate(turns), HOT, 1, flicker, FULL_BRIGHT);
                }
            }
            default -> { }
        }
    }

    /** Uma caixa da ferramenta, relativa ao ponto mirado. */
    private static void part(PoseStack pose, VertexConsumer out, double[] p, double x1, double y1, double z1, double x2, double y2, double z2,
                             int color, int light, int turns) {
        box(pose, out, new Assembly.Box(p[0] + x1, p[1] + y1, p[2] + z1, p[0] + x2, p[1] + y2, p[2] + z2).rotate(turns), color, 1, 1, light);
    }

    static int lerp(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    static void tube(PoseStack pose, VertexConsumer out, List<double[]> points, double radius, int rgb, int light, int turns, boolean caps) {
        tube(pose, out, points, radius, rgb, 1, light, turns, caps);
    }

    /**
     * Um tubo redondo ao longo dos pontos (coordenadas da mesa, pixels). Cada anel usa um referencial que vai sendo
     * "transportado" de um ponto ao outro, então o tubo não torce nas curvas; as normais são as do anel (sombreado suave).
     */
    static void tube(PoseStack pose, VertexConsumer out, List<double[]> points, double radius, int rgb, float alpha, int light,
                     int turns, boolean caps) {
        int n = points.size();
        if (n < 2) return;
        var pts = new double[n][];
        for (int i = 0; i < n; i++) {
            var p = points.get(i);
            var flat = Assembly.rotate(p[0], p[2], turns);
            pts[i] = new double[] {flat[0] / 16, p[1] / 16, flat[1] / 16};
        }
        double r = radius / 16;
        var tangents = new double[n][];
        for (int i = 0; i < n; i++) {
            var a = pts[Math.max(0, i - 1)];
            var b = pts[Math.min(n - 1, i + 1)];
            tangents[i] = normalize(new double[] {b[0] - a[0], b[1] - a[1], b[2] - a[2]});
        }
        // Primeiro referencial: qualquer direção perpendicular à tangente.
        var t0 = tangents[0];
        var normal = normalize(Math.abs(t0[1]) < .9 ? cross(t0, new double[] {0, 1, 0}) : cross(t0, new double[] {1, 0, 0}));
        var normals = new double[n][];
        var binormals = new double[n][];
        for (int i = 0; i < n; i++) {
            var t = tangents[i];
            double dot = normal[0] * t[0] + normal[1] * t[1] + normal[2] * t[2];
            var projected = new double[] {normal[0] - dot * t[0], normal[1] - dot * t[1], normal[2] - dot * t[2]};
            if (length(projected) > 1e-6) normal = normalize(projected);
            normals[i] = normal;
            binormals[i] = cross(t, normal);
        }
        float red = (rgb >> 16 & 255) / 255f, green = (rgb >> 8 & 255) / 255f, blue = (rgb & 255) / 255f;
        var matrix = pose.last().pose();
        var normalMatrix = pose.last().normal();
        for (int i = 0; i < n - 1; i++) {
            for (int k = 0; k < SIDES; k++) {
                int k2 = (k + 1) % SIDES;
                var d1 = ring(normals[i], binormals[i], k);
                var d2 = ring(normals[i], binormals[i], k2);
                var d3 = ring(normals[i + 1], binormals[i + 1], k2);
                var d4 = ring(normals[i + 1], binormals[i + 1], k);
                vertex(out, matrix, normalMatrix, pts[i], d1, r, red, green, blue, alpha, light);
                vertex(out, matrix, normalMatrix, pts[i], d2, r, red, green, blue, alpha, light);
                vertex(out, matrix, normalMatrix, pts[i + 1], d3, r, red, green, blue, alpha, light);
                vertex(out, matrix, normalMatrix, pts[i + 1], d4, r, red, green, blue, alpha, light);
            }
        }
        if (!caps) return;
        // Tampas das pontas (a capa cortada e a ponta do cobre).
        for (int end = 0; end < 2; end++) {
            int i = end == 0 ? 0 : n - 1;
            var t = tangents[i];
            var facing = end == 0 ? new double[] {-t[0], -t[1], -t[2]} : t;
            for (int k = 0; k < SIDES; k++) {
                int k2 = (k + 1) % SIDES;
                var d1 = ring(normals[i], binormals[i], end == 0 ? k2 : k);
                var d2 = ring(normals[i], binormals[i], end == 0 ? k : k2);
                capVertex(out, matrix, normalMatrix, pts[i], facing, red, green, blue, alpha, light);
                vertex(out, matrix, normalMatrix, pts[i], d1, r, facing, red, green, blue, alpha, light);
                vertex(out, matrix, normalMatrix, pts[i], d2, r, facing, red, green, blue, alpha, light);
                capVertex(out, matrix, normalMatrix, pts[i], facing, red, green, blue, alpha, light);
            }
        }
    }

    private static double[] ring(double[] normal, double[] binormal, int k) {
        double angle = Math.PI * 2 * k / SIDES, c = Math.cos(angle), s = Math.sin(angle);
        return new double[] {normal[0] * c + binormal[0] * s, normal[1] * c + binormal[1] * s, normal[2] * c + binormal[2] * s};
    }

    private static void vertex(VertexConsumer out, org.joml.Matrix4f matrix, org.joml.Matrix3f normalMatrix, double[] center, double[] d,
                               double r, float red, float green, float blue, float alpha, int light) {
        vertex(out, matrix, normalMatrix, center, d, r, d, red, green, blue, alpha, light);
    }

    private static void vertex(VertexConsumer out, org.joml.Matrix4f matrix, org.joml.Matrix3f normalMatrix, double[] center, double[] d,
                               double r, double[] normal, float red, float green, float blue, float alpha, int light) {
        out.vertex(matrix, (float) (center[0] + d[0] * r), (float) (center[1] + d[1] * r), (float) (center[2] + d[2] * r))
                .color(red, green, blue, alpha).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normalMatrix, (float) normal[0], (float) normal[1], (float) normal[2]).endVertex();
    }

    private static void capVertex(VertexConsumer out, org.joml.Matrix4f matrix, org.joml.Matrix3f normalMatrix, double[] center,
                                  double[] normal, float red, float green, float blue, float alpha, int light) {
        out.vertex(matrix, (float) center[0], (float) center[1], (float) center[2]).color(red, green, blue, alpha).uv(0, 0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMatrix, (float) normal[0], (float) normal[1], (float) normal[2])
                .endVertex();
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double length(double[] v) {
        return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    private static double[] normalize(double[] v) {
        double l = length(v);
        return l < 1e-9 ? new double[] {0, 1, 0} : new double[] {v[0] / l, v[1] / l, v[2] / l};
    }
}
