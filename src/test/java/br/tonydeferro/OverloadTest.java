package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OverloadTest {
    private static final String AREA = "hand_left";

    private static Circuit.Supply on(String red, String black, double volts, double amps) {
        return Circuit.Supply.OFF.clip(AREA, red, true).clip(AREA, black, false).set(volts, amps).power(true);
    }

    /** Quantos ticks até alguma peça queimar (e qual), ou -1 se nada queimar em `limit` ticks. */
    private static Object[] run(Circuit.Limb limb, Circuit.Supply supply, int limit) {
        var overload = new Overload();
        for (int t = 0; t < limit; t++) {
            var burnt = overload.tick(limb, Circuit.solve(limb, supply, AREA, t));
            if (!burnt.isEmpty()) return new Object[] {t, burnt.get(0)};
        }
        return new Object[] {-1, null};
    }

    private static Circuit.Limb coilOnly() {
        return new Circuit.Limb(Set.of("housing", "coil", "stabilizer", "lens"), Set.of(), Map.of(), List.of());
    }

    /** Membro inteiro e bem soldado, ligado pela bateria. */
    private static Circuit.Limb full(boolean battery) {
        var pads = new HashSet<>(Circuit.BOARD_NETS.keySet());
        pads.addAll(Set.of("battery_connector", "plug_in", "plug_out"));
        if (battery) pads.add("plug_battery");
        var joints = new HashMap<String, Soldering.Quality>();
        Circuit.BOARD_NETS.forEach((pad, nets) -> {
            for (int i = 0; i < nets.size(); i++) joints.put(pad + "#" + i, Soldering.Quality.GOOD);
        });
        var wires = new ArrayList<Wiring.Wire>();
        for (var link : Assembly.HARNESS) {
            var end = new Wiring.End(5, Wiring.Tube.OVER, 1, 0);
            wires.add(new Wiring.Wire(link.a(), link.b(), link.red(), true, (float) Wiring.SLACK, end, end));
            joints.put(link.a(), Soldering.Quality.GOOD);
            joints.put(link.b(), Soldering.Quality.GOOD);
        }
        return new Circuit.Limb(Set.of("housing", "battery", "board", "coil"), pads, joints, wires);
    }

    @Test
    void bobinaAguenta100PorCentoParaSempre() {
        assertEquals(-1, run(coilOnly(), on("coil_tabs#0", "coil_tabs#1", 12, 20), 2000)[0]);
        assertEquals(-1, run(full(true), null, 2000)[0], "em espera pela bateria nada esquenta");
    }

    @Test
    void bobinaQueimaMaisRapidoQuantoMaisTensao() {
        var at15 = run(coilOnly(), on("coil_tabs#0", "coil_tabs#1", 15, 20), 2000);
        var at30 = run(coilOnly(), on("coil_tabs#0", "coil_tabs#1", 30, 20), 2000);
        assertEquals("coil", at15[1]);
        assertEquals("coil", at30[1]);
        assertTrue((int) at15[0] > 100 && (int) at30[0] < 20, at15[0] + " / " + at30[0]);
        // Queimada, ela abre: o multímetro mostra OL e ela não acende mais.
        var burnt = new Circuit.Limb(coilOnly().installed(), Set.of(), Map.of(), List.of(), Set.of("coil"));
        assertEquals(Circuit.OPEN, Circuit.resistance(burnt, "coil_tabs#0", "coil_tabs#1", 0), 1);
        var result = Circuit.solve(burnt, on("coil_tabs#0", "coil_tabs#1", 12, 5), AREA, 0);
        assertEquals(0, Circuit.coil(burnt, result.coilVolts()).level());
    }

    @Test
    void fonteNaSaidaDaPlacaNaoEngoleACorrenteMasQueimaOChip() {
        // Garras nos terminais da bobina com a placa ligada: a bobina recebe a fonte inteira...
        var supply = on("coil_tabs#0", "coil_tabs#1", 12, 5);
        var result = Circuit.solve(full(true), supply, AREA, 0);
        assertEquals(12, result.coilVolts(), .3);
        // ...e o chip sofre com a tensão entrando pela saída.
        assertEquals("chip", run(full(true), supply, 200)[1]);
    }

    @Test
    void tensaoDemaisNaEntradaQueimaOChipEEstouraCapacitor() {
        var limb = full(false);
        var burnt = run(limb, on("plug_in#0", "plug_in#1", 22, 5), 200);
        assertEquals("chip", burnt[1]);
        var caps = run(limb, on("plug_in#0", "plug_in#1", 40, 5), 50);
        assertTrue(String.valueOf(caps[1]).startsWith("cap_") || "chip".equals(caps[1]), String.valueOf(caps[1]));
        // Com 12 V, a mesma placa trabalha sem esquentar.
        assertEquals(-1, run(limb, on("plug_in#0", "plug_in#1", 12, 5), 500)[0]);
    }

    @Test
    void correnteDemaisDerreteOFio() {
        // Garras nas duas pontas de um fio: curto de 20 A atravessando o fio.
        var burnt = run(full(false), on("plug_battery#0", "plug_in#0", 5, 20), 400);
        assertTrue(String.valueOf(burnt[1]).startsWith("wire:"), String.valueOf(burnt[1]));
        var limb = full(false);
        var wire = limb.wires().iterator().next();
        var open = new Circuit.Limb(limb.installed(), limb.pads(), limb.joints(), limb.wires(), Set.of(Overload.wire(wire)));
        assertEquals(Circuit.OPEN, Circuit.resistance(open, wire.a(), wire.b(), 0), 1);
    }

    @Test
    void calorEsfriaQuandoVoltaAoNormal() {
        var overload = new Overload();
        var limb = coilOnly();
        for (int t = 0; t < 40; t++) overload.tick(limb, Circuit.solve(limb, on("coil_tabs#0", "coil_tabs#1", 16, 20), AREA, t));
        assertTrue(overload.heat("coil") > 0);
        for (int t = 0; t < 400; t++) overload.tick(limb, Circuit.solve(limb, Circuit.Supply.OFF, AREA, t));
        assertTrue(overload.cold());
        assertFalse(Overload.where(Assembly.area(AREA), limb, "coil") == null);
    }

    /** O membro inteiro com uma ponta do fio desencapada demais (cobre aparecendo) num copinho. */
    private static Circuit.Limb bare(Circuit.Limb limb, String pin) {
        var wires = new ArrayList<Wiring.Wire>();
        for (var wire : limb.wires()) {
            if (wire.a().equals(pin)) wire = new Wiring.Wire(wire.a(), wire.b(), wire.red(), wire.cut(), wire.slack(),
                    new Wiring.End(10, Wiring.Tube.NONE, 0, 0), wire.endB());
            wires.add(wire);
        }
        return new Circuit.Limb(limb.installed(), limb.pads(), limb.joints(), wires);
    }

    @Test
    void cobreDemaisEncostaNoVizinhoEDaCurtoNaBateria() {
        var limb = bare(full(true), "plug_battery#0");
        assertEquals(1, Circuit.shorts(limb).size());
        var result = Circuit.solve(limb, null, AREA, 0);
        assertTrue(result.batteryAmps() > 100, "curto franco: " + result.batteryAmps());
        var burnt = run(limb, null, 100);
        assertTrue(burnt[1].equals(Assembly.BATTERY_SLOT) || String.valueOf(burnt[1]).startsWith("wire:"), String.valueOf(burnt[1]));
        // Bateria estufada não dá mais tensão.
        var dead = new Circuit.Limb(limb.installed(), limb.pads(), limb.joints(), limb.wires(), Set.of(Assembly.BATTERY_SLOT));
        assertEquals(0, Circuit.solve(dead, null, AREA, 0).between("plug_battery#0", "plug_battery#1"), .01);
        // Com o cobre na medida, nada de curto.
        assertTrue(Circuit.shorts(full(true)).isEmpty());
    }

    @Test
    void fiosTrocadosNaEntradaQueimamOChip() {
        var limb = full(false);
        var burnt = run(limb, on("plug_in#1", "plug_in#0", 12, 5), 200);
        assertEquals("chip", burnt[1], "+ e − invertidos");
    }

    @Test
    void soldaFriaFaiscaQuandoAbreComTensao() {
        var joints = new HashMap<>(full(true).joints());
        joints.put("plug_in#0", Soldering.Quality.COLD);
        var base = full(true);
        var limb = new Circuit.Limb(base.installed(), base.pads(), joints, base.wires());
        boolean sparked = false, quiet = false;
        for (long t = 0; t < 400; t++) {
            var arcs = Circuit.arcing(limb, Circuit.solve(limb, null, AREA, t), t);
            if (arcs.contains("plug_in#0")) sparked = true;
            else quiet = true;
        }
        assertTrue(sparked && quiet, "faísca às vezes, só quando o contato abre");
        assertTrue(Circuit.arcing(full(true), Circuit.solve(full(true), null, AREA, 0), 0).isEmpty());
    }

    @Test
    void pontaDesencapadaSemSoldaFazMauContatoEOCurtoAconteceMesmoAssim() {
        var base = bare(full(true), "plug_battery#0");
        var joints = new HashMap<>(base.joints());
        joints.remove("plug_battery#0");
        var limb = new Circuit.Limb(base.installed(), base.pads(), joints, base.wires());
        var burnt = run(limb, null, 400);
        assertTrue(burnt[1] != null, "o curto acaba estufando a bateria ou derretendo o fio");
        // Ponta com a capa (sem desencapar) e sem solda: nada encosta, nada acontece.
        var capped = new ArrayList<Wiring.Wire>();
        for (var wire : full(true).wires()) {
            if (wire.a().equals("plug_battery#0")) wire = new Wiring.Wire(wire.a(), wire.b(), wire.red(), wire.cut(), wire.slack(),
                    Wiring.End.NEW, wire.endB());
            capped.add(wire);
        }
        var safe = new Circuit.Limb(base.installed(), base.pads(), joints, capped);
        assertEquals(-1, run(safe, null, 400)[0]);
    }
}
