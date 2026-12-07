package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.tonydeferro.Soldering.Iron;
import br.tonydeferro.Soldering.Joint;
import br.tonydeferro.Soldering.Quality;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SolderingTest {
    /** Um ferro já quente na temperatura escolhida. */
    private static Iron iron(double setpoint) {
        var iron = new Iron();
        iron.setpoint = setpoint;
        iron.temp = setpoint;
        return iron;
    }

    /** Encosta o ferro por `heat` ticks e depois alimenta o estanho por `feed` ticks. */
    private static Joint solder(Iron iron, boolean flux, int heat, int feed) {
        var joint = new Joint();
        if (flux) joint.flux = 1;
        for (int i = 0; i < heat; i++) {
            iron.tick();
            joint.heat(iron, false);
        }
        for (int i = 0; i < feed; i++) {
            iron.tick();
            joint.heat(iron, true);
        }
        return joint;
    }

    @Test
    void ferroEsquentaDevagarAteATemperaturaEscolhida() {
        var iron = new Iron();
        for (int i = 0; i < 20; i++) iron.tick();
        assertTrue(iron.temp > 50 && iron.temp < 100, "um segundo depois ainda está esquentando: " + iron.temp);
        for (int i = 0; i < 400; i++) iron.tick();
        assertEquals(iron.setpoint, iron.temp, 1e-9);
    }

    @Test
    void esquentarEDepoisPorEstanhoDaSoldaBoa() {
        var joint = solder(iron(330), true, 25, 20);
        assertEquals(Quality.GOOD, joint.quality(false));
    }

    @Test
    void estanhoAntesDeEsquentarDaSoldaFria() {
        var joint = solder(iron(330), false, 0, 20);
        assertEquals(Quality.COLD, joint.quality(false));
    }

    @Test
    void soldaFriaReaquecidaComFluxoFicaBoa() {
        var iron = iron(330);
        var joint = solder(iron, false, 0, 20);
        assertEquals(Quality.COLD, joint.quality(false));
        joint.flux = 1;
        for (int i = 0; i < 40; i++) joint.heat(iron, false);
        assertEquals(Quality.GOOD, joint.quality(false));
    }

    @Test
    void quenteDemaisQueima() {
        var joint = solder(iron(450), true, 25, 20);
        for (int i = 0; i < 60; i++) joint.heat(iron(450), false);
        assertEquals(Quality.BURNT, joint.quality(false));
    }

    @Test
    void seisSegundosA450GrausQueimam() {
        // O que o teste visual fez: 2,5 s esquentando, 1 s de estanho e mais 2,5 s com o ferro parado.
        var iron = iron(450);
        var joint = solder(iron, true, 50, 20);
        for (int i = 0; i < 50; i++) {
            iron.tick();
            joint.heat(iron, false);
        }
        assertEquals(Quality.BURNT, joint.quality(false));
    }

    @Test
    void tempoDemaisNaPerninhaQueimaMesmoNaTemperaturaBoa() {
        var joint = solder(iron(330), true, 25, 20);
        assertEquals(Quality.GOOD, joint.quality(false));
        var iron = iron(330);
        for (int i = 0; i < 200; i++) joint.heat(iron, false);
        assertEquals(Quality.BURNT, joint.quality(false));
    }

    @Test
    void quantidadeDeEstanhoDecidePoucoBomDemaisEPonte() {
        assertEquals(Quality.LITTLE, solder(iron(330), true, 25, 6).quality(false));
        assertEquals(Quality.GOOD, solder(iron(330), true, 25, 20).quality(false));
        assertEquals(Quality.EXCESS, solder(iron(330), true, 25, 36).quality(false));
        // Muito estanho só vira ponte se houver outra perninha perto.
        assertEquals(Quality.EXCESS, solder(iron(330), true, 15, 50).quality(false));
        assertEquals(Quality.BRIDGE, solder(iron(330), true, 15, 50).quality(true));
    }

    @Test
    void ferroFrioNaoDerreteOEstanho() {
        var joint = new Joint();
        assertFalse(joint.heat(iron(200), true));
        assertEquals(Quality.NONE, joint.quality(false));
    }

    @Test
    void pontaSujaEsquentaMaisDevagar() {
        var clean = iron(330);
        var dirty = iron(330);
        dirty.dirt = .9;
        var a = new Joint();
        var b = new Joint();
        for (int i = 0; i < 25; i++) {
            clean.tick();
            dirty.tick();
            a.heat(clean, false);
            b.heat(dirty, false);
        }
        assertTrue(a.temp > Soldering.MELT && b.temp < Soldering.MELT, a.temp + " x " + b.temp);
        dirty.clean();
        assertEquals(0, dirty.dirt);
    }

    @Test
    void sugadorSoFuncionaComASoldaDerretida() {
        var iron = iron(330);
        var joint = solder(iron, true, 25, 40);
        for (int i = 0; i < 200; i++) joint.cool();
        assertFalse(joint.suck(), "fria não sai");
        for (int i = 0; i < 10; i++) joint.heat(iron, false);
        assertTrue(joint.suck());
        assertTrue(joint.suck() || joint.amount == 0);
        assertEquals(Quality.NONE, joint.quality(false));
    }

    @Test
    void soldaSalvaVoltaComOMesmoResultado() {
        for (var quality : new Quality[] {Quality.GOOD, Quality.COLD, Quality.BURNT, Quality.EXCESS}) {
            double amount = quality == Quality.EXCESS ? 1.8 : 1;
            assertEquals(quality, Joint.restore(quality, amount).quality(false), quality.name());
        }
    }

    @Test
    void perninhasDoChipPodemVirarPonteEAsDoCapacitorNao() {
        var pads = Set.of("chip", "cap_1", "connector_1");
        var chip = new Assembly.PinRef(Assembly.pad("chip"), 0);
        assertNotNull(Assembly.bridgeTarget(pads, chip));
        assertNull(Assembly.bridgeTarget(pads, new Assembly.PinRef(Assembly.pad("cap_1"), 0)));
    }

    @Test
    void componenteSoldadoNaoSai() {
        var area = Assembly.area("hand_left");
        var installed = Set.of("housing", "board");
        var chip = Assembly.pad("chip");
        assertEquals(Assembly.Problem.SOLDERED, Assembly.canRemovePad(area, installed, Set.of("chip"), Set.of("chip#2"), chip).problem());
        assertTrue(Assembly.canRemovePad(area, installed, Set.of("chip"), Set.of("cap_1#0"), chip).ok());
        assertEquals("chip#2", Assembly.pinRef("chip#2").id());
        assertNull(Assembly.pinRef("chip#9"));
    }

    @Test
    void raioAchaAPerninhaDoComponenteEncaixado() {
        var area = Assembly.area("hand_left");
        var installed = Set.of("housing", "board");
        var ref = new Assembly.PinRef(Assembly.pad("cap_1"), 1);
        var c = Assembly.pinCenter(area, ref);
        assertEquals("cap_1#1", Assembly.pinHit(area, installed, Set.of("cap_1"), c[0], 40, c[2], 0, -1, 0).id());
        assertNull(Assembly.pinHit(area, installed, Set.of(), c[0], 40, c[2], 0, -1, 0));
    }
}
