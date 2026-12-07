package br.tonydeferro;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Fios do chicote, sem nada do Minecraft (testado com JUnit).
 *
 * <p>Um fio liga dois copinhos de solda (dos plugues ou dos terminais da bobina). Ele sai do rolo: a primeira ponta já
 * vem cortada, a segunda fica presa no rolo até o alicate cortar. Cada ponta passa por desencapar (o comprimento do
 * cobre conta), enfiar o tubo termo-retrátil (tem que ser antes de soldar), soldar (na estação), passar o tubo por
 * cima da solda e encolher com o soprador (tempo demais queima o tubo). A ordem não é imposta: fazer fora de ordem
 * tem consequência (solda fria, tubo encolhido longe da solda).
 */
final class Wiring {
    /** Desencapado bom, em milímetros; o desencapador puxa a capa STRIP_RATE mm por tick (até STRIP_LIMIT). */
    static final double STRIP_MIN = 4, STRIP_MAX = 7, STRIP_LIMIT = 12, STRIP_RATE = .2;
    /** Quanto cobre aparece no desenho (pixels) por milímetro desencapado. */
    static final double MM = .06;
    /** O soprador encolhe o tubo SHRINK_RATE por tick; encolhido de vez, começa a queimar BURN_RATE por tick. */
    static final double SHRINK_RATE = .025, SHRUNK = .85, BURN_RATE = .03;
    /** Folga de um fio novo, quanto cada corte da ponta tira e a mínima (pixels de fio sobrando). */
    static final double SLACK = 1.2, TRIM = .4, MIN_SLACK = .3;
    /** Pedaço da ponta (pixels de fio) onde as ferramentas da ponta mexem; comprimento do tubo. */
    static final double END_ZONE = 1.1, TUBE_LENGTH = .7;
    /** Onde o fio entra no copinho: um pouco acima da base da perninha. */
    static final double CUP = .12;

    enum Tube { NONE, PARKED, OVER }

    /** Uma ponta do fio: quanto foi desencapada (mm), o tubo e o quanto ele encolheu e queimou. */
    record End(float strip, Tube tube, float shrink, float burn) {
        static final End NEW = new End(0, Tube.NONE, 0, 0);

        boolean shrunk() {
            return shrink >= SHRUNK;
        }

        boolean burnt() {
            return burn >= 1;
        }
    }

    /** Um fio: os dois copinhos (ids de {@link Assembly.PinRef}), a cor, se já saiu do rolo, a folga e as pontas. */
    record Wire(String a, String b, boolean red, boolean cut, float slack, End endA, End endB) {
        String id() {
            return a + ">" + b;
        }

        String pin(int end) {
            return end == 0 ? a : b;
        }

        End end(int end) {
            return end == 0 ? endA : endB;
        }

        Wire with(int end, End value) {
            return end == 0 ? new Wire(a, b, red, cut, slack, value, endB) : new Wire(a, b, red, cut, slack, endA, value);
        }

        /** Esta ponta ainda está presa no rolo (só a segunda, antes do corte). */
        boolean onReel(int end) {
            return end == 1 && !cut;
        }
    }

    enum Problem { OK, NOT_TERMINAL, SAME_PIN, TAKEN, ON_REEL, SOLDERED, TOO_SHORT, NO_TUBE, TUBE_STUCK, SOLDER_FIRST, ALREADY }

    /** Resultado de uma ação num fio: o fio como fica (ou null se ele sai) ou por que não deu. */
    record Step(Problem problem, Wire wire) {
        boolean ok() {
            return problem == Problem.OK;
        }

        static Step done(Wire wire) {
            return new Step(Problem.OK, wire);
        }

        static Step refused(Problem problem) {
            return new Step(problem, null);
        }
    }

    private Wiring() {}

    /** O fio com uma ponta neste copinho, ou null. */
    static Wire at(Collection<Wire> wires, String pin) {
        for (var wire : wires) if (wire.a.equals(pin) || wire.b.equals(pin)) return wire;
        return null;
    }

    /** Qual ponta do fio está neste copinho (0 ou 1). */
    static int endAt(Wire wire, String pin) {
        return wire.a.equals(pin) ? 0 : 1;
    }

    /** Estende um fio novo do copinho `a` (onde ele começa, já cortado) até `b` (a ponta que fica no rolo). */
    static Step lay(Collection<Wire> wires, Assembly.PinRef a, Assembly.PinRef b, boolean red) {
        if (!a.pad().terminal() || !b.pad().terminal()) return Step.refused(Problem.NOT_TERMINAL);
        if (a.id().equals(b.id())) return Step.refused(Problem.SAME_PIN);
        if (at(wires, a.id()) != null || at(wires, b.id()) != null) return Step.refused(Problem.TAKEN);
        return Step.done(new Wire(a.id(), b.id(), red, false, (float) SLACK, End.NEW, End.NEW));
    }

