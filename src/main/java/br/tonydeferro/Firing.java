package br.tonydeferro;

import java.util.Collection;

/**
 * O disparo do repulsor no teste preso na bancada, sem nada do Minecraft (testado com JUnit).
 *
 * <p>O painel de testes escolhe a potência e liga o disparo de um membro: a placa passa a entregar essa fração da
 * entrada para a bobina (acima de 100% é sobrecarga). Com a bobina estabilizada e a lente, sai o raio: alcance e dano
 * crescem com o brilho. O coice é segurado pelas presilhas; passando do que elas aguentam, elas cedem aos poucos e o
 * membro solta e voa no sentido contrário ao raio. A manopla atira para cima: o coice empurra contra o tampo e ela
 * nunca solta.
 *
 * <p>A bateria descarrega com a corrente que sai dela (uns 10 minutos a 100%) e recarrega com corrente entrando
 * (a fonte de bancada acima de 12 V no plugue dela).
 */
final class Firing {
    /** Potência máxima do painel (acima de 1 é sobrecarga). */
    static final double MAX_THROTTLE = 1.5;
    /** Carga da bateria em ampère-tick: 4 A (bobina a 100%) por 10 minutos. */
    static final double CAPACITY = 4.0 * 20 * 60 * 10;
    /** O que as presilhas aguentam (em brilho da bobina): as duas, uma ou nenhuma. */
    static final double HOLD_BOTH = 1.15, HOLD_ONE = .8;
    /** Quanto as presilhas cedem por tick para cada 1 de coice acima do que aguentam (1 = soltou). */
    static final double STRAIN_RATE = .1;
    /** Alcance do raio em blocos: o mínimo ao começar a empurrar e quanto cresce com o brilho. */
    static final double REACH_MIN = 2, REACH_GAIN = 6;
    /** Raio do feixe em blocos (para achar quem está na frente). */
    static final double BEAM_RADIUS = .45;

    private Firing() {}

    /**
     * O painel de testes da mesa: em que membro o cabo dele está ligado (no conector de controle da placa; null =
     * solto), a potência e se está disparando.
     */
    record Control(String area, double throttle, boolean firing) {
        static final Control OFF = new Control(null, .5, false);

        Control set(double throttle) {
            return new Control(area, Circuit.clamp(throttle, 0, MAX_THROTTLE), firing);
        }

        /** Liga ou para o disparo (sem cabo, não dispara nada). */
        Control fire(boolean on) {
            return new Control(area, throttle, on && area != null);
        }

        /** Liga o cabo na placa deste membro (trocar de placa para o disparo). */
        Control plug(String area) {
            return new Control(area, throttle, false);
        }

        Control unplug() {
            return new Control(null, throttle, false);
        }

        /**
         * A fração da entrada que a placa deste membro entrega para a bobina agora: a potência do painel se o cabo está
         * nela, o sinal chega (`linked`) e o disparo está ligado; senão, a espera.
         */
        double command(String area, boolean linked) {
            return firing && linked && area.equals(this.area) ? throttle : Circuit.STANDBY;
        }
    }

    /** O raio que sai da lente agora: brilho da bobina, alcance (blocos) e dano por golpe. */
    record Shot(double level, double reach, double damage) {}

    /** O raio desta bobina, ou null se ela não está empurrando. */
    static Shot shot(Circuit.Coil coil) {
        if (!coil.push()) return null;
        double level = Math.min(coil.level(), 2);
        // Em 100% o raio é uma arma de verdade (como as botas numa potência alta).
        return new Shot(level, REACH_MIN + REACH_GAIN * Math.min(level, 1.5), 2 + 15 * (level - Circuit.PUSH));
    }

    /**
     * De onde sai o raio e para onde vai (coordenadas da mesa, pixels): o centro da face da lente e a direção do
     * disparo (para cima na manopla, ao longo da mesa na bota).
     */
    static double[][] beam(Assembly.Area area) {
        var lens = area.project().slot("lens");
        var face = area.place(lens.box());
        boolean up = lens.dir() == Assembly.Dir.UP;
        double cx = up ? (face.minX() + face.maxX()) / 2 : face.maxX(), cy = up ? face.maxY() : (face.minY() + face.maxY()) / 2;
        double cz = (face.minZ() + face.maxZ()) / 2;
        return new double[][] {{cx, cy, cz}, up ? new double[] {0, 1, 0} : new double[] {1, 0, 0}};
    }

    /** O que as presilhas montadas aguentam de coice. */
    static double hold(Collection<String> installed) {
        int clamps = (installed.contains("clamp_left") ? 1 : 0) + (installed.contains("clamp_right") ? 1 : 0);
        return clamps == 2 ? HOLD_BOTH : clamps == 1 ? HOLD_ONE : 0;
    }

    /** O coice empurra o membro contra o tampo (atira para cima): aí nada solta. */
    static boolean intoTable(Assembly.Area area) {
        var lens = area.project().slot("lens");
        return lens == null || lens.dir() == Assembly.Dir.UP;
    }

    /** Um tick das presilhas: cedem com coice acima do que aguentam e se recuperam devagar quando ele baixa. */
    static double strain(double strain, double thrust, double hold) {
        double over = thrust - hold;
        return over > 0 ? strain + over * STRAIN_RATE : Math.max(0, strain - .02);
    }

    /** A carga da bateria depois de um tick com esta corrente saindo dela (negativa = carregando). */
    static double drain(double charge, double amps) {
        return Circuit.clamp(charge - amps / CAPACITY, 0, 1);
    }
}
