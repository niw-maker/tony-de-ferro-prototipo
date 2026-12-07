package br.tonydeferro;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Projetos, áreas da mesa e regras físicas da montagem das peças grandes, sem nada do Minecraft (testado com JUnit).
 *
 * <p>A mesa tem 4x3 blocos, com a armadura deitada de barriga para cima: cabeça no começo do eixo X, pés no fim.
 * Coordenadas em pixels (1/16 de bloco) a partir do canto do bloco principal da mesa, com ela virada para o norte.
 * Cada membro é uma área de montagem separada; dentro dela, as peças são descritas ao longo do membro
 * (X do cotovelo/joelho até a ponta) e Y é a altura absoluta (o tampo fica em {@link #BENCH_TOP}).
 *
 * <p>A ordem não é escrita em lugar nenhum: ela sai da geometria. Cada peça entra por uma direção (por cima ou
 * pela ponta do membro); qualquer peça no caminho a bloqueia, e ela precisa se apoiar em algo do lado oposto.
 */
final class Assembly {
    /** Altura do tampo da mesa. */
    static final double BENCH_TOP = 15;

    /** Por onde a peça entra: por cima, ou pela ponta do membro (a sola da bota, por exemplo). */
    enum Dir { UP, END }

    record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        boolean overlapsXZ(Box other) {
            return minX < other.maxX && other.minX < maxX && minZ < other.maxZ && other.minZ < maxZ;
        }

        boolean overlapsYZ(Box other) {
            return minY < other.maxY && other.minY < maxY && minZ < other.maxZ && other.minZ < maxZ;
        }

        /** Esta caixa fica no caminho de `other` quando `other` entra ou sai pela direção dada. */
        boolean blocks(Box other, Dir dir) {
            return dir == Dir.UP ? minY >= other.maxY && overlapsXZ(other) : minX >= other.maxX && overlapsYZ(other);
        }

        /** `this` encosta em `other` pelo lado oposto à direção de entrada (é onde ela se apoia). */
        boolean restsOn(Box other, Dir dir) {
            return dir == Dir.UP ? minY == other.maxY && overlapsXZ(other) : minX == other.maxX && overlapsYZ(other);
        }

        boolean contains(double x, double y, double z, double margin) {
            return x >= minX - margin && x <= maxX + margin && y >= minY - margin && y <= maxY + margin
                    && z >= minZ - margin && z <= maxZ + margin;
        }

        /**
         * Onde um raio (origem o, direção d) entra nesta caixa, em múltiplos de d; -1 se não acerta.
         * Serve para achar a peça embaixo do mouse na visão de perto.
         */
        double hit(double ox, double oy, double oz, double dx, double dy, double dz) {
            double near = Double.NEGATIVE_INFINITY, far = Double.POSITIVE_INFINITY;
            double[][] axes = {{ox, dx, minX, maxX}, {oy, dy, minY, maxY}, {oz, dz, minZ, maxZ}};
            for (var a : axes) {
                if (a[1] == 0) {
                    if (a[0] < a[2] || a[0] > a[3]) return -1;
                    continue;
                }
                double t1 = (a[2] - a[0]) / a[1], t2 = (a[3] - a[0]) / a[1];
                near = Math.max(near, Math.min(t1, t2));
                far = Math.min(far, Math.max(t1, t2));
            }
            return near <= far && far >= 0 ? Math.max(near, 0) : -1;
        }

        double distanceSq(double x, double y, double z) {
            double dx = (minX + maxX) / 2 - x, dy = (minY + maxY) / 2 - y, dz = (minZ + maxZ) / 2 - z;
            return dx * dx + dy * dy + dz * dz;
        }

        Box move(double dx, double dz) {
            return new Box(minX + dx, minY, minZ + dz, maxX + dx, maxY, maxZ + dz);
        }

        Box mirrorZ(double width) {
            return new Box(minX, minY, width - maxZ, maxX, maxY, width - minZ);
        }

        /** Gira em volta do centro do bloco principal, em quartos de volta no sentido horário visto de cima (norte → leste). */
        Box rotate(int quarterTurns) {
            var box = this;
            for (int i = 0; i < Math.floorMod(quarterTurns, 4); i++) {
                box = new Box(16 - box.maxZ, box.minY, box.minX, 16 - box.minZ, box.maxY, box.maxX);
            }
            return box;
        }
    }

    /** Gira um ponto (x, z) do mesmo jeito que {@link Box#rotate}. */
    static double[] rotate(double x, double z, int quarterTurns) {
        for (int i = 0; i < Math.floorMod(quarterTurns, 4); i++) {
            double old = x;
            x = 16 - z;
            z = old;
        }
        return new double[] {x, z};
    }

    /**
     * Uma vaga do projeto: qual item encaixa, por onde entra, a caixa usada nas regras e as caixas do desenho
     * provisório (para parecer dedos, anel, lente...). `glow` acende a peça mesmo no escuro.
     */
    record Slot(String id, String item, Dir dir, Box box, List<Box> look, int color, boolean glow) {}

    /** Um projeto de membro; `width` é a largura da área (para espelhar o lado direito). */
    record Project(String id, double width, List<Slot> slots) {
        /** A estrutura é sempre a primeira vaga: tudo depende dela, e ela sai por último. */
        Slot housing() {
            return slots.get(0);
        }

        Slot slot(String id) {
            for (var slot : slots) if (slot.id.equals(id)) return slot;
            return null;
        }

        boolean uses(String item) {
            for (var slot : slots) if (slot.item.equals(item)) return true;
            return false;
        }
    }

    /** Uma área de montagem da mesa: onde o membro fica deitado e se é o lado espelhado. */
    record Area(String id, Project project, double x, double z, boolean mirrored) {
        /** Caixa da área em coordenadas da mesa. */
        Box place(Box box) {
            return (mirrored ? box.mirrorZ(project.width) : box).move(x, z);
        }
    }

    enum Problem { OK, NEEDS_HOUSING, NOT_IN_PROJECT, FULL, COVERED, NO_SUPPORT, HOLDS_OTHERS, NEEDS_HOST, SOLDERED, NEEDS_PAD, WIRED, PLUGGED }

    /** Resultado de uma tentativa; `other` é a peça que atrapalha, quando há uma. */
    record Check(Problem problem, Area area, Slot slot, Slot other) {
        boolean ok() {
            return problem == Problem.OK;
        }
    }

    /** Uma vaga numa área específica da mesa. */
    record Spot(Area area, Slot slot) {
        Box box() {
            return area.place(slot.box);
        }
    }

    private static final String MOD = "tonydeferro:";
    private static final int TITANIUM = 0x8E959E, STEEL = 0x969EA8, STEEL_LIGHT = 0xCDD4DC, RED = 0xA82424,
            GOLD = 0xD6AA3C, COPPER = 0xC46E3C, BATTERY = 0x2A2E3A, BOARD = 0x287A3C, FAN = 0x3A3A40,
            CLAMP = 0x5E646E, LENS = 0x8EE6FF;

    /** Altura do eixo do braço e da perna na mesa: o centro das presilhas, onde fica o centro da bobina e da lente. */
    static final double LIMB_AXIS = 19;
    /** Espessura do metal das presilhas (pixels da mesa). */
    static final double RING_WALL = .8;

    /**
     * Manopla, montada no formato do corpo: uma fila de presilhas de metal onde o antebraço encaixa (o eixo delas fica na
     * altura {@link #LIMB_AXIS}), os componentes de funcionamento por cima e, na ponta (a mão), a bobina e o repulsor.
     * Vestida, ela vai para o braço do jeito que está na mesa.
     */
    static final Project GAUNTLET = new Project("gauntlet", 10, List.of(
            new Slot("housing", MOD + "hand_repulsor_housing", Dir.UP, box(0, 15, 1, 15, 24, 9), bracer(0, 15, 1, 9), TITANIUM, false),
            up("battery", "battery_cell", box(2, 24, 3, 8, 26, 7), BATTERY),
            up("board", "control_board", box(9, 24, 3, 15, 25, 7), BOARD),
            new Slot("heat_sink", MOD + "heat_sink", Dir.UP, box(2, 26, 3, 8, 27, 7),
                    List.of(box(2, 26, 3, 8, 26.4, 7), box(2.5, 26.4, 3, 3.5, 27, 7), box(4.5, 26.4, 3, 5.5, 27, 7),
                            box(6.5, 26.4, 3, 7.5, 27, 7)), STEEL_LIGHT, false),
            up("fan", "cooling_fan", box(3, 27, 3.5, 7, 28, 6.5), FAN),
            up("clamp_left", "mounting_clamp", box(5, 15, 0, 11, 26, 1), CLAMP),
            up("clamp_right", "mounting_clamp", box(5, 15, 9, 11, 26, 10), CLAMP),
            new Slot("forearm_plate", MOD + "forearm_plate", Dir.UP, box(0, 28, 1.5, 15, 29, 8.5),
                    List.of(box(0, 28, 1.5, 15, 29, 8.5), box(1, 29, 3.5, 14, 29.5, 6.5)), RED, false),
            new Slot("coil", MOD + "repulsor_coil", Dir.END, box(15, 16, 3, 17, 22, 7), List.of(box(15, 16, 3, 17, 22, 7)), COPPER, false),
            new Slot("stabilizer", MOD + "stabilizer", Dir.END, box(17, 15.5, 2.5, 18, 22.5, 7.5),
                    List.of(box(17, 15.5, 2.5, 18, 16.5, 7.5), box(17, 21.5, 2.5, 18, 22.5, 7.5),
                            box(17, 16.5, 2.5, 18, 21.5, 3.5), box(17, 16.5, 6.5, 18, 21.5, 7.5)), STEEL, false),
            new Slot("lens", MOD + "emitter_lens", Dir.END, box(18, 16.5, 3.5, 19, 21.5, 6.5),
                    List.of(box(18, 17, 3.5, 19, 21, 6.5), box(18, 16.5, 4, 19, 21.5, 6)), LENS, true)));

    /**
     * Bota, montada do mesmo jeito: presilhas onde a canela encaixa, componentes por cima (a frente da canela) e, na ponta
     * (a sola), a bobina e o repulsor.
     */
    static final Project BOOT = new Project("boot", 8, List.of(
            new Slot("housing", MOD + "foot_repulsor_housing", Dir.UP, box(0, 15, .5, 18, 24, 7.5), bracer(0, 18, .5, 7.5), TITANIUM, false),
            up("battery", "battery_cell", box(2, 24, 2, 9, 26, 6), BATTERY),
            up("board", "control_board", box(10, 24, 2, 17, 25, 6), BOARD),
            new Slot("heat_sink", MOD + "heat_sink", Dir.UP, box(2, 26, 2, 9, 27, 6),
                    List.of(box(2, 26, 2, 9, 26.4, 6), box(2.5, 26.4, 2, 3.5, 27, 6), box(5, 26.4, 2, 6, 27, 6),
                            box(7.5, 26.4, 2, 8.5, 27, 6)), STEEL_LIGHT, false),
            up("fan", "cooling_fan", box(3, 27, 2.5, 8, 28, 5.5), FAN),
            up("clamp_left", "mounting_clamp", box(5, 15, 0, 13, 26, .5), CLAMP),
            up("clamp_right", "mounting_clamp", box(5, 15, 7.5, 13, 26, 8), CLAMP),
            new Slot("shin_plate", MOD + "shin_plate", Dir.UP, box(0, 28, 0.5, 18, 29, 7.5),
                    List.of(box(0, 28, 0.5, 18, 29, 7.5), box(1, 29, 2.5, 17, 29.5, 5.5)), RED, false),
            new Slot("coil", MOD + "repulsor_coil", Dir.END, box(18, 16, 2, 20, 22, 6), List.of(box(18, 16, 2, 20, 22, 6)), COPPER, false),
            new Slot("stabilizer", MOD + "stabilizer", Dir.END, box(20, 15.5, 1.5, 21, 22.5, 6.5),
                    List.of(box(20, 15.5, 1.5, 21, 16.5, 6.5), box(20, 21.5, 1.5, 21, 22.5, 6.5),
                            box(20, 16.5, 1.5, 21, 21.5, 2.5), box(20, 16.5, 5.5, 21, 21.5, 6.5)), STEEL, false),
            new Slot("lens", MOD + "emitter_lens", Dir.END, box(21, 16.5, 2.5, 22, 21.5, 5.5),
                    List.of(box(21, 17, 2.5, 22, 21, 5.5), box(21, 16.5, 3, 22, 21.5, 5)), LENS, true)));

    /**
     * As presilhas (de x1 a x2, largura z1 a z2): cinco anéis quadrados de metal em volta do eixo, do tampo (15) até 23,
     * ligados por uma lâmina em cima (23 a 24), onde os componentes se apoiam.
     */
    private static List<Box> bracer(double x1, double x2, double z1, double z2) {
        var looks = new java.util.ArrayList<Box>();
        double w = 2.2, step = (x2 - x1 - w) / 4, t = RING_WALL;
        for (int n = 0; n < 5; n++) {
            double a = x1 + n * step, b = a + w;
            looks.add(box(a, 15, z1, b, 15 + t, z2));
            looks.add(box(a, 23 - t, z1, b, 23, z2));
            looks.add(box(a, 15 + t, z1, b, 23 - t, z1 + t));
            looks.add(box(a, 15 + t, z2 - t, b, 23 - t, z2));
        }
        double mid = (z1 + z2) / 2;
        looks.add(box(x1, 23, mid - 2, x2, 24, mid + 2));
        return looks;
    }

    /** As quatro áreas do protótipo, no lugar dos membros da armadura deitada (cabeça e tronco ficam para depois). */
    static final List<Area> AREAS = List.of(
            new Area("hand_left", GAUNTLET, 11, 3, false),
            new Area("hand_right", GAUNTLET, 11, 35, true),
            new Area("foot_left", BOOT, 33, 16, false),
            new Area("foot_right", BOOT, 33, 24, true));

    // ---------------------------------------------------------------- encaixes de componentes (placa e bateria)

    /** Id da vaga da placa de controle nos projetos (é nela que os componentes encaixam). */
    static final String BOARD_SLOT = "board";
    /** Id da vaga da bateria: o conector dela encaixa na ponta virada para a placa. */
    static final String BATTERY_SLOT = "battery";
    /** Id da vaga da bobina: ela já vem com uma régua de terminais para os fios. */
    static final String COIL_SLOT = "coil";
    /** Tamanho (pixels) do desenho de cada peça com encaixes; a peça de cada membro centraliza esse desenho. */
    private static final double PAD_W = 6, PAD_D = 4;

    /**
     * Um encaixe de componente numa peça montada (`host`: a placa, a bateria ou a bobina). Na placa, a caixa é relativa
     * ao canto da placa (X ao longo do membro, Z na largura, Y acima da face de cima); na bateria, à ponta dela virada
     * para a placa (X para fora da ponta, Y a partir de baixo da bateria); na bobina, ao canto dos terminais.
     * `needs`: outro encaixe que precisa estar ocupado antes (o plugue entra no conector). Sem `item`, o encaixe já
     * vem com a peça (os terminais da bobina).
     */
    record Pad(String id, String item, String host, Box box, List<Box> look, int color, List<Pin> pins, String needs) {
        boolean builtIn() {
            return item == null;
        }

        /** Os copinhos deste encaixe recebem fios (plugues e terminais da bobina). */
        boolean terminal() {
            return needs != null || builtIn();
        }
    }

    /** Uma perninha de componente que leva solda: o ponto (nas coordenadas da peça `host`) de onde a solda cresce. */
    record Pin(double x, double y, double z) {}

    /** Uma perninha de um componente específico; o id é o que fica salvo na mesa. */
    record PinRef(Pad pad, int index) {
        String id() {
            return pad.id + "#" + index;
        }

        Pin pin() {
            return pad.pins.get(index);
        }
    }

    private static final int CHIP = 0x1C1C20, CAPACITOR = 0x2F6FC0, CONNECTOR = 0xE8E8E8, PLUS = 0xC82828, MINUS = 0x1A1A1A,
            PLUG = 0x26262A, TERMINALS = 0x34343A;
    /** Cor das ilhas e trilhas douradas da placa. */
    static final int PAD_GOLD = 0xD9B44A;
    static final String PLUG_ITEM = MOD + "wire_plug";

    static final List<Pad> PADS = List.of(
            new Pad("chip", MOD + "controller_chip", BOARD_SLOT, box(2.2, 0, 1.2, 3.8, .45, 2.8),
                    List.of(box(2.2, 0, 1.2, 3.8, .45, 2.8), box(2.0, 0, 1.4, 2.2, .2, 2.6), box(3.8, 0, 1.4, 4.0, .2, 2.6)), CHIP,
                    List.of(new Pin(1.95, 0, 1.7), new Pin(1.95, 0, 2.3), new Pin(4.05, 0, 1.7), new Pin(4.05, 0, 2.3)), null),
            capacitor("cap_1", .4, .4), capacitor("cap_2", .4, 2.8), capacitor("cap_3", 4.8, .4), capacitor("cap_4", 4.8, 2.8),
            // A boca dos conectores da placa fica virada para a borda: o plugue entra por fora.
            new Pad("connector_1", MOD + "connector", BOARD_SLOT, box(2.2, 0, .1, 3.8, .5, .8),
                    List.of(box(2.2, 0, .1, 3.8, .5, .8), box(2.5, .5, .3, 3.5, .55, .6)), CONNECTOR,
                    List.of(new Pin(2.6, 0, 1.0), new Pin(3.4, 0, 1.0)), null),
            new Pad("connector_2", MOD + "connector", BOARD_SLOT, box(2.2, 0, 3.2, 3.8, .5, 3.9),
                    List.of(box(2.2, 0, 3.2, 3.8, .5, 3.9), box(2.5, .5, 3.4, 3.5, .55, 3.7)), CONNECTOR,
                    List.of(new Pin(2.6, 0, 3.0), new Pin(3.4, 0, 3.0)), null),
            // Conector de controle: na borda da placa, com a boca para fora; é onde entra o cabo do painel de testes.
            new Pad("connector_3", MOD + "connector", BOARD_SLOT, box(5.5, 0, 1.4, 6.0, .5, 2.6),
                    List.of(box(5.5, 0, 1.4, 6.0, .5, 2.6), box(5.55, .5, 1.6, 5.95, .55, 2.4)), CONNECTOR,
                    List.of(new Pin(5.2, 0, 1.75), new Pin(5.2, 0, 2.25)), null),
            // Conector da bateria: sai da ponta dela, com a boca virada para a placa. Já vem ligado à bateria, então
            // não tem copinhos: os terminais + e − ficam no plugue que entra na boca dele.
            new Pad("battery_connector", MOD + "connector", BATTERY_SLOT, box(0, .3, 1.1, .45, 1.7, 2.9),
                    List.of(box(0, .3, 1.1, .45, 1.7, 2.9), box(.45, .6, 1.4, .5, 1.4, 2.6)), CONNECTOR, List.of(), null),
            // Plugues dos fios: entram na boca de cada conector e têm dois copinhos de solda em cima (0 = +, 1 = −).
            plug("plug_battery", BATTERY_SLOT, "battery_connector", box(.5, .45, 1.2, .95, 1.55, 2.8),
                    List.of(new Pin(.72, 1.55, 1.55), new Pin(.72, 1.55, 2.45))),
            plug("plug_in", BOARD_SLOT, "connector_1", box(2.3, .05, -.55, 3.7, .45, .1),
                    List.of(new Pin(2.6, .45, -.22), new Pin(3.4, .45, -.22))),
            plug("plug_out", BOARD_SLOT, "connector_2", box(2.3, .05, 3.9, 3.7, .45, 4.55),
                    List.of(new Pin(2.6, .45, 4.22), new Pin(3.4, .45, 4.22))),
            // Régua de terminais da bobina: já vem com ela, na face livre (virada para a placa, ou em cima na bota).
            // A régua fica um pouco afastada, presa por uma ponte, para o anel do estabilizador não tapar os copinhos.
            new Pad("coil_tabs", null, COIL_SLOT, box(-1.5, 1.0, 1.1, -.55, 1.4, 2.9),
                    List.of(box(-1.5, 1.0, 1.1, -.55, 1.4, 2.9), box(-.55, 1.05, 1.6, 0, 1.3, 2.4), box(-1.5, .7, 1.8, -.7, 1.0, 2.2)),
                    TERMINALS, List.of(new Pin(-1.05, 1.4, 1.5), new Pin(-1.05, 1.4, 2.5)), null));

    private static Pad plug(String id, String host, String needs, Box body, List<Pin> pins) {
        // Corpo de náilon preto com uma trava em cima, do lado da boca do conector.
        var latch = new Box(body.minX + .1, body.maxY, body.minZ + .1, body.maxX - .1, body.maxY + .05, body.minZ + .25);
        return new Pad(id, PLUG_ITEM, host, body, List.of(body, latch), PLUG, pins, needs);
    }

    /** Uma ligação do projeto: de qual copinho para qual, e a cor do fio (o holograma mostra onde vão). */
    record Link(String a, String b, boolean red) {}

    /** O chicote do protótipo: bateria → entrada da placa, e saída da placa → bobina; vermelho no +, preto no −. */
    static final List<Link> HARNESS = List.of(
            new Link("plug_battery#0", "plug_in#0", true), new Link("plug_battery#1", "plug_in#1", false),
            new Link("plug_out#0", "coil_tabs#0", true), new Link("plug_out#1", "coil_tabs#1", false));

    /** O encaixe está ocupado (ou já vem com a peça)? */
    static boolean present(Collection<String> pads, Pad pad) {
        return pad.builtIn() || pads.contains(pad.id);
    }

    /** Marcas fixas desenhadas em cada peça com encaixes: trilhas da placa e os terminais + e − da bateria. */
    record Mark(Box box, int color) {}

    static final List<Mark> BOARD_MARKS = List.of(
            gold(1.2, .7, 2.2, .9), gold(1.2, 3.1, 2.2, 3.3), gold(3.8, .7, 4.8, .9),
            gold(3.8, 3.1, 4.8, 3.3), gold(2.9, .8, 3.1, 1.2), gold(2.9, 2.8, 3.1, 3.2));
    static final List<Mark> BATTERY_MARKS = List.of(
            new Mark(box(0, .6, 1.4, .15, 1.4, 1.9), PLUS), new Mark(box(0, .6, 2.1, .15, 1.4, 2.6), MINUS));

    static List<Mark> marks(String host) {
        return host.equals(BOARD_SLOT) ? BOARD_MARKS : host.equals(BATTERY_SLOT) ? BATTERY_MARKS : List.of();
    }

    /** As peças que recebem componentes, na ordem em que são desenhadas. */
    static final List<String> HOSTS = List.of(BOARD_SLOT, BATTERY_SLOT, COIL_SLOT);

    private static Mark gold(double x1, double z1, double x2, double z2) {
        return new Mark(box(x1, 0, z1, x2, .03, z2), PAD_GOLD);
    }

    private static Pad capacitor(String id, double x, double z) {
        var body = box(x, 0, z, x + .8, 1.0, z + .8);
        // As duas perninhas saem para os lados do corpo e encostam na placa.
        return new Pad(id, MOD + "capacitor", BOARD_SLOT, body, List.of(body, box(x + .15, 1.0, z + .15, x + .65, 1.06, z + .65)), CAPACITOR,
                List.of(new Pin(x - .2, 0, z + .4), new Pin(x + 1.0, 0, z + .4)), null);
    }

    static Pad pad(String id) {
        for (var pad : PADS) if (pad.id.equals(id)) return pad;
        return null;
    }

    static boolean isComponent(String item) {
        for (var pad : PADS) if (item.equals(pad.item)) return true;
        return false;
    }

    /** Leva uma caixa do desenho da peça `host` para as coordenadas do projeto (antes de ir para a área da mesa). */
    private static Box onHost(Project project, String host, Box box) {
        var b = project.slot(host).box;
        double dz = b.minZ + (b.maxZ - b.minZ - PAD_D) / 2;
        if (host.equals(BOARD_SLOT)) {
            double dx = b.minX + (b.maxX - b.minX - PAD_W) / 2;
            return new Box(box.minX + dx, box.minY + b.maxY, box.minZ + dz, box.maxX + dx, box.maxY + b.maxY, box.maxZ + dz);
        }
        if (host.equals(COIL_SLOT)) {
            // Na manopla, os terminais saem da face da bobina virada para a placa; na bota (bobina entra pela sola,
            // encostada no casco), ficam em cima dela.
            boolean top = project.slot(host).dir == Dir.END;
            double ox = top ? b.minX + 1.6 : b.minX, oy = top ? b.maxY - 1.0 : b.minY;
            return new Box(box.minX + ox, box.minY + oy, box.minZ + dz, box.maxX + ox, box.maxY + oy, box.maxZ + dz);
        }
        return new Box(box.minX + b.maxX, box.minY + b.minY, box.minZ + dz, box.maxX + b.maxX, box.maxY + b.minY, box.maxZ + dz);
    }

    /** Leva uma caixa do desenho da peça `host` para as coordenadas da mesa, no lugar dela neste membro. */
    static Box onHost(Area area, String host, Box box) {
        return area.place(onHost(area.project, host, box));
    }

    /** A peça `host` deste membro está montada e sem nada por cima dos encaixes dela (dá para mexer)? */
    static Check hostAccess(Area area, Collection<String> installed, String host) {
        var slot = area.project.slot(host);
        if (!installed.contains(host)) return new Check(Problem.NEEDS_HOST, area, slot, null);
        for (var other : area.project.slots) {
            if (!installed.contains(other.id) || other == slot) continue;
            for (var pad : PADS) {
                if (pad.host.equals(host) && other.box.blocks(onHost(area.project, host, pad.box), Dir.UP)) {
                    return new Check(Problem.COVERED, area, slot, other);
                }
            }
        }
        return new Check(Problem.OK, area, slot, null);
    }

    /**
     * Com este componente na mão, por que não há encaixe à vista? OK se alguma peça que o recebe está acessível;
     * senão, o motivo da primeira (sem a peça, ou com algo por cima).
     */
    static Check accessFor(Area area, Collection<String> installed, String item) {
        return accessFor(area, installed, Set.of(), item);
    }

    /** Como {@link #accessFor(Area, Collection, String)}, sabendo os componentes já encaixados (o plugue precisa do conector). */
    static Check accessFor(Area area, Collection<String> installed, Collection<String> pads, String item) {
        Check first = null;
        for (var pad : PADS) {
            if (!item.equals(pad.item)) continue;
            var check = hostAccess(area, installed, pad.host);
            if (check.ok() && pad.needs != null && !pads.contains(pad.needs)) check = new Check(Problem.NEEDS_PAD, area, null, null);
            if (check.ok()) return check;
            if (first == null || first.problem() == Problem.NEEDS_PAD) first = check;
        }
        return first == null ? new Check(Problem.NOT_IN_PROJECT, area, null, null) : first;
    }

    static Check canPlacePad(Area area, Collection<String> installed, Collection<String> pads, Pad pad) {
        if (pad.builtIn()) return new Check(Problem.NOT_IN_PROJECT, area, null, null);
        if (pads.contains(pad.id)) return new Check(Problem.FULL, area, null, null);
        if (pad.needs != null && !pads.contains(pad.needs)) return new Check(Problem.NEEDS_PAD, area, null, null);
        return hostAccess(area, installed, pad.host);
    }

    static Check canRemovePad(Area area, Collection<String> installed, Collection<String> pads, Pad pad) {
        return canRemovePad(area, installed, pads, Set.of(), Set.of(), pad);
    }

    static Check canRemovePad(Area area, Collection<String> installed, Collection<String> pads, Collection<String> soldered, Pad pad) {
        return canRemovePad(area, installed, pads, soldered, Set.of(), pad);
    }

    /**
     * Pode tirar o componente? Além do acesso, nenhuma perninha dele pode estar soldada (`soldered`: ids das perninhas
     * com estanho) nem ter fio (`wired`: ids dos copinhos com a ponta de um fio), e nenhum plugue pode estar nele.
     */
    static Check canRemovePad(Area area, Collection<String> installed, Collection<String> pads, Collection<String> soldered,
                              Collection<String> wired, Pad pad) {
        if (pad.builtIn() || !pads.contains(pad.id)) return new Check(Problem.NOT_IN_PROJECT, area, null, null);
        for (int i = 0; i < pad.pins.size(); i++) {
            if (soldered.contains(new PinRef(pad, i).id())) return new Check(Problem.SOLDERED, area, null, null);
        }
        for (int i = 0; i < pad.pins.size(); i++) {
            if (wired.contains(new PinRef(pad, i).id())) return new Check(Problem.WIRED, area, null, null);
        }
        for (var other : PADS) {
            if (pad.id.equals(other.needs) && pads.contains(other.id)) return new Check(Problem.PLUGGED, area, null, null);
        }
        return hostAccess(area, installed, pad.host);
    }

    // ---------------------------------------------------------------- perninhas e solda

    /** Raio (pixels) em volta da perninha que conta como mirar nela; e altura da área de mira. */
    private static final double PIN_REACH = .3, PIN_HEIGHT = .6;
    /** Perninhas mais perto que isso (pixels) podem ser ligadas por excesso de estanho. */
    static final double BRIDGE_DISTANCE = 1.0;

    static PinRef pinRef(String id) {
        int cut = id.indexOf('#');
        if (cut < 0) return null;
        var pad = pad(id.substring(0, cut));
        try {
            int index = Integer.parseInt(id.substring(cut + 1));
            return pad == null || index < 0 || index >= pad.pins.size() ? null : new PinRef(pad, index);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Caixa em volta da perninha (coordenadas da mesa), da base até `height` pixels acima, com meia largura `half`. */
    static Box pinBox(Area area, PinRef ref, double half, double height) {
        var p = ref.pin();
        return onHost(area, ref.pad.host, new Box(p.x - half, p.y, p.z - half, p.x + half, p.y + height, p.z + half));
    }

    /** O centro da base da perninha em coordenadas da mesa. */
    static double[] pinCenter(Area area, PinRef ref) {
        var b = pinBox(area, ref, 0, 0);
        return new double[] {b.minX(), b.minY(), b.minZ()};
    }

    /** A perninha de componente encaixado que o raio acerta primeiro (sem nada na frente), ou null. */
    static PinRef pinHit(Area area, Collection<String> installed, Collection<String> pads,
                         double ox, double oy, double oz, double dx, double dy, double dz) {
        PinRef best = null;
        double bestT = Double.MAX_VALUE;
        for (var pad : PADS) {
            if (!present(pads, pad) || !installed.contains(pad.host)) continue;
            for (int i = 0; i < pad.pins.size(); i++) {
                var ref = new PinRef(pad, i);
                double t = pinBox(area, ref, PIN_REACH, PIN_HEIGHT).hit(ox, oy, oz, dx, dy, dz);
                if (t >= 0 && t < bestT) {
                    bestT = t;
                    best = ref;
                }
            }
        }
        if (best != null && nearestHit(area, installed, ox, oy, oz, dx, dy, dz) < bestT - 1e-6) return null;
        return best;
    }

    /** A perninha mais perto desta, na mesma peça e de um componente encaixado, se estiver perto o bastante para o estanho escorrer. */
    static PinRef bridgeTarget(Collection<String> pads, PinRef ref) {
        PinRef best = null;
        double bestDistance = BRIDGE_DISTANCE;
        var p = ref.pin();
        for (var pad : PADS) {
            if (!present(pads, pad) || !pad.host.equals(ref.pad.host)) continue;
            for (int i = 0; i < pad.pins.size(); i++) {
                if (pad == ref.pad && i == ref.index) continue;
                var q = pad.pins.get(i);
                double d = Math.hypot(q.x - p.x, q.z - p.z);
                if (q.y == p.y && d < bestDistance) {
                    bestDistance = d;
                    best = new PinRef(pad, i);
                }
            }
        }
        return best;
    }

    /** Esta peça tem componentes encaixados (e por isso não pode sair do membro)? */
    static boolean hasPads(Slot host, Collection<String> pads) {
        for (var pad : PADS) if (pad.host.equals(host.id) && !pad.builtIn() && pads.contains(pad.id)) return true;
        return false;
    }

    /**
     * O encaixe que um raio (coordenadas da mesa) acerta primeiro: com `item`, só os livres que aceitam esse item
     * (para encaixar); sem item, só os ocupados (para tirar).
     */
    static Pad padHit(Area area, Collection<String> installed, Collection<String> pads, String item,
                      double ox, double oy, double oz, double dx, double dy, double dz) {
        Pad best = null;
        double bestT = Double.MAX_VALUE;
        for (var pad : PADS) {
            if (!installed.contains(pad.host) || pad.builtIn()) continue;
            boolean taken = pads.contains(pad.id);
            if (item == null ? !taken : taken || !item.equals(pad.item)) continue;
            // O plugue só aparece onde o conector dele já está.
            if (!taken && pad.needs != null && !pads.contains(pad.needs)) continue;
            // Encaixe livre: a área de acerto é um pouco mais alta, para ser fácil de mirar.
            var box = taken ? pad.box : new Box(pad.box.minX, pad.box.minY, pad.box.minZ, pad.box.maxX,
                    Math.max(pad.box.maxY, pad.box.minY + .6), pad.box.maxZ);
            double t = onHost(area, pad.host, box).hit(ox, oy, oz, dx, dy, dz);
            if (t >= 0 && t < bestT) {
                bestT = t;
                best = pad;
            }
        }
        // Uma peça na frente (a placa do antebraço, por exemplo) esconde os encaixes: não dá para mirar através dela.
        if (best != null && nearestHit(area, installed, ox, oy, oz, dx, dy, dz) < bestT - 1e-6) return null;
        return best;
    }

    private Assembly() {}

    private static Box box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new Box(x1, y1, z1, x2, y2, z2);
    }

    private static Slot up(String id, String item, Box box, int color) {
        return new Slot(id, MOD + item, Dir.UP, box, List.of(box), color, false);
    }

    /** Moldura retangular de espessura `t` (o anel do estabilizador), vista de cima. */
    private static List<Box> ring(double x1, double y1, double z1, double x2, double y2, double z2, double t) {
        return List.of(box(x1, y1, z1, x2, y2, z1 + t), box(x1, y1, z2 - t, x2, y2, z2),
                box(x1, y1, z1 + t, x1 + t, y2, z2 - t), box(x2 - t, y1, z1 + t, x2, y2, z2 - t));
    }

    static Area area(String id) {
        for (var area : AREAS) if (area.id.equals(id)) return area;
        return null;
    }

    static boolean isPart(String item) {
        for (var area : AREAS) if (area.project.uses(item)) return true;
        return false;
    }

    /** Pode colocar esta vaga agora (só as peças da mesma área contam)? */
    static Check canInstall(Area area, Collection<String> installed, Slot slot) {
        var project = area.project;
        if (installed.contains(slot.id)) return new Check(Problem.FULL, area, slot, null);
        if (slot != project.housing() && !installed.contains(project.housing().id)) {
            return new Check(Problem.NEEDS_HOUSING, area, slot, null);
        }
        boolean supported = slot.dir == Dir.UP && slot.box.minY <= BENCH_TOP;
        for (var other : project.slots) {
            if (!installed.contains(other.id)) continue;
            if (other.box.blocks(slot.box, slot.dir)) return new Check(Problem.COVERED, area, slot, other);
            if (slot.box.restsOn(other.box, slot.dir)) supported = true;
        }
        return new Check(supported ? Problem.OK : Problem.NO_SUPPORT, area, slot, null);
    }

    /**
     * Pode tirar esta vaga agora? Nada pode estar no caminho de saída, nenhuma peça pode depender só dela
     * para se apoiar, e a estrutura sai por último.
     */
    static Check canRemove(Area area, Collection<String> installed, Slot slot) {
        for (var other : area.project.slots) {
            if (other == slot || !installed.contains(other.id)) continue;
            if (other.box.blocks(slot.box, slot.dir)) return new Check(Problem.COVERED, area, slot, other);
            if (slot == area.project.housing()) return new Check(Problem.HOLDS_OTHERS, area, slot, other);
            if (other.box.restsOn(slot.box, other.dir) && !supportedWithout(area, installed, other, slot)) {
                return new Check(Problem.HOLDS_OTHERS, area, slot, other);
            }
        }
        return new Check(Problem.OK, area, slot, null);
    }

    /** A peça continua apoiada (no tampo ou em outra peça) sem `removed`? */
    private static boolean supportedWithout(Area area, Collection<String> installed, Slot slot, Slot removed) {
        if (slot.dir == Dir.UP && slot.box.minY <= BENCH_TOP) return true;
        for (var other : area.project.slots) {
            if (other != removed && other != slot && installed.contains(other.id) && slot.box.restsOn(other.box, slot.dir)) return true;
        }
        return false;
    }

    private static Collection<String> of(Map<String, ? extends Collection<String>> installed, Area area) {
        var ids = installed.get(area.id);
        return ids == null ? Set.of() : ids;
    }

    /**
     * Onde este item entra, perto do ponto clicado (coordenadas da mesa). Entre as vagas livres do item,
     * fica com a mais perto do clique que a física permite; se nenhuma permite, devolve o motivo da mais
     * perto, para o aviso ao jogador.
     */
    static Check place(Map<String, ? extends Collection<String>> installed, String item, double x, double y, double z) {
        Check best = null, bestRefused = null;
        double bestDistance = Double.MAX_VALUE, refusedDistance = Double.MAX_VALUE;
        boolean used = false;
        for (var area : AREAS) {
            var ids = of(installed, area);
            for (var slot : area.project.slots) {
                if (!slot.item.equals(item)) continue;
                used = true;
                if (ids.contains(slot.id)) continue;
                var check = canInstall(area, ids, slot);
                double distance = area.place(slot.box).distanceSq(x, y, z);
                if (check.ok() && distance < bestDistance) {
                    best = check;
                    bestDistance = distance;
                } else if (!check.ok() && distance < refusedDistance) {
                    bestRefused = check;
                    refusedDistance = distance;
                }
            }
        }
        if (best != null) return best;
        if (bestRefused != null) return bestRefused;
        return new Check(used ? Problem.FULL : Problem.NOT_IN_PROJECT, null, null, null);
    }

    /** A peça montada desta área que um raio (coordenadas da mesa) acerta primeiro, ou null. */
    static Slot firstHit(Area area, Collection<String> installed, double ox, double oy, double oz, double dx, double dy, double dz) {
        Slot best = null;
        double bestT = Double.MAX_VALUE;
        for (var slot : area.project.slots) {
            if (!installed.contains(slot.id)) continue;
            for (var look : slot.look) {
                double t = area.place(look).hit(ox, oy, oz, dx, dy, dz);
                if (t >= 0 && t < bestT) {
                    bestT = t;
                    best = slot;
                }
            }
        }
        return best;
    }

    /** Distância (em múltiplos do raio) até a primeira peça montada desta área que o raio acerta; infinito se nenhuma. */
    static double nearestHit(Area area, Collection<String> installed, double ox, double oy, double oz, double dx, double dy, double dz) {
        double best = Double.POSITIVE_INFINITY;
        for (var slot : area.project.slots) {
            if (!installed.contains(slot.id)) continue;
            for (var look : slot.look) {
                double t = area.place(look).hit(ox, oy, oz, dx, dy, dz);
                if (t >= 0) best = Math.min(best, t);
            }
        }
        return best;
    }

    /** O centro do membro inteiro (onde a câmera da visão de perto mira), em coordenadas da mesa. */
    static double[] center(Area area) {
        double x1 = Double.MAX_VALUE, y1 = Double.MAX_VALUE, z1 = Double.MAX_VALUE;
        double x2 = -Double.MAX_VALUE, y2 = -Double.MAX_VALUE, z2 = -Double.MAX_VALUE;
        for (var slot : area.project.slots) {
            var box = area.place(slot.box());
            x1 = Math.min(x1, box.minX());
            y1 = Math.min(y1, box.minY());
            z1 = Math.min(z1, box.minZ());
            x2 = Math.max(x2, box.maxX());
            y2 = Math.max(y2, box.maxY());
            z2 = Math.max(z2, box.maxZ());
        }
        return new double[] {(x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2};
    }

    /** A peça montada no ponto clicado (coordenadas da mesa); na dúvida, a mais de fora. */
    static Spot installedAt(Map<String, ? extends Collection<String>> installed, double x, double y, double z) {
        Spot best = null;
        for (var area : AREAS) {
            var ids = of(installed, area);
            for (var slot : area.project.slots) {
                if (!ids.contains(slot.id) || !area.place(slot.box).contains(x, y, z, .05)) continue;
                if (best == null || slot.box.minY > best.slot.box.minY || slot.box.minX > best.slot.box.minX) best = new Spot(area, slot);
            }
        }
        return best;
    }

    /**
     * Vagas livres onde o holograma mostra que este item entra, sem revelar a ordem. As estruturas aparecem
     * nas áreas vazias; as outras peças, só nas áreas que já têm estrutura.
     */
    static List<Spot> holograms(Map<String, ? extends Collection<String>> installed, String item) {
        var result = new ArrayList<Spot>();
        for (var area : AREAS) {
            var ids = of(installed, area);
            boolean started = ids.contains(area.project.housing().id);
            for (var slot : area.project.slots) {
                if (!slot.item.equals(item) || ids.contains(slot.id)) continue;
                if (started || slot == area.project.housing()) result.add(new Spot(area, slot));
            }
        }
        return result;
    }
}