    /** Alicate no fio ainda preso ao rolo: corta. */
    static Step cutReel(Wire wire) {
        if (wire.cut) return Step.refused(Problem.ALREADY);
        return Step.done(new Wire(wire.a, wire.b, wire.red, true, wire.slack, wire.endA, wire.endB));
    }

    /** Alicate na ponta (sem solda): corta fora o pedaço desencapado para refazer; o fio fica mais curto. */
    static Step trim(Wire wire, int end, boolean soldered) {
        if (wire.onReel(end)) return Step.refused(Problem.ON_REEL);
        if (soldered) return Step.refused(Problem.SOLDERED);
        if (wire.slack - TRIM < MIN_SLACK) return Step.refused(Problem.TOO_SHORT);
        var old = wire.end(end);
        var cut = new Wire(wire.a, wire.b, wire.red, wire.cut, (float) (wire.slack - TRIM), wire.endA, wire.endB);
        // O tubo estacionado no fio continua lá; o cobre sai junto com o pedaço cortado.
        return Step.done(cut.with(end, new End(0, old.tube(), old.shrink(), old.burn())));
    }

    /** Alicate no meio do fio: tira o fio inteiro, se nenhuma ponta estiver soldada. */
    static Step remove(Wire wire, boolean solderedA, boolean solderedB) {
        if (solderedA || solderedB) return Step.refused(Problem.SOLDERED);
        return Step.done(null);
    }

    /** O desencapador terminou de puxar a capa: a ponta fica com `mm` de cobre (nunca menos do que já tinha). */
    static Step strip(Wire wire, int end, double mm, boolean soldered) {
        if (wire.onReel(end)) return Step.refused(Problem.ON_REEL);
        if (soldered) return Step.refused(Problem.SOLDERED);
        var old = wire.end(end);
        float strip = (float) Math.max(old.strip(), Math.min(STRIP_LIMIT, mm));
        return Step.done(wire.with(end, new End(strip, old.tube(), old.shrink(), old.burn())));
    }

    /**
     * Tubo termo-retrátil na ponta. Sem tubo: enfia no fio, estacionado longe da ponta (só dá antes de soldar).
     * Estacionado: depois de soldar, desliza por cima da solda (se não tiver sido encolhido no lugar errado).
     */
    static Step tube(Wire wire, int end, boolean soldered) {
        if (wire.onReel(end)) return Step.refused(Problem.ON_REEL);
        var old = wire.end(end);
        return switch (old.tube()) {
            case NONE -> soldered ? Step.refused(Problem.SOLDERED)
                    : Step.done(wire.with(end, new End(old.strip(), Tube.PARKED, 0, 0)));
            case PARKED -> old.shrink() > .05 ? Step.refused(Problem.TUBE_STUCK)
                    : !soldered ? Step.refused(Problem.SOLDER_FIRST)
                    : Step.done(wire.with(end, new End(old.strip(), Tube.OVER, 0, 0)));
            case OVER -> Step.refused(Problem.ALREADY);
        };
    }

    /** O soprador terminou: grava o quanto o tubo encolheu e queimou. */
    static Step shrink(Wire wire, int end, double shrink, double burn) {
        var old = wire.end(end);
        if (old.tube() == Tube.NONE) return Step.refused(Problem.NO_TUBE);
        return Step.done(wire.with(end, new End(old.strip(), old.tube(), (float) Math.min(1, Math.max(old.shrink(), shrink)),
                (float) Math.min(1.5, Math.max(old.burn(), burn)))));
    }

    /** Um tick do soprador no tubo: encolhe e, passado do ponto, queima. */
    static End blow(End end) {
        if (end.tube() == Tube.NONE) return end;
        double shrink = Math.min(1, end.shrink() + SHRINK_RATE);
        double burn = end.shrink() >= 1 ? end.burn() + BURN_RATE : end.burn();
        return new End(end.strip(), end.tube(), (float) shrink, (float) Math.min(1.5, burn));
    }

    enum StripState { NONE, SHORT, GOOD, LONG }

    static StripState stripState(End end) {
        if (end.strip() <= .05) return StripState.NONE;
        if (end.strip() < STRIP_MIN) return StripState.SHORT;
        return end.strip() > STRIP_MAX ? StripState.LONG : StripState.GOOD;
    }

