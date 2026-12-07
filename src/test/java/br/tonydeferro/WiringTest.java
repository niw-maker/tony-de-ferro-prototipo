package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.tonydeferro.Assembly.Problem;
import br.tonydeferro.Wiring.Tube;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WiringTest {
    private static Assembly.PinRef pin(String id) {
        return Assembly.pinRef(id);
    }

    /** Um fio já cortado do rolo, do + da bateria até o + da entrada da placa. */
    private static Wiring.Wire cutWire() {
        var wire = Wiring.lay(List.of(), pin("plug_battery#0"), pin("plug_in#0"), true).wire();
        return Wiring.cutReel(wire).wire();
    }

    @Test
    void plugueSoEntraNoConectorEConectorComPlugueNaoSai() {
        var area = Assembly.area("hand_left");
        var installed = Set.of("housing", "battery", "board");
        var plug = Assembly.pad("plug_in");
        assertEquals(Problem.NEEDS_PAD, Assembly.canPlacePad(area, installed, Set.of(), plug).problem());
        assertTrue(Assembly.canPlacePad(area, installed, Set.of("connector_1"), plug).ok());
        var pads = Set.of("connector_1", "plug_in");
        assertEquals(Problem.PLUGGED, Assembly.canRemovePad(area, installed, pads, Assembly.pad("connector_1")).problem());
        // Plugue com a ponta de um fio não sai, mesmo sem solda.
        assertEquals(Problem.WIRED, Assembly.canRemovePad(area, installed, pads, Set.of(), Set.of("plug_in#1"), plug).problem());
        assertTrue(Assembly.canRemovePad(area, installed, pads, plug).ok());
    }

    @Test
    void comOPlugueNaMaoAvisaQueFaltaOConector() {
        var area = Assembly.area("hand_left");
        var installed = Set.of("housing", "battery", "board");
        assertEquals(Problem.NEEDS_PAD, Assembly.accessFor(area, installed, Set.of(), Assembly.PLUG_ITEM).problem());
        assertTrue(Assembly.accessFor(area, installed, Set.of("battery_connector"), Assembly.PLUG_ITEM).ok());
    }

    @Test
    void terminaisDaBobinaVemComElaENaoSaoComponente() {
        var area = Assembly.area("hand_left");
        var tabs = Assembly.pad("coil_tabs");
        assertTrue(tabs.builtIn() && tabs.terminal());
        assertTrue(Assembly.present(Set.of(), tabs));
        assertEquals(Problem.NOT_IN_PROJECT, Assembly.canPlacePad(area, Set.of("housing", "coil"), Set.of(), tabs).problem());
        // Na manopla e na bota, a bobina encaixa na ponta das presilhas e os terminais ficam em cima dela.
        var hand = Assembly.pinCenter(area, new Assembly.PinRef(tabs, 0));
        assertTrue(hand[1] > 22, "y " + hand[1]);
        var boot = Assembly.pinCenter(Assembly.area("foot_left"), new Assembly.PinRef(tabs, 0));
        assertTrue(boot[1] > 22, "y " + boot[1]);
        assertTrue(Assembly.hostAccess(area, Set.of("housing", "coil", "stabilizer", "lens"), Assembly.COIL_SLOT).ok());
    }

    @Test
    void fioSoLigaCopinhosLivresDePlugueOuBobina() {
        assertEquals(Wiring.Problem.NOT_TERMINAL, Wiring.lay(List.of(), pin("chip#0"), pin("plug_in#0"), true).problem());
        assertEquals(Wiring.Problem.SAME_PIN, Wiring.lay(List.of(), pin("plug_in#0"), pin("plug_in#0"), true).problem());
        var wire = cutWire();
        assertEquals(Wiring.Problem.TAKEN, Wiring.lay(List.of(wire), pin("plug_in#0"), pin("coil_tabs#0"), true).problem());
        assertTrue(Wiring.lay(List.of(wire), pin("plug_out#0"), pin("coil_tabs#0"), true).ok());
    }

    @Test
    void pontaNoRoloPrecisaSerCortadaAntes() {
        var wire = Wiring.lay(List.of(), pin("plug_battery#0"), pin("plug_in#0"), true).wire();
        assertEquals(Wiring.Problem.ON_REEL, Wiring.strip(wire, 1, 5, false).problem());
        assertTrue(Wiring.strip(wire, 0, 5, false).ok(), "a primeira ponta já vem cortada");
        assertEquals(Wiring.Problem.ALREADY, Wiring.cutReel(Wiring.cutReel(wire).wire()).problem());
    }

    @Test
    void desencapadoDecideSeAsoldaPega() {
        assertEquals(0, Wiring.contact(Wiring.End.NEW));
        var wire = cutWire();
        assertEquals(Wiring.StripState.SHORT, Wiring.stripState(Wiring.strip(wire, 0, 2, false).wire().endA()));
        assertEquals(Wiring.StripState.GOOD, Wiring.stripState(Wiring.strip(wire, 0, 5, false).wire().endA()));
        assertEquals(Wiring.StripState.LONG, Wiring.stripState(Wiring.strip(wire, 0, 9, false).wire().endA()));
        assertEquals(Wiring.Problem.SOLDERED, Wiring.strip(wire, 0, 5, true).problem());
    }

    @Test
    void fioComCapaDaSoldaFriaEDesencapadoDaBoa() {
        var iron = new Soldering.Iron();
        iron.setpoint = iron.temp = 330;
        for (double contact : new double[] {0, 1}) {
            var joint = new Soldering.Joint();
            joint.flux = 1;
            joint.contact = contact;
            for (int i = 0; i < 25; i++) {
                iron.tick();
                joint.heat(iron, false);
            }
            for (int i = 0; i < 20; i++) {
                iron.tick();
                joint.heat(iron, true);
            }
            assertEquals(contact == 0 ? Soldering.Quality.COLD : Soldering.Quality.GOOD, joint.quality(false), "contato " + contact);
        }
    }

    @Test
    void tuboTemQueEntrarAntesDeSoldarEPassarPorCimaDepois() {
        var wire = cutWire();
        assertEquals(Wiring.Problem.SOLDERED, Wiring.tube(wire, 0, true).problem(), "soldou sem o tubo: tem que dessoldar");
        var parked = Wiring.tube(wire, 0, false).wire();
        assertEquals(Tube.PARKED, parked.endA().tube());
        assertEquals(Wiring.Problem.SOLDER_FIRST, Wiring.tube(parked, 0, false).problem());
        var over = Wiring.tube(parked, 0, true).wire();
        assertEquals(Tube.OVER, over.endA().tube());
        assertEquals(Wiring.Problem.ALREADY, Wiring.tube(over, 0, true).problem());
        // Encolhido antes da hora, longe da solda, o tubo não desliza mais.
        var stuck = Wiring.shrink(parked, 0, 1, 0).wire();
        assertEquals(Wiring.Problem.TUBE_STUCK, Wiring.tube(stuck, 0, true).problem());
    }

    @Test
    void sopradorEncolheEDepoisQueima() {
        var end = new Wiring.End(5, Tube.OVER, 0, 0);
        for (int i = 0; i < 40; i++) end = Wiring.blow(end);
        assertTrue(end.shrunk() && !end.burnt(), "2 segundos: encolhido");
        for (int i = 0; i < 40; i++) end = Wiring.blow(end);
        assertTrue(end.burnt(), "4 segundos: queimou");
        var none = Wiring.End.NEW;
        assertEquals(none, Wiring.blow(none), "sem tubo não acontece nada");
    }

    @Test
    void aparaEncurtaOFioAteNaoAlcancarMais() {
        var wire = Wiring.strip(cutWire(), 0, 9, false).wire();
        var trimmed = Wiring.trim(wire, 0, false).wire();
        assertEquals(0, trimmed.endA().strip());
        assertTrue(trimmed.slack() < wire.slack());
        assertEquals(Wiring.Problem.SOLDERED, Wiring.trim(wire, 0, true).problem());
        var shorter = trimmed;
        shorter = Wiring.trim(shorter, 0, false).wire();
        assertEquals(Wiring.Problem.TOO_SHORT, Wiring.trim(shorter, 0, false).problem());
        assertEquals(Wiring.Problem.SOLDERED, Wiring.remove(wire, false, true).problem());
        assertNull(Wiring.remove(wire, false, false).wire());
    }

    @Test
    void caminhoDoChicoteNaoAtravessaAsPecas() {
        for (var areaId : List.of("hand_left", "hand_right", "foot_left", "foot_right")) {
            var area = Assembly.area(areaId);
            var installed = Set.of("housing", "battery", "board", "coil", "clamp_left", "clamp_right", "heat_sink", "fan",
                    "stabilizer", "lens");
            for (var link : Assembly.HARNESS) {
                var path = Wiring.route(area, installed, pin(link.a()), pin(link.b()), Wiring.SLACK);
                assertEquals(0, Wiring.hits(area, installed, path), areaId + " " + link);
                var start = path.points().get(0);
                var cup = Wiring.cup(area, pin(link.a()));
                assertEquals(cup[0], start[0], 1e-9);
                assertEquals(cup[2], start[2], 1e-9);
            }
        }
    }

    @Test
    void fioDoRoloPassaPorCimaDasPecas() {
        var installed = Set.of("housing", "battery", "board", "coil", "heat_sink", "fan", "stabilizer", "lens");
        for (var area : Assembly.AREAS) {
            for (var link : Assembly.HARNESS) {
                for (var id : List.of(link.a(), link.b())) {
                    var cup = Wiring.cup(area, pin(id));
                    var tail = Wiring.reel(area, installed, cup);
                    assertEquals(0, Wiring.hits(area, installed, tail), area.id() + " " + id);
                    // O rolo fica do lado do membro mais perto da ponta.
                    var spool = Wiring.reelCenter(area, cup);
                    assertTrue(Math.abs(spool[2] - cup[2]) < area.project().width() + 3, area.id() + " " + id);
                }
            }
        }
    }

    @Test
    void conectorDaBateriaNaoTemCopinhos() {
        assertTrue(Assembly.pad("battery_connector").pins().isEmpty());
        assertNull(Assembly.pinRef("battery_connector#0"));
    }

    @Test
    void raioAchaOFio() {
        var area = Assembly.area("hand_left");
        var installed = Set.of("housing", "battery", "board");
        var path = Wiring.route(area, installed, cutWire());
        var middle = path.at(path.length() / 2);
        var hit = Wiring.hit(path, middle[0], middle[1] + 20, middle[2], 0, -1, 0, .2);
        assertNotNull(hit);
        assertEquals(path.length() / 2, hit.s(), .15);
        assertNull(Wiring.hit(path, middle[0] + 3, middle[1] + 20, middle[2], 0, -1, 0, .2));
    }
}
