package br.tonydeferro;

/**
 * Física da solda, sem nada do Minecraft (testada com JUnit). Tudo anda em ticks (20 por segundo).
 *
 * <p>O ferro esquenta devagar até a temperatura escolhida e esfria um pouco ao encostar numa perninha. A perninha
 * esquenta puxando calor do ferro: ponta suja passa menos calor; fluxo e estanho já derretido passam mais. O estanho
 * só molha a perninha quando ela passa do ponto de fusão; se derrete na ponta do ferro e cai numa perninha fria,
 * vira solda fria. Calor demais ou tempo demais queima a placa e o componente.
 */
final class Soldering {
    /** Temperatura ambiente e ponto de fusão do estanho (°C). */
    static final double ROOM = 25, MELT = 220;
    /** Faixa da temperatura do ferro que dá para escolher na estação. */
    static final double MIN_SETPOINT = 200, MAX_SETPOINT = 450;
    /** Estanho ideal numa perninha é 1; abaixo de LITTLE falta, acima de EXCESS sobra, acima de BRIDGE escorre. */
    static final double LITTLE = .55, EXCESS = 1.5, BRIDGE = 2.0;

    /** Como ficou uma solda. NONE é perninha sem estanho. */
    enum Quality { NONE, GOOD, COLD, BURNT, LITTLE, EXCESS, BRIDGE }

    /** O ferro de solda da estação. */
    static final class Iron {
        double setpoint = 330, temp = ROOM;
        /** Sujeira (óxido) da ponta, de 0 (limpa) a 1 (preta). */
        double dirt;

        /** Um tick: a resistência leva o ferro até a temperatura escolhida (uns 40 °C por segundo). */
        void tick() {
            temp += Math.max(-1, Math.min(2, setpoint - temp));
            // A ponta oxida com o calor: quanto mais quente, mais rápido.
            if (temp > 250) dirt = Math.min(1, dirt + .00025 * Math.pow(temp / 330, 3));
        }

        /** Esponja: tira a sujeira, mas a ponta perde um pouco de calor. */
        void clean() {
            dirt = 0;
            temp = Math.max(ROOM, temp - 20);
        }

        void adjust(double delta) {
            setpoint = Math.max(MIN_SETPOINT, Math.min(MAX_SETPOINT, setpoint + delta));
        }
    }

    /** O que acontece numa perninha: calor, estanho, fluxo e o quanto queimou. */
    static final class Joint {
        double temp = ROOM;
        /** Estanho na perninha (1 = ideal). */
        double amount;
        /** Parte do estanho que caiu fria (não molhou a perninha). */
        double coldMass;
        /** Soma de "quanto molhou" ponderada pelo estanho que molhou, e esse estanho. */
        double wetSum, wetMass;
        /** Fluxo que ainda resta (1 logo depois de passar; o calor consome). */
        double flux;
        /** Queima acumulada; 1 ou mais = queimou. */
        double burn;
        /** Ticks seguidos com o ferro encostado. */
        int touching;
        /** Quanto o estanho consegue molhar o que está no copinho (1 = perninha ou cobre bem desencapado; 0 = fio com capa). */
        double contact = 1;

        /** Uma perninha que já tinha solda salva (para continuar mexendo nela). */
        static Joint restore(Quality quality, double amount) {
            var joint = new Joint();
            joint.amount = amount;
            joint.wetMass = amount;
            joint.wetSum = amount * (quality == Quality.COLD ? .3 : .9);
            joint.coldMass = quality == Quality.COLD ? amount * .5 : 0;
            joint.burn = quality == Quality.BURNT ? 1 : 0;
            return joint;
        }

        /** O estanho está derretido agora? */
        boolean molten() {
            return amount > 0 && temp >= MELT;
        }

        /**
         * Um tick com o ferro encostado. `feeding` = o jogador está alimentando o estanho. Devolve false se o estanho
         * não derrete nem na ponta do ferro (ferro frio demais).
         */
        boolean heat(Iron iron, boolean feeding) {
            touching++;
            double k = .06 * (1 - .7 * iron.dirt) * (amount > .05 ? 1.6 : 1) * (flux > 0 ? 1.25 : 1);
            temp += (iron.temp - temp) * k;
            // A perninha rouba calor da ponta.
            iron.temp -= (iron.temp - temp) * .03;
            if (temp > 150) flux = Math.max(0, flux - .008);
            // Estanho frio que já está ali derrete de novo e molha, se a perninha estiver bem quente (com fluxo é mais fácil).
            if (coldMass > 0 && temp >= MELT + 20) {
                double fixed = Math.min(coldMass, .04 * (.5 + flux));
                coldMass -= fixed;
                wetSum += fixed * wetness(iron);
                wetMass += fixed;
            }
            // Passou de 360 °C, a placa começa a queimar (mais rápido quanto mais quente); e ferro parado na perninha
            // por mais de 4 segundos esquenta o componente demais, mesmo na temperatura boa.
            if (temp > 360) burn += (temp - 360) / 60 * .03;
            if (touching > 80) burn += .015;
            if (!feeding) return true;
            if (temp >= MELT) {
                amount += .05;
                wetSum += .05 * wetness(iron);
                wetMass += .05;
                return true;
            }
            if (iron.temp >= MELT) {
                // Derrete na ponta e cai numa perninha que ainda não está quente: não gruda direito.
                amount += .03;
                coldMass += .03;
                return true;
            }
            return false;
        }

        /** O quanto o estanho molha agora: perninha bem acima da fusão, com fluxo e ponta limpa. */
        private double wetness(Iron iron) {
            double hot = Math.max(0, Math.min(1, (temp - MELT) / 50));
            return hot * (.6 + .4 * Math.min(1, flux * 2)) * (1 - .4 * iron.dirt) * contact;
        }

        /** Um tick sem o ferro: a perninha esfria. */
        void cool() {
            touching = 0;
            temp += (ROOM - temp) * .02;
        }

        /** Sugador: com o estanho derretido, puxa quase tudo. Devolve se sugou. */
        boolean suck() {
            if (!molten()) return false;
            // Uma sugada limpa uma solda normal; uma bolota grande precisa de duas.
            amount *= .1;
            if (amount < .2) amount = 0;
            coldMass = Math.min(coldMass, amount);
            wetSum = amount * .9;
            wetMass = amount;
            if (amount == 0) burn = 0;
            return true;
        }

        /** Como a solda ficou. `canBridge`: há outra perninha perto o bastante para o excesso encostar nela. */
        Quality quality(boolean canBridge) {
            if (amount <= .01) return Quality.NONE;
            if (burn >= 1) return Quality.BURNT;
            if (coldMass / amount > .35) return Quality.COLD;
            if (wetMass > 0 && wetSum / wetMass < .45) return Quality.COLD;
            if (amount < LITTLE) return Quality.LITTLE;
            if (amount > BRIDGE && canBridge) return Quality.BRIDGE;
            if (amount > EXCESS) return Quality.EXCESS;
            return Quality.GOOD;
        }
    }

    private Soldering() {}
}