    /**
     * Quanto o estanho consegue molhar o cobre desta ponta na solda: com a capa ainda no fio não molha nada (sai
     * solda fria e cheiro de plástico queimado); pouco cobre molha mal.
     */
    static double contact(End end) {
        return switch (stripState(end)) {
            case NONE -> 0;
            case SHORT -> .35;
            default -> 1;
        };
    }

    // ---------------------------------------------------------------- caminho do fio

    /** Pontos de um fio (coordenadas da mesa, pixels) e o comprimento acumulado até cada um. */
    record Path(List<double[]> points, double[] lengths) {
        double length() {
            return lengths[lengths.length - 1];
        }

        /** O ponto a `s` pixels do começo, andando pelo fio. */
        double[] at(double s) {
            s = Math.max(0, Math.min(length(), s));
            for (int i = 1; i < lengths.length; i++) {
                if (lengths[i] >= s) {
                    double f = lengths[i] == lengths[i - 1] ? 0 : (s - lengths[i - 1]) / (lengths[i] - lengths[i - 1]);
                    var p = points.get(i - 1);
                    var q = points.get(i);
                    return new double[] {p[0] + (q[0] - p[0]) * f, p[1] + (q[1] - p[1]) * f, p[2] + (q[2] - p[2]) * f};
                }
            }
            return points.get(points.size() - 1).clone();
        }

        /** Os pontos entre `from` e `to` pixels do começo (para desenhar um pedaço do fio). */
        List<double[]> slice(double from, double to) {
            var result = new ArrayList<double[]>();
            if (to - from < 1e-4) return result;
            result.add(at(from));
            for (int i = 0; i < lengths.length; i++) if (lengths[i] > from + 1e-4 && lengths[i] < to - 1e-4) result.add(points.get(i));
            result.add(at(to));
            return result;
        }

        static Path of(List<double[]> points) {
            var lengths = new double[points.size()];
            for (int i = 1; i < points.size(); i++) lengths[i] = lengths[i - 1] + distance(points.get(i - 1), points.get(i));
            return new Path(points, lengths);
        }
    }

    /**
     * Caminhos guiados do chicote certo, em coordenadas do projeto: na bota, o fio da placa até a bobina passa por fora,
     * pela lateral, embaixo da placa da canela e por cima do casco (senão atravessaria o casco do pé).
     */
    private static final Map<String, List<double[]>> GUIDES = Map.of(
            // O fio desce da placa para os terminais em cima da bobina, passando por cima da última presilha.
            "boot:plug_out>coil_tabs", List.of(new double[] {17.4, 26, 4}, new double[] {19.6, 25.5, 4}, new double[] {19.65, 23.4, 4}),
            "gauntlet:plug_out>coil_tabs", List.of(new double[] {15.4, 26, 5}, new double[] {16.6, 25.5, 5},
                    new double[] {16.65, 23.4, 5}));

    /** Onde fica a entrada do copinho de um fio, em coordenadas da mesa. */
    static double[] cup(Assembly.Area area, Assembly.PinRef ref) {
        var p = Assembly.pinCenter(area, ref);
        return new double[] {p[0], p[1] + CUP, p[2]};
    }

    /** O caminho de um fio. */
    static Path route(Assembly.Area area, Collection<String> installed, Wire wire) {
        return route(area, installed, Assembly.pinRef(wire.a), Assembly.pinRef(wire.b), wire.slack);
    }

    /**
     * O caminho entre dois copinhos: sobe de cada um e faz um arco por cima, alto o bastante para não atravessar as
     * peças montadas (quanto mais folga, mais alto). Nas ligações com guia, passa pelos pontos da guia.
     */
    static Path route(Assembly.Area area, Collection<String> installed, Assembly.PinRef a, Assembly.PinRef b, double slack) {
        var p0 = cup(area, a);
        var p3 = cup(area, b);
        var guide = guide(area, a, b);
        if (guide != null) {
            var control = new ArrayList<double[]>();
            control.add(p0);
            control.add(new double[] {p0[0], p0[1] + .5 + slack * .2, p0[2]});
            control.addAll(guide);
            control.add(new double[] {p3[0], p3[1] + .5 + slack * .2, p3[2]});
            control.add(p3);
            return Path.of(catmullRom(control, 8));
        }
        var obstacles = obstacles(area, installed);
        List<double[]> best = null;
        int bestHits = Integer.MAX_VALUE;
        for (int k = 0; k <= 24; k++) {
            double lift = .6 + slack * .4 + k * .35;
            var points = bezier(p0, new double[] {p0[0], p0[1] + lift, p0[2]}, new double[] {p3[0], p3[1] + lift, p3[2]}, p3, 32);
            int hits = hits(points, obstacles);
            if (hits < bestHits) {
                best = points;
                bestHits = hits;
            }
            if (hits == 0) break;
        }
        return Path.of(best);
    }

