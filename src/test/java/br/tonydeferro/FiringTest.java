package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FiringTest {
    private static final String AREA = "foot_left";

    /** Uma bota inteira ligada pela bateria, com estabilizador e lente, com a carga e o comando dados. */
    private static Circuit.Limb boot(double charge, double command, String... extra) {
        var installed = new HashSet<>(Set.of("housing", "battery", "board", "coil", "stabilizer", "lens"));
        installed.addAll(Set.of(extra));
        var pads = new HashSet<>(Circuit.BOARD_NETS.keySet());
        pads.addAll(Set.of("battery_connector", "plug_battery", "plug_in", "plug_out"));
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
        return new Circuit.Limb(installed, pads, joints, wires, Set.of(), charge, command);
    }

    private static Circuit.Coil coil(Circuit.Limb limb) {
        return Circuit.coil(limb, Circuit.solve(limb, null, AREA, 0).coilVolts());
    }

    @Test
    void emEsperaNaoDisparaENoPainelDispara() {
        assertNull(Firing.shot(coil(boot(1, Circuit.STANDBY))));
        var shot = Firing.shot(coil(boot(1, 1)));
        assertNotNull(shot);
        assertTrue(shot.reach() > 6 && shot.damage() > 2, shot.toString());
        // Mais potência, mais alcance.
        assertTrue(Firing.shot(coil(boot(1, 1.4))).reach() > shot.reach());
    }

    @Test
    void painelSoComandaAPlacaDoCabo() {
        var control = Firing.Control.OFF.plug(AREA).set(1.2).fire(true);
        assertEquals(1.2, control.command(AREA, true));
        assertEquals(Circuit.STANDBY, control.command(AREA, false), "sinal não chega: conector sem solda");
        assertEquals(Circuit.STANDBY, control.command("foot_right", true), "o cabo está em outra placa");
        assertEquals(Circuit.STANDBY, control.fire(false).command(AREA, true));
        assertEquals(Firing.MAX_THROTTLE, control.set(9).throttle());
        assertFalse(control.plug("hand_left").firing(), "trocar o cabo de placa para o disparo");
        assertFalse(Firing.Control.OFF.fire(true).firing(), "sem cabo não dispara");
    }

    @Test
    void conectorDeControlePrecisaDeSolda() {
        var pads = Set.of("connector_3");
        assertFalse(Circuit.controlLinked(pads, Map.of(), 0));
        var good = Map.of("connector_3#0", Soldering.Quality.GOOD, "connector_3#1", Soldering.Quality.GOOD);
        assertTrue(Circuit.controlLinked(pads, good, 0));
        assertFalse(Circuit.controlLinked(Set.of(), good, 0), "sem o conector");
    }

    @Test
    void bateriaDescarregaECortaNoFim() {
        var full = Circuit.solve(boot(1, 1), null, AREA, 0);
        double amps = full.batteryAmps();
        assertTrue(amps > 3, "a 100% a bobina puxa uns 4 A: " + amps);
        // Uns 10 minutos a 100%.
        double charge = 1;
        int ticks = 0;
        while (charge > 0 && ticks < 30000) {
            charge = Firing.drain(charge, Circuit.solve(boot(charge, 1), null, AREA, 0).batteryAmps());
            ticks += 20;
            for (int i = 1; i < 20; i++) charge = Firing.drain(charge, amps);
        }
        assertTrue(ticks > 9000 && ticks < 16000, "durou " + ticks / 20 + " s");
        assertEquals(0, Circuit.solve(boot(0, 1), null, AREA, 0).coilVolts(), 1e-6);
        assertTrue(Firing.drain(.5, -10) > .5, "corrente entrando recarrega");
    }

    @Test
    void presilhasSeguramAte115PorCentoESemElasSolta() {
        assertEquals(Firing.HOLD_BOTH, Firing.hold(Set.of("clamp_left", "clamp_right")));
        assertEquals(0, Firing.hold(Set.of()));
        assertEquals(0, Firing.strain(0, 1, Firing.HOLD_BOTH), "100% com as duas: segura");
        double strain = 0;
        int ticks = 0;
        while (strain < 1 && ticks < 200) {
            strain = Firing.strain(strain, 1, 0);
            ticks++;
        }
        assertTrue(ticks < 20, "sem presilha solta logo: " + ticks);
        // A manopla e a bota atiram pela frente (da palma, da sola), ao longo da mesa: as duas podem soltar.
        assertFalse(Firing.intoTable(Assembly.area("hand_left")));
        assertFalse(Firing.intoTable(Assembly.area("foot_left")));
    }

    @Test
    void semPlacaABateriaDisparaSozinhaEComPlacaSoComOGatilho() {
        // Bateria ligada direto na bobina pelos fios (sem placa): dispara até em espera, sem controle nenhum.
        var joints = new HashMap<String, Soldering.Quality>();
        var wires = new ArrayList<Wiring.Wire>();
        var end = new Wiring.End(5, Wiring.Tube.OVER, 1, 0);
        for (int i = 0; i < 2; i++) {
            wires.add(new Wiring.Wire("plug_battery#" + i, "coil_tabs#" + i, i == 0, true, (float) Wiring.SLACK, end, end));
            joints.put("plug_battery#" + i, Soldering.Quality.GOOD);
            joints.put("coil_tabs#" + i, Soldering.Quality.GOOD);
        }
        var direct = new Circuit.Limb(Set.of("housing", "battery", "coil", "stabilizer", "lens"), Set.of("battery_connector", "plug_battery"),
                joints, wires, Set.of(), 1, Circuit.STANDBY);
        assertNotNull(Firing.shot(coil(direct)), "sem placa, não tem como desligar");
        assertNull(Firing.shot(coil(boot(1, Circuit.STANDBY))), "com placa, em espera não dispara");
        assertNotNull(Firing.shot(coil(boot(1, 1))), "com placa, o gatilho manda 100%");
    }
}
