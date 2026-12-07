package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CircuitTest {
    private static final String AREA = "hand_left";
    private static final Soldering.Quality GOOD = Soldering.Quality.GOOD;

    /** Um membro inteiro bem montado: placa completa, chicote cortado, desencapado e bem soldado. */
    private static Circuit.Limb good(String... extraInstalled) {
        var installed = new HashSet<>(Set.of("housing", "battery", "board", "coil"));
        installed.addAll(List.of(extraInstalled));
        var pads = new HashSet<>(Circuit.BOARD_NETS.keySet());
        pads.addAll(Set.of("battery_connector", "plug_battery", "plug_in", "plug_out"));
        var joints = new HashMap<String, Soldering.Quality>();
        Circuit.BOARD_NETS.forEach((pad, nets) -> {
            for (int i = 0; i < nets.size(); i++) joints.put(pad + "#" + i, GOOD);
        });
        var wires = new ArrayList<Wiring.Wire>();
        for (var link : Assembly.HARNESS) {
            var end = new Wiring.End(5, Wiring.Tube.OVER, 1, 0);
            wires.add(new Wiring.Wire(link.a(), link.b(), link.red(), true, (float) Wiring.SLACK, end, end));
            joints.put(link.a(), GOOD);
            joints.put(link.b(), GOOD);
        }
        return new Circuit.Limb(installed, pads, joints, wires);
    }

    private static Circuit.Limb with(Circuit.Limb limb, String pin, Soldering.Quality quality) {
        var joints = new HashMap<>(limb.joints());
        if (quality == null) joints.remove(pin);
        else joints.put(pin, quality);
        return new Circuit.Limb(limb.installed(), limb.pads(), joints, limb.wires());
    }

    private static Circuit.Result solve(Circuit.Limb limb, Circuit.Supply supply, long time) {
        return Circuit.solve(limb, supply, AREA, time);
    }

    @Test
    void bateriaLigadaPelaPlacaDeixaABobinaEmEspera() {
        var result = solve(good(), null, 0);
        assertEquals(12, result.between("plug_battery#0", "plug_battery#1"), .1);
        assertEquals(12, result.between("plug_in#0", "plug_in#1"), .1);
        // Um pouco abaixo de 15% de 12 V: os fios, as soldas e a saída do chip também têm resistência.
        assertEquals(12 * Circuit.STANDBY, result.coilVolts(), .2);
        var coil = Circuit.coil(Set.of("coil"), result.coilVolts());
        assertEquals(Circuit.STANDBY, coil.level(), .02);
        assertFalse(coil.steady() || coil.push());
    }

    @Test
    void semSoldaOuSemFioNaoChegaNada() {
        assertEquals(0, solve(with(good(), "plug_in#0", null), null, 0).coilVolts(), 1e-3);
        assertEquals(0, solve(with(good(), "chip#1", Soldering.Quality.BURNT), null, 0).coilVolts(), 1e-3);
        // O multímetro acha o defeito: antes do copinho sem solda tem 12 V, depois não tem nada.
        var result = solve(with(good(), "plug_in#0", null), null, 0);
        assertEquals(12, result.between("plug_battery#0", "plug_battery#1"), .1);
        assertEquals(0, result.between("connector_1#0", "connector_1#1"), .1);
    }

    @Test
    void soldaFriaEUmMauContatoQueLigaEDesliga() {
        var limb = with(good(), "plug_out#0", Soldering.Quality.COLD);
        boolean on = false, off = false;
        for (long t = 0; t < 400; t++) {
            double v = solve(limb, null, t).coilVolts();
            if (v > 1) on = true;
            if (v < .1) off = true;
        }
        assertTrue(on && off, "às vezes acende, às vezes não");
    }

    @Test
    void semCapacitorASaidaOscila() {
        var pads = new HashSet<>(good().pads());
        pads.remove("cap_2");
        var limb = new Circuit.Limb(good().installed(), pads, good().joints(), good().wires());
        double min = 99, max = 0;
        for (long t = 0; t < 100; t++) {
            double v = solve(limb, null, t).coilVolts();
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        assertTrue(max - min > .5, min + " a " + max);
    }

    @Test
    void fonteDiretoNaBobinaAcendeEComEstabilizadorELenteEmpurra() {
        var limb = new Circuit.Limb(Set.of("housing", "coil", "stabilizer", "lens"), Set.of(), Map.of(), List.of());
        var supply = Circuit.Supply.OFF.clip(AREA, "coil_tabs#0", true).clip(AREA, "coil_tabs#1", false).set(12, 5).power(true);
        var result = solve(limb, supply, 0);
        assertEquals(12, result.coilVolts(), .05);
        assertEquals(4, result.supplyAmps(), .05);
        assertFalse(result.limited());
        var coil = Circuit.coil(limb.installed(), result.coilVolts());
        assertTrue(coil.steady() && coil.push());
        // Sem estabilizador, brilha mas não firma nem empurra.
        assertFalse(Circuit.coil(Set.of("coil", "lens"), result.coilVolts()).push());
    }

    @Test
    void limiteDeCorrenteDerrubaATensao() {
        var limb = new Circuit.Limb(Set.of("housing", "coil"), Set.of(), Map.of(), List.of());
        var supply = Circuit.Supply.OFF.clip(AREA, "coil_tabs#0", true).clip(AREA, "coil_tabs#1", false).set(12, 2).power(true);
        var result = solve(limb, supply, 0);
        assertTrue(result.limited());
        assertEquals(2, result.supplyAmps(), .02);
        assertEquals(6, result.coilVolts(), .1);
        // Desligada, ou com as garras em outro membro, não faz nada.
        assertEquals(0, solve(limb, supply.power(false), 0).coilVolts(), 1e-3);
        assertEquals(0, Circuit.solve(limb, supply, "hand_right", 0).coilVolts(), 1e-3);
    }

    @Test
    void fonteNaEntradaDaPlacaTestaAPlacaSemBateria() {
        var limb = good();
        var pads = new HashSet<>(limb.pads());
        pads.remove("plug_battery");
        limb = new Circuit.Limb(limb.installed(), pads, limb.joints(), limb.wires());
        var supply = Circuit.Supply.OFF.clip(AREA, "plug_in#0", true).clip(AREA, "plug_in#1", false).set(10, 1).power(true);
        var result = solve(limb, supply, 0);
        assertEquals(10 * Circuit.STANDBY, result.between("plug_out#0", "plug_out#1"), .1);
    }

    @Test
    void ohmimetroEContinuidade() {
        var limb = good();
        assertEquals(Circuit.COIL_R, Circuit.resistance(limb, "coil_tabs#0", "coil_tabs#1", 0), .05);
        // O fio vermelho da bateria até a placa: quase zero (apita).
        assertTrue(Circuit.resistance(limb, "plug_battery#0", "plug_in#0", 0) < Circuit.BEEP);
        // Sem solda numa ponta, o fio fica aberto.
        assertEquals(Circuit.OPEN, Circuit.resistance(with(limb, "plug_in#0", null), "plug_battery#0", "plug_in#0", 0), 1);
        assertEquals(0, Circuit.resistance(limb, "chip#0", "chip#0", 0));
    }

    @Test
    void pontePoeAsPerninhasVizinhasEmCurto() {
        var limb = with(good(), "chip#0", Soldering.Quality.BRIDGE);
        assertTrue(Circuit.resistance(limb, "chip#0", "chip#1", 0) < .1);
        assertTrue(Circuit.resistance(good(), "chip#0", "chip#1", 0) > 100);
    }

    @Test
    void garrasDaFonte() {
        var supply = Circuit.Supply.OFF.clip(AREA, "plug_in#0", true);
        assertEquals("plug_in#0", supply.red());
        assertNull(supply.black());
        supply = supply.clip(AREA, "plug_in#0", false);
        assertNull(supply.red(), "a garra preta no mesmo copinho tira a vermelha");
        supply = supply.clip(AREA, "plug_in#1", true);
        assertTrue(supply.clipped(AREA));
        assertFalse(supply.clip("foot_left", "plug_in#0", true).clipped("foot_left"), "trocar de membro solta as duas");
        assertNull(supply.unclip("plug_in#1").red());
        assertEquals(Circuit.MAX_VOLTS, supply.set(99, 99).volts());
        assertEquals(Circuit.MAX_AMPS, supply.set(99, 99).amps());
    }
}