    /**
     * O fio que ainda está no rolo: sobe da ponta, faz a curva e entra de lado no enrolado do rolo, que fica deitado
     * no tampo do lado de fora do membro.
     */
    static Path reel(Assembly.Area area, Collection<String> installed, double[] end) {
        var spool = reelCenter(area, end);
        double side = Math.signum(end[2] - spool[2]);
        var exit = new double[] {spool[0], spool[1], spool[2] + side * REEL_RADIUS};
        // Sobe o quanto precisar para passar por cima das peças e dos componentes em cima delas.
        var obstacles = obstacles(area, installed);
        List<double[]> best = null;
        for (int k = 0; k <= 24; k++) {
            double lift = 2.2 + k * .4;
            var points = bezier(end, new double[] {end[0], end[1] + lift, end[2]},
                    new double[] {exit[0], end[1] + lift, exit[2] + side * 1.4}, exit, 24);
            best = points;
            if (clear(points, obstacles)) break;
        }
        return Path.of(best);
    }

    /** Altura que o rabicho do rolo deixa livre acima das peças, para não raspar nos componentes delas. */
    private static final double COMPONENT_CLEARANCE = 1.6;

    /** Se os pontos do meio passam acima de toda peça que têm embaixo (com folga para os componentes). */
    private static boolean clear(List<double[]> points, List<Assembly.Box> obstacles) {
        for (int i = 2; i < points.size() - 2; i++) {
            var p = points.get(i);
            for (var box : obstacles) {
                boolean over = p[0] > box.minX() && p[0] < box.maxX() && p[2] > box.minZ() && p[2] < box.maxZ();
                if (over && p[1] < box.maxY() + COMPONENT_CLEARANCE) return false;
            }
        }
        return true;
    }

    /** Raio do enrolado de fio e altura do rolo deitado (pixels). */
    /** Metade da distância entre os dois fios de um par numa rota guiada (pixels). */
    static final double PAIR_GAP = .2;

    static final double REEL_RADIUS = .9, REEL_HEIGHT = .9;

    /** Distância do rolo até a borda do membro (pixels). */
    private static final double REEL_OUT = 2.4;

    /** O centro do rolo de fio, deitado no tampo do lado do membro mais perto da ponta (coordenadas da mesa). */
    static double[] reelCenter(Assembly.Area area, double[] end) {
        double near = area.place(new Assembly.Box(0, 0, -REEL_OUT, 0, 0, -REEL_OUT)).minZ();
        double far = area.place(new Assembly.Box(0, 0, area.project().width() + REEL_OUT, 0, 0, area.project().width() + REEL_OUT)).minZ();
        double z = Math.abs(end[2] - near) <= Math.abs(end[2] - far) ? near : far;
        return new double[] {end[0], Assembly.BENCH_TOP + REEL_HEIGHT / 2, z};
    }

    private static List<double[]> guide(Assembly.Area area, Assembly.PinRef a, Assembly.PinRef b) {
        var forward = GUIDES.get(area.project().id() + ":" + a.pad().id() + ">" + b.pad().id());
        var backward = GUIDES.get(area.project().id() + ":" + b.pad().id() + ">" + a.pad().id());
        var points = forward != null ? forward : backward;
        if (points == null) return null;
        var placed = new ArrayList<double[]>();
        for (var p : points) {
            var box = area.place(new Assembly.Box(p[0], p[1], p[2], p[0], p[1], p[2]));
            placed.add(new double[] {box.minX(), box.minY(), box.minZ()});
        }
        if (forward == null) java.util.Collections.reverse(placed);
        // Os dois fios do par seguem a mesma guia lado a lado: cada um se afasta para o lado do seu copinho, senão
        // um ficaria dentro do outro.
        if (a.pad().pins().size() == 2 && placed.size() > 1) {
            var mine = cup(area, a);
            var other = cup(area, new Assembly.PinRef(a.pad(), 1 - a.index()));
            for (int i = 0; i < placed.size(); i++) {
                var prev = placed.get(Math.max(0, i - 1));
                var next = placed.get(Math.min(placed.size() - 1, i + 1));
                double tx = next[0] - prev[0], tz = next[2] - prev[2], n = Math.hypot(tx, tz);
                if (n < 1e-6) continue;
                double nx = -tz / n, nz = tx / n;
                double side = Math.signum((mine[0] - other[0]) * nx + (mine[2] - other[2]) * nz);
                if (side == 0) side = a.index() == 0 ? 1 : -1;
                var p = placed.get(i);
                placed.set(i, new double[] {p[0] + nx * side * PAIR_GAP, p[1], p[2] + nz * side * PAIR_GAP});
            }
        }
        return placed;
    }

