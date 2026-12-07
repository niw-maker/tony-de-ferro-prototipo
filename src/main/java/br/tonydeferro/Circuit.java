package br.tonydeferro;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A parte elétrica de um membro, sem nada do Minecraft (testada com JUnit). Monta o circuito a partir do que está
 * montado, encaixado, soldado e ligado por fio, e resolve as tensões e correntes por análise nodal.
 *
 * <p>Fontes: a bateria (12 V), ligada ao chicote pelo plugue do conector dela, e a fonte de bancada (tensão e limite
 * de corrente ajustáveis), presa por duas garras em quaisquer perninhas ou copinhos. O chip da placa é um regulador:
 * com a entrada e a saída bem soldadas, entrega na saída uma fração da entrada (o modo de espera, em que a bobina só
 * brilha fraco). Sem os capacitores, a saída oscila.
 *
 * <p>As soldas decidem a passagem: boa (ou com estanho demais) conduz; pouco estanho conduz mal; fria é um mau contato
 * que liga e desliga sozinho; queimada ou sem solda não conduz; ponte liga a perninha à vizinha.
 *
 * <p>Os nós têm os ids das perninhas e copinhos ({@link Assembly.PinRef#id}): é neles que o multímetro e as garras encostam.
 *
 * <p>Peças queimadas ({@link Overload}) deixam de funcionar: a bobina e o fio abrem, o chip para de regular e o
 * capacitor estourado deixa a saída oscilando.
 */
final class Circuit {
    static final double BATTERY_VOLTS = 12, BATTERY_R = .05, BATTERY_EMPTY = 10.8;
    /** Resistência da bobina, do consumo do chip, de um fio e de um encaixe (plugue no conector). */
    static final double COIL_R = 3, CHIP_R = 600, WIRE_R = .02, MATE_R = .005, CHIP_OUT_R = .1, SUPPLY_R = .01;
    /** Fração da entrada que o chip entrega na saída, em espera; abaixo de `CHIP_MIN` volts ele não liga. */
    static final double STANDBY = .15, CHIP_MIN = 3;
    /** Limites da fonte de bancada (bem acima do que as peças aguentam: dá para fazer besteira). */
    static final double MAX_VOLTS = 60, MAX_AMPS = 20;
    /** Acima disso o multímetro mostra "OL" (circuito aberto); abaixo de `BEEP` ele apita na continuidade. */
    static final double OPEN = 1e7, BEEP = 2;
    /** Fuga minúscula de cada nó para a referência: mantém a conta possível em pedaços soltos do circuito. */
    private static final double LEAK = 1e-9;

    /** As trilhas da placa: entrada (+ da bateria), saída (+ da bobina), o sinal do painel de testes e o negativo comum. */
    enum Net { IN, OUT, CTRL, GND }

    /** Em que trilha cai cada perninha dos componentes da placa (na ordem das perninhas). */
    static final Map<String, List<Net>> BOARD_NETS = Map.of(
            "connector_1", List.of(Net.IN, Net.GND),
            "connector_2", List.of(Net.OUT, Net.GND),
            "connector_3", List.of(Net.CTRL, Net.GND),
            "chip", List.of(Net.IN, Net.OUT, Net.GND, Net.GND),
            "cap_1", List.of(Net.IN, Net.GND), "cap_3", List.of(Net.IN, Net.GND),
            "cap_2", List.of(Net.OUT, Net.GND), "cap_4", List.of(Net.OUT, Net.GND));

    /** Plugue → conector em que ele entra (os copinhos do plugue encostam nas perninhas do conector). */
    private static final Map<String, String> MATES = Map.of("plug_in", "connector_1", "plug_out", "connector_2");

    /**
     * O que o circuito de um membro precisa saber: peças montadas, componentes encaixados, soldas, fios e o que já
     * queimou (ids de {@link Overload}: "coil", "chip", "cap_1", "wire:<id do fio>").
     */
    record Limb(Collection<String> installed, Collection<String> pads, Map<String, Soldering.Quality> joints,
                Collection<Wiring.Wire> wires, Collection<String> broken, double charge, double command) {
        Limb(Collection<String> installed, Collection<String> pads, Map<String, Soldering.Quality> joints, Collection<Wiring.Wire> wires) {
            this(installed, pads, joints, wires, List.of());
        }

        Limb(Collection<String> installed, Collection<String> pads, Map<String, Soldering.Quality> joints, Collection<Wiring.Wire> wires,
             Collection<String> broken) {
            this(installed, pads, joints, wires, broken, 1, STANDBY);
        }

        /** Tensão da bateria agora: 12 V cheia, cai devagar e corta de vez quando descarrega. */
        double batteryVolts() {
            return charge <= 0 ? 0 : BATTERY_EMPTY + (BATTERY_VOLTS - BATTERY_EMPTY) * charge;
        }

        boolean broken(String part) {
            return broken.contains(part);
        }
    }

    /**
     * A fonte de bancada: em que membro estão as garras, em que perninha está cada uma (null = solta), a tensão e o
     * limite de corrente escolhidos e se está ligada.
     */
    record Supply(String area, String red, String black, double volts, double amps, boolean on) {
        static final Supply OFF = new Supply(null, null, null, 5, 1, false);

        /** Prende uma garra (vermelha ou preta) numa perninha; trocar de membro solta as duas antes. */
        Supply clip(String area, String pin, boolean red) {
            var base = area.equals(this.area) ? this : new Supply(area, null, null, volts, amps, on);
            String r = red ? pin : pin.equals(base.red) ? null : base.red;
            String b = red ? pin.equals(base.black) ? null : base.black : pin;
            return new Supply(area, r, b, volts, amps, on);
        }

        /** Solta a garra que estiver nesta perninha. */
        Supply unclip(String pin) {
            return new Supply(area, pin.equals(red) ? null : red, pin.equals(black) ? null : black, volts, amps, on);
        }

        Supply set(double volts, double amps) {
            return new Supply(area, red, black, clamp(volts, 0, MAX_VOLTS), clamp(amps, 0, MAX_AMPS), on);
        }

        Supply power(boolean on) {
            return new Supply(area, red, black, volts, amps, on);
        }

        /** As duas garras presas neste membro. */
        boolean clipped(String area) {
            return area.equals(this.area) && red != null && black != null && !red.equals(black);
        }
    }

    /** Como a bobina está: brilho (0 a 1, passa de 1 acima de 12 V), firme (com estabilizador) e se já empurra o ar. */
    record Coil(double level, boolean steady, boolean push) {
        static final Coil OFF = new Coil(0, false, false);
    }

    /**
     * O resultado: tensão de cada nó, o que a fonte está entregando, a tensão na bobina e o que o chip quer pôr na
     * saída (se a saída está com mais que isso, a tensão está entrando pela saída da placa).
     */
    record Result(Map<String, Integer> index, double[] volts, double supplyVolts, double supplyAmps, boolean limited,
                  double coilVolts, double batteryAmps, double chipSetpoint) {
        /** Tensão de um nó (0 se ele nem faz parte do circuito). */
        double volts(String node) {
            var i = index.get(node);
            return i == null ? 0 : volts[i];
        }

        /** O que o multímetro mostra com a ponta vermelha em `red` e a preta em `black`. */
        double between(String red, String black) {
            return volts(red) - volts(black);
        }
    }

    private Circuit() {}

    /** Resolve o circuito de um membro; `supply` só conta se as garras estiverem nele. `time` move os maus contatos. */
    static Result solve(Limb limb, Supply supply, String area, long time) {
        var graph = build(limb, time, true);
        boolean useSupply = supply != null && supply.on() && supply.clipped(area);
        int sp = useSupply ? graph.node(supply.red()) : -1, sm = useSupply ? graph.node(supply.black()) : -1;
        boolean chip = graph.chip;
        int in = chip ? graph.node("chip#0") : -1, out = chip ? graph.node("chip#1") : -1, gnd = chip ? graph.node("chip#2") : -1;
        double ripple = graph.ripple ? 1 + .45 * (noise("ripple", time) * 2 - 1) : 1;
        double supplyV = useSupply ? supply.volts() : 0, regulator = 0, setpoint = 0;
        boolean backfed = false;
        double[] v = new double[graph.size()];
        // O que a placa puxa da entrada: a mesma potência que entrega na saída (um conversor sem perdas).
        double draw = 0;
        // A saída do chip depende da entrada e a entrada da saída: algumas voltas até assentar.
        for (int round = 0; round < 12; round++) {
            var fixed = new ArrayList<Source>();
            if (chip && regulator > 0) fixed.add(new Source(out, gnd, regulator, CHIP_OUT_R));
            double[] inject = null;
            if (chip && draw > 0) {
                inject = new double[graph.size()];
                inject[in] = -draw;
                inject[gnd] = draw;
            }
            if (useSupply) {
                supplyV = supply.volts();
                v = solveWith(graph, fixed, inject, sp, sm, supplyV);
                double current = (supplyV - (v[sp] - v[sm])) / SUPPLY_R;
                if (current > supply.amps()) {
                    // Limite de corrente (modo CC): a corrente varia em linha reta com a tensão da fonte, então duas
                    // contas dão a tensão em que ela cabe no limite.
                    var zero = solveWith(graph, fixed, inject, sp, sm, 0);
                    double i0 = -(zero[sp] - zero[sm]) / SUPPLY_R;
                    double slope = (current - i0) / supply.volts();
                    supplyV = slope > 0 ? clamp((supply.amps() - i0) / slope, 0, supply.volts()) : 0;
                    v = solveWith(graph, fixed, inject, sp, sm, supplyV);
                }
            } else {
                v = graph.solve(fixed, inject);
            }
            if (chip) {
                double vin = v[in] - v[gnd];
                if (regulator > 0 && vin > CHIP_MIN) {
                    double iout = Math.max(0, (regulator - (v[out] - v[gnd])) / CHIP_OUT_R);
                    draw = iout * (v[out] - v[gnd]) / vin;
                } else {
                    draw = 0;
                }
                // A saída do chip só empurra corrente: se de fora vem mais tensão do que ele dá, ele não puxa nada de volta.
                if (regulator > 0 && regulator - (v[out] - v[gnd]) < -1e-6) backfed = true;
                // A placa entrega a fração mandada (espera, ou a potência do painel de testes; acima de 1 ela eleva).
                setpoint = vin >= CHIP_MIN ? limb.command() * vin * ripple : 0;
                regulator = backfed ? 0 : setpoint;
            }
        }
        double amps = 0, outV = 0;
        boolean limited = false;
        if (useSupply) {
            outV = v[sp] - v[sm];
            amps = Math.max(0, (supplyV - outV) / SUPPLY_R);
            limited = supplyV < supply.volts() - 1e-3;
        }
        double battery = 0;
        if (graph.battery) battery = (limb.batteryVolts() - (v[graph.node("battery+")] - v[graph.node("battery-")])) / BATTERY_R;
        var coil = limb.installed().contains(Assembly.COIL_SLOT) ? v[graph.node("coil_tabs#0")] - v[graph.node("coil_tabs#1")] : 0;
        return new Result(graph.index, v, outV, amps, limited, coil, battery, setpoint);
    }

    private static double[] solveWith(Graph graph, List<Source> fixed, double[] inject, int plus, int minus, double volts) {
        var all = new ArrayList<>(fixed);
        all.add(new Source(plus, minus, volts, SUPPLY_R));
        return graph.solve(all, inject);
    }

    /** O que o multímetro mede no modo de resistência entre duas perninhas (com as fontes desligadas); OPEN se não liga. */
    static double resistance(Limb limb, String a, String b, long time) {
        var graph = build(limb, time, false);
        if (!graph.index.containsKey(a) || !graph.index.containsKey(b) || a.equals(b)) return a.equals(b) ? 0 : OPEN;
        int ia = graph.node(a), ib = graph.node(b);
        var inject = new double[graph.size()];
        inject[ia] = 1;
        inject[ib] = -1;
        var v = graph.solve(List.of(), inject);
        double r = v[ia] - v[ib];
        return r > OPEN ? OPEN : r;
    }

    /** Como a bobina deste membro está (queimada não acende, mesmo com tensão nos terminais). */
    static Coil coil(Limb limb, double coilVolts) {
        return limb.broken("coil") ? Coil.OFF : coil(limb.installed(), coilVolts);
    }

    /** O brilho da bobina e o que ele faz, pela tensão nela e pelas peças em volta. */
    static Coil coil(Collection<String> installed, double coilVolts) {
        if (!installed.contains(Assembly.COIL_SLOT)) return Coil.OFF;
        double level = Math.abs(coilVolts) / BATTERY_VOLTS;
        if (level < .01) return Coil.OFF;
        boolean steady = installed.contains("stabilizer");
        return new Coil(level, steady, steady && installed.contains("lens") && level >= PUSH);
    }

    /** Brilho a partir do qual a bobina estabilizada empurra o ar pela lente. */
    static final double PUSH = .6;

    /** Resistência de uma solda agora (infinita = não conduz). */
    static double joint(Soldering.Quality quality, String pin, long time) {
        if (quality == null) return Double.POSITIVE_INFINITY;
        return switch (quality) {
            case GOOD, EXCESS, BRIDGE -> .01;
            case LITTLE -> .8;
            // Mau contato: conduz em parte do tempo, em pedaços de alguns ticks.
            case COLD -> noise(pin, time / 4) < .55 ? 1.5 : Double.POSITIVE_INFINITY;
            default -> Double.POSITIVE_INFINITY;
        };
    }

    /** Resistência do cobre exposto encostando no copinho vizinho. */
    static final double BARE_R = .05;

    /**
     * Um curto por cobre exposto: a ponta do fio (`node`, nó do fio) desencapada demais encosta no outro copinho do
     * mesmo plugue (`touches`). `pin` é o copinho onde o fio está (para as faíscas).
     */
    record Bare(String node, String touches, String pin) {}

    /** As pontas desencapadas demais (acima de {@link Wiring#STRIP_MAX}) que encostam no copinho vizinho. */
    static List<Bare> shorts(Limb limb) {
        var list = new ArrayList<Bare>();
        for (var wire : limb.wires()) {
            for (int e = 0; e < 2; e++) {
                if (e == 1 && !wire.cut()) continue;
                if (wire.end(e).strip() <= Wiring.STRIP_MAX) continue;
                var ref = Assembly.pinRef(wire.pin(e));
                if (ref == null || ref.pad().pins().size() != 2) continue;
                list.add(new Bare("wire:" + wire.id() + "#" + e, new Assembly.PinRef(ref.pad(), 1 - ref.index()).id(), ref.id()));
            }
        }
        return list;
    }

    /**
     * As soldas frias que estão faiscando agora: o mau contato abriu e ficou tensão de um lado e do outro (o arco
     * pula a fresta). É a pista visual de onde está a solda ruim.
     */
    static List<String> arcing(Limb limb, Result result, long time) {
        var list = new ArrayList<String>();
        limb.joints().forEach((pin, quality) -> {
            if (quality != Soldering.Quality.COLD || Double.isFinite(joint(quality, pin, time))) return;
            String other = null;
            for (var wire : limb.wires()) {
                if (wire.a().equals(pin)) other = "wire:" + wire.id() + "#0";
                else if (wire.b().equals(pin) && wire.cut()) other = "wire:" + wire.id() + "#1";
            }
            var ref = Assembly.pinRef(pin);
            var nets = ref == null ? null : BOARD_NETS.get(ref.pad().id());
            if (other == null && nets != null) other = "board:" + nets.get(ref.index());
            if (other != null && Math.abs(result.between(pin, other)) > 1) list.add(pin);
        });
        // Pontas desencapadas sem solda, apoiadas no copinho: faíscam quando o contato solta com tensão.
        for (var wire : limb.wires()) {
            for (int e = 0; e < 2; e++) {
                if (e == 1 && !wire.cut()) continue;
                String pin = wire.pin(e);
                if (limb.joints().containsKey(pin) || Double.isFinite(wireJoint(null, pin, wire.end(e), time))) continue;
                if (wire.end(e).strip() > 0 && Math.abs(result.between(pin, "wire:" + wire.id() + "#" + e)) > 1) list.add(pin);
            }
        }
        return list;
    }

    /**
     * A ponta de um fio no copinho: com solda, vale a solda; sem solda, a ponta desencapada só está apoiada no copinho
     * e faz mau contato (encosta e solta sozinha). Com a capa, não encosta em nada.
     */
    static double wireJoint(Soldering.Quality quality, String pin, Wiring.End end, long time) {
        if (quality != null) return joint(quality, pin, time);
        return end.strip() > 0 && noise("solta:" + pin, time / 3) < .4 ? .1 : Double.POSITIVE_INFINITY;
    }

    /**
     * O sinal do painel de testes chega no chip agora: o conector de controle está encaixado e as duas perninhas dele
     * conduzem (solda fria faz o comando falhar de vez em quando).
     */
    static boolean controlLinked(Collection<String> pads, Map<String, Soldering.Quality> joints, long time) {
        if (!pads.contains("connector_3")) return false;
        for (int i = 0; i < 2; i++) {
            if (!Double.isFinite(joint(joints.get("connector_3#" + i), "connector_3#" + i, time))) return false;
        }
        return true;
    }

    /** Um número de 0 a 1 que muda com o tempo, mas é igual para a mesma perninha no mesmo tick. */
    static double noise(String key, long time) {
        long h = key.hashCode() * 0x9E3779B97F4A7C15L + time * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    // ---------------------------------------------------------------- montagem do circuito

    private record Edge(int a, int b, double r) {}

    /** Uma fonte de tensão com resistência interna (positivo em `plus`). */
    private record Source(int plus, int minus, double volts, double r) {}

    private static final class Graph {
        final Map<String, Integer> index = new LinkedHashMap<>();
        final List<Edge> edges = new ArrayList<>();
        final List<Source> sources = new ArrayList<>();
        boolean battery, chip, ripple;

        int node(String name) {
            return index.computeIfAbsent(name, k -> index.size());
        }

        int size() {
            return index.size();
        }

        void link(String a, String b, double r) {
            if (Double.isFinite(r)) edges.add(new Edge(node(a), node(b), Math.max(r, 1e-4)));
        }

        /** Resolve G·v = i (eliminação de Gauss com pivô). */
        double[] solve(List<Source> extra, double[] inject) {
            int n = size();
            var g = new double[n][n];
            var i = inject == null ? new double[n] : inject.clone();
            for (int k = 0; k < n; k++) g[k][k] += LEAK;
            for (var e : edges) {
                double c = 1 / e.r;
                g[e.a][e.a] += c;
                g[e.b][e.b] += c;
                g[e.a][e.b] -= c;
                g[e.b][e.a] -= c;
            }
            var all = new ArrayList<>(sources);
            all.addAll(extra);
            for (var s : all) {
                // Equivalente de Norton: corrente V/R entrando no positivo, com R em paralelo.
                double c = 1 / s.r;
                g[s.plus][s.plus] += c;
                g[s.minus][s.minus] += c;
                g[s.plus][s.minus] -= c;
                g[s.minus][s.plus] -= c;
                i[s.plus] += s.volts * c;
                i[s.minus] -= s.volts * c;
            }
            for (int col = 0; col < n; col++) {
                int pivot = col;
                for (int r = col + 1; r < n; r++) if (Math.abs(g[r][col]) > Math.abs(g[pivot][col])) pivot = r;
                var row = g[col];
                g[col] = g[pivot];
                g[pivot] = row;
                double t = i[col];
                i[col] = i[pivot];
                i[pivot] = t;
                for (int r = col + 1; r < n; r++) {
                    double f = g[r][col] / g[col][col];
                    if (f == 0) continue;
                    for (int c = col; c < n; c++) g[r][c] -= f * g[col][c];
                    i[r] -= f * i[col];
                }
            }
            var v = new double[n];
            for (int r = n - 1; r >= 0; r--) {
                double sum = i[r];
                for (int c = r + 1; c < n; c++) sum -= g[r][c] * v[c];
                v[r] = sum / g[r][r];
            }
            return v;
        }
    }

    private static Graph build(Limb limb, long time, boolean withSources) {
        var graph = new Graph();
        var installed = limb.installed();
        var pads = limb.pads();
        var joints = limb.joints();
        // Bateria: o plugue no conector dela dá o + e o −.
        if (installed.contains(Assembly.BATTERY_SLOT) && !limb.broken(Assembly.BATTERY_SLOT) && pads.contains("battery_connector")
                && pads.contains("plug_battery")) {
            graph.link("plug_battery#0", "battery+", MATE_R);
            graph.link("plug_battery#1", "battery-", MATE_R);
            if (withSources) {
                graph.sources.add(new Source(graph.node("battery+"), graph.node("battery-"), limb.batteryVolts(), BATTERY_R));
                graph.battery = true;
            }
        }
        // Plugues encaixados nos conectores da placa: cada copinho encosta na perninha de mesmo número.
        MATES.forEach((plug, connector) -> {
            if (!pads.contains(plug) || !pads.contains(connector)) return;
            for (int i = 0; i < 2; i++) graph.link(plug + "#" + i, connector + "#" + i, MATE_R);
        });
        // Placa: cada perninha soldada liga o componente à trilha dela.
        if (installed.contains(Assembly.BOARD_SLOT)) {
            BOARD_NETS.forEach((pad, nets) -> {
                if (!pads.contains(pad)) return;
                for (int i = 0; i < nets.size(); i++) {
                    String pin = pad + "#" + i;
                    graph.link(pin, "board:" + nets.get(i), joint(joints.get(pin), pin, time));
                }
            });
            if (pads.contains("chip") && !limb.broken("chip")) {
                // Dentro do chip: o negativo das duas perninhas é o mesmo, e ele consome um pouquinho da entrada.
                graph.link("chip#2", "chip#3", .01);
                graph.link("chip#0", "chip#2", CHIP_R);
                graph.chip = withSources;
            }
            graph.ripple = !(conducts(limb, time, "cap_1") && conducts(limb, time, "cap_3")
                    && conducts(limb, time, "cap_2") && conducts(limb, time, "cap_4"));
        }
        // Pontes de estanho: a perninha encosta na vizinha.
        joints.forEach((pin, quality) -> {
            if (quality != Soldering.Quality.BRIDGE) return;
            var ref = Assembly.pinRef(pin);
            var other = ref == null ? null : Assembly.bridgeTarget(pads, ref);
            if (other != null) graph.link(pin, other.id(), .01);
        });
        // Fios: cada ponta soldada encosta no copinho; a ponta que ainda está no rolo não encosta em nada.
        for (var wire : limb.wires()) {
            String a = "wire:" + wire.id() + "#0", b = "wire:" + wire.id() + "#1";
            if (!limb.broken(Overload.wire(wire))) graph.link(a, b, WIRE_R);
            graph.link(wire.a(), a, wireJoint(joints.get(wire.a()), wire.a(), wire.endA(), time));
            if (wire.cut()) graph.link(wire.b(), b, wireJoint(joints.get(wire.b()), wire.b(), wire.endB(), time));
        }
        for (var bare : shorts(limb)) graph.link(bare.node(), bare.touches(), BARE_R);
        if (installed.contains(Assembly.COIL_SLOT) && !limb.broken("coil")) graph.link("coil_tabs#0", "coil_tabs#1", COIL_R);
        return graph;
    }

    /** As duas perninhas deste componente estão encaixadas e conduzindo agora. */
    private static boolean conducts(Limb limb, long time, String pad) {
        if (!limb.pads().contains(pad) || limb.broken(pad)) return false;
        for (int i = 0; i < 2; i++) {
            if (!Double.isFinite(joint(limb.joints().get(pad + "#" + i), pad + "#" + i, time))) return false;
        }
        return true;
    }
}
