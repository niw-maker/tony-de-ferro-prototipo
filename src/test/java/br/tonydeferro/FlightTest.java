package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FlightTest {
    private static final double[] FORWARD = {0, 0, 1};
    private static final Flight.Input NONE = new Flight.Input(0, 0, false, false);

    /** Voa `ticks` ticks com as duas botas nesta potência e este comando; devolve a velocidade e a posição. */
    private static double[] fly(double power, Flight.Input input, int ticks, double[] start) {
        double t = Flight.thrust(power, 1);
        double[] v = start.clone(), p = new double[3];
        for (int i = 0; i < ticks; i++) {
            var step = Flight.step(t, t, 0, power, v, FORWARD, 0, input, 0);
            v = new double[] {step.vx(), step.vy(), step.vz()};
            for (int k = 0; k < 3; k++) p[k] += v[k];
        }
        return new double[] {v[0], v[1], v[2], p[0], p[1], p[2]};
    }

    private static double speed(double[] r) {
        return Math.sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2]);
    }

    @Test
    void umPorCentoPairaComControle() {
        // Parado, fica parado; com espaço, sobe devagar.
        var still = fly(.01, NONE, 100, new double[3]);
        assertEquals(0, still[4], .05);
        var up = fly(.01, new Flight.Input(0, 0, true, false), 100, new double[3]);
        assertTrue(up[4] > 5 && up[4] < 40, "subiu " + up[4]);
    }

    @Test
    void dezPorCentoSaiDisparado() {
        var slow = fly(.01, new Flight.Input(1, 0, false, false), 100, new double[3]);
        var fast = fly(.1, new Flight.Input(1, 0, false, false), 100, new double[3]);
        var cruise = fly(.15, new Flight.Input(1, 0, false, false), 100, new double[3]);
        // 1%: uns 6 m/s; 10%: perto de 90 m/s; 15% mais ainda.
        assertTrue(speed(slow) < .4, "1%: " + speed(slow));
        assertTrue(speed(fast) > 3, "10%: " + speed(fast));
        assertTrue(speed(cruise) > speed(fast) + .5);
        assertTrue(fast[5] > 150);
    }

    @Test
    void nuncaPassaDoMaximo() {
        var r = fly(1.5, new Flight.Input(1, 0, false, false), 200, new double[3]);
        assertTrue(speed(r) <= Flight.MAX_SPEED + 1e-9);
    }

    @Test
    void semComandoFreia() {
        var r = fly(.1, NONE, 60, new double[] {0, 0, 4});
        assertTrue(speed(r) < .2, "ficou " + speed(r));
    }

    @Test
    void umaBotaEmUmPorCentoNaoSegura() {
        double t = Flight.thrust(.01, 1);
        var step = Flight.step(t, 0, 0, .01, new double[3], FORWARD, 0, NONE, 0);
        assertTrue(step.vy() < 0);
        // E o pé mais forte faz girar e escorregar.
        var uneven = Flight.step(t, 0, 0, .01, new double[3], FORWARD, 0, NONE, 0);
        assertTrue(uneven.spin() < 0);
    }

    @Test
    void comandoEBatida() {
        assertEquals(Flight.COMMAND_MIN, Flight.command(0), 1e-12);
        assertEquals(1, Flight.command(1), 1e-12);
        assertEquals(0, Flight.crashDamage(.5));
        assertTrue(Flight.crashDamage(4) >= 20);
        assertEquals(1, Flight.crashBreak(2), 1e-9);
    }

    @Test
    void curvaRapidaGiraSemPerderEmbalo() {
        double t = Flight.thrust(.1, 1);
        double[] v = {0, 0, 3};
        double[] side = {1, 0, 0};
        var input = new Flight.Input(1, 0, false, false);
        double first = 0;
        for (int i = 0; i < 40; i++) {
            var step = Flight.step(t, t, 0, .1, v, side, 0, input, 0);
            v = new double[] {step.vx(), step.vy(), step.vz()};
            if (i == 0) first = Math.atan2(v[0], v[2]);
        }
        // Gira aos poucos (o primeiro tick só um pouco) e no fim vai para onde olha, rápido.
        assertTrue(first > 0 && first < .2, "primeiro giro " + first);
        assertTrue(v[0] > 3 && Math.abs(v[2]) < 1, "terminou em " + v[0] + ", " + v[2]);
    }

    @Test
    void arrancadaVaiParaOndeOlhaMesmoSubindo() {
        // Saindo de uma subida, em 10% e olhando reto: não pode continuar subindo muito.
        var r = fly(.1, new Flight.Input(1, 0, false, false), 60, new double[] {0, .5, 0});
        assertTrue(r[4] < 8, "subiu " + r[4]);
        assertTrue(r[5] > 100);
    }

    @Test
    void shiftPousaDevagarEmQualquerPotencia() {
        for (double power : new double[] {.02, .1, .5}) {
            // Descendo parado e também vindo rápido para o chão com W: Shift segura a velocidade baixa.
            var down = fly(power, new Flight.Input(0, 0, false, true), 100, new double[3]);
            assertTrue(speed(down) <= Flight.LANDING_SPEED + .06 && speed(down) < Flight.CRASH_SPEED, power + ": " + speed(down));
            var dive = fly(power, new Flight.Input(1, 0, false, true), 100, new double[] {0, -2, 2});
            assertTrue(speed(dive) < Flight.CRASH_SPEED, power + " vindo rápido: " + speed(dive));
        }
    }

    @Test
    void maosEstabilizamOVoo() {
        double t = Flight.thrust(.1, 1), h = t * Flight.HAND_SHARE;
        var input = new Flight.Input(0, 0, false, false);
        // Com as mãos, o tremor e o escorregão de um pé mais forte caem.
        var without = Flight.step(t * .6, t, 0, .1, new double[3], FORWARD, 0, input, 7);
        var with = Flight.step(t * .6, t, 2 * h, .1, new double[3], FORWARD, 0, input, 7);
        assertTrue(Math.abs(with.spin()) < Math.abs(without.spin()));
        assertTrue(Math.hypot(with.vx(), with.vz()) < Math.hypot(without.vx(), without.vz()));
        // E somam empuxo: uma bota em 1% sozinha não segura, com as duas mãos ajuda.
        double one = Flight.thrust(.01, 1);
        assertTrue(Flight.step(one, 0, 2 * one * Flight.HAND_SHARE, .01, new double[3], FORWARD, 0, input, 0).vy()
                > Flight.step(one, 0, 0, .01, new double[3], FORWARD, 0, input, 0).vy());
    }
}