    /** As caixas das peças montadas, engordadas pela grossura do fio. */
    private static List<Assembly.Box> obstacles(Assembly.Area area, Collection<String> installed) {
        var boxes = new ArrayList<Assembly.Box>();
        for (var slot : area.project().slots()) {
            if (!installed.contains(slot.id())) continue;
            for (var look : slot.look()) {
                var b = area.place(look);
                boxes.add(new Assembly.Box(b.minX() - .1, b.minY() - .1, b.minZ() - .1, b.maxX() + .1, b.maxY() + .1, b.maxZ() + .1));
            }
        }
        return boxes;
    }

    /** Quantos pontos do caminho atravessam alguma peça (fora as pontas, que entram nos copinhos). */
    static int hits(List<double[]> points, List<Assembly.Box> obstacles) {
        int hits = 0;
        for (int i = 2; i < points.size() - 2; i++) {
            var p = points.get(i);
            for (var box : obstacles) {
                if (box.contains(p[0], p[1], p[2], 0)) {
                    hits++;
                    break;
                }
            }
        }
        return hits;
    }

    /** Quantos pontos deste fio atravessam as peças montadas (para os testes). */
    static int hits(Assembly.Area area, Collection<String> installed, Path path) {
        return hits(path.points(), obstacles(area, installed));
    }

    private static List<double[]> bezier(double[] p0, double[] p1, double[] p2, double[] p3, int steps) {
        var points = new ArrayList<double[]>();
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps, u = 1 - t;
            double a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
            points.add(new double[] {a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1],
                    a * p0[2] + b * p1[2] + c * p2[2] + d * p3[2]});
        }
        return points;
    }

    /** Curva suave que passa por todos os pontos de controle. */
    private static List<double[]> catmullRom(List<double[]> control, int steps) {
        var points = new ArrayList<double[]>();
        for (int i = 0; i < control.size() - 1; i++) {
            var p0 = control.get(Math.max(0, i - 1));
            var p1 = control.get(i);
            var p2 = control.get(i + 1);
            var p3 = control.get(Math.min(control.size() - 1, i + 2));
            for (int j = i == 0 ? 0 : 1; j <= steps; j++) {
                double t = (double) j / steps, t2 = t * t, t3 = t2 * t;
                var p = new double[3];
                for (int k = 0; k < 3; k++) {
                    p[k] = .5 * (2 * p1[k] + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2
                            + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3);
                }
                points.add(p);
            }
        }
        return points;
    }

    private static double distance(double[] p, double[] q) {
        double dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Onde um raio passa perto do fio: a posição no fio (pixels do começo) e a distância no raio. */
    record Hit(double s, double t) {}

    /** O ponto do fio mais perto do raio (origem o, direção d), se o raio passar a menos de `radius` dele. */
    static Hit hit(Path path, double ox, double oy, double oz, double dx, double dy, double dz, double radius) {
        double dd = dx * dx + dy * dy + dz * dz;
        Hit best = null;
        double bestDistance = radius * radius;
        var points = path.points();
        for (int i = 0; i < points.size() - 1; i++) {
            var p = points.get(i);
            var q = points.get(i + 1);
            double seg = path.lengths()[i + 1] - path.lengths()[i];
            int n = Math.max(1, (int) Math.ceil(seg / .08));
            for (int j = 0; j < n; j++) {
                double f = (double) j / n;
                double x = p[0] + (q[0] - p[0]) * f - ox, y = p[1] + (q[1] - p[1]) * f - oy, z = p[2] + (q[2] - p[2]) * f - oz;
                double t = (x * dx + y * dy + z * dz) / dd;
                if (t <= 0) continue;
                double cx = x - dx * t, cy = y - dy * t, cz = z - dz * t;
                double d = cx * cx + cy * cy + cz * cz;
                if (d < bestDistance) {
                    bestDistance = d;
                    best = new Hit(path.lengths()[i] + seg * f, t);
                }
            }
        }
        return best;
    }
}
