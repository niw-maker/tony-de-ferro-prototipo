package br.tonydeferro;

/**
 * O voo com as botas, sem Minecraft (dá para testar). A potência segue a escala do filme: com 1% as botas mal vencem
 * o peso (é o voo de controle), com 10% o jogador sai disparado, e o cruzeiro rápido fica por volta de 10 a 15%; 100%
 * é a força do tiro das mãos. O estabilizador segura o peso e, sem comando, freia; com comando, o que sobra do empuxo
 * empurra para onde o jogador quer ir (W vai para onde ele olha). O ar freia mais quanto mais rápido. Velocidades em
 * blocos por tick (1 = 20 m/s).
 */
final class Flight {
    /** A gravidade do jogo. */
    static final double GRAVITY = .08;
    /** Aceleração de uma bota saudável por 1% de potência (duas botas em 1% vencem o peso com um pouco de sobra). */
    static final double THRUST_PER_PERCENT = .05;
    /** Freio do ar: cresce com a velocidade elevada a {@link #DRAG_POWER} (a velocidade máxima cresce com a potência). */
    static final double DRAG = .1, DRAG_POWER = 1 / .7;
    /** Velocidade máxima (o servidor recusa quem anda mais de 10 blocos por tick). */
    static final double MAX_SPEED = 8;
    /** Os degraus da potência (teclas + e -): acima de 1 é sobrecarga (a bobina esquenta e pode queimar). */
    static final double[] POWERS = {.01, .02, .03, .05, .07, .1, .15, .2, .3, .5, .75, 1, 1.5};
    static final double POWER_DEFAULT = .02;
    /** Velocidade (blocos/tick) a partir da qual uma batida machuca e quebra peças. */
    static final double CRASH_SPEED = .6;

    private Flight() {}

    /** O comando da placa em 0%: com folga acima de {@link Circuit#PUSH}, para a bobina empurrar mesmo com a bateria fraca. */
    static final double COMMAND_MIN = .7;

    /** O comando da placa para esta potência: de {@link #COMMAND_MIN} em 0% até 1 em 100% (o tiro da mão). */
    static double command(double power) {
        return COMMAND_MIN + (1 - COMMAND_MIN) * power;
    }

    /**
     * O empuxo (blocos/tick a cada tick) de uma bota nesta potência; `health` é o brilho da bobina dividido pelo comando
     * (1 = saudável; menos com a bateria fraca; 0 se a bobina não empurra).
     */
    static double thrust(double power, double health) {
        return THRUST_PER_PERCENT * power * 100 * health;
    }

    /** O comando do piloto: andar (1 = frente / esquerda), subir (espaço) e descer (Shift). */
    record Input(double forward, double strafe, boolean up, boolean down) {
        boolean any() {
            return forward != 0 || strafe != 0 || up || down;
        }
    }

    /** A velocidade depois deste tick, quanto do empuxo foi usado (0 a 1, os pulsos) e o giro do corpo (graus). */
    record Step(double vx, double vy, double vz, double throttle, double spin) {
        double speed() {
            return Math.sqrt(vx * vx + vy * vy + vz * vz);
        }
    }

    /**
     * Um tick de voo. `left` e `right` são o empuxo de cada bota; `v` é a velocidade agora; `look` é para onde o
     * jogador olha (vetor de tamanho 1); `yaw` é o giro dele (graus, como no jogo); `time` faz o tremor variar.
     */
    static Step step(double left, double right, double hands, double power, double[] v, double[] look, float yaw, Input input,
                     double time) {
        double total = left + right + hands;
        double vx = v[0], vy = v[1] - GRAVITY, vz = v[2];
        double hold = Math.min(total, GRAVITY), spare = total - hold;
        vy += hold;
        double rad = Math.toRadians(yaw);
        double lx = Math.cos(rad), lz = Math.sin(rad);
        // Para onde o piloto quer ir: W para onde olha, A/D para o lado, espaço para cima, Shift para baixo. Sem
        // comando, a velocidade desejada é zero (pairar parado).
        double dx = look[0] * input.forward() + lx * input.strafe();
        double dy = look[1] * input.forward() + (input.up() ? 1 : 0) - (input.down() ? 1 : 0);
        double dz = look[2] * input.forward() + lz * input.strafe();
        double size = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double cruise = cruiseSpeed(spare);
        // Shift é o comando de pouso e de voo reduzido: a velocidade fica baixa em qualquer potência (pousa sem bater).
        if (input.down()) cruise = Math.min(cruise, LANDING_SPEED);
        double now = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (input.forward() > 0 && spare > 0 && now > CRUISE_MIN) {
            // Voo rápido: a velocidade não é empurrada para o lado; ela gira em direção ao olhar (um pouco por tick,
            // menos quanto mais rápido) e mantém o embalo, como um avião. A rapidez vai para a de cruzeiro com o que
            // sobra do empuxo.
            double ax = look[0] + lx * input.strafe() * .5, ay = look[1] + (input.up() ? .35 : 0) - (input.down() ? .35 : 0);
            double az = look[2] + lz * input.strafe() * .5;
            double aimSize = Math.sqrt(ax * ax + ay * ay + az * az);
            double airflow = Circuit.clamp((now - .1) / .6, .15, 1);
            // As mãos (estabilizadores) deixam a curva mais firme.
            double angle = STEER * (hands > 0 ? HAND_STEER : 1) * airflow / (1 + now * .22);
            ax /= aimSize;
            ay /= aimSize;
            az /= aimSize;
            double[] dir = turn(vx / now, vy / now, vz / now, ax, ay, az, angle);
            vx = dir[0] * now;
            vy = dir[1] * now;
            vz = dir[2] * now;
            // A aceleração vai para onde o jogador olha (não para onde ele já ia): inteira quando ele já vai para lá e
            // só um terço para o lado (a curva continua sendo do giro, como avião). Passando da velocidade de
            // cruzeiro, o ar freia com o mesmo tanto.
            double gain = spare * RESPONSE;
            double along = Circuit.clamp(dir[0] * ax + dir[1] * ay + dir[2] * az, 0, 1);
            // Com Shift não acelera: só curva e freia até a velocidade de pouso.
            double push = input.down() ? 0 : gain * (.35 + .65 * along);
            vx += ax * push;
            vy += ay * push;
            vz += az * push;
            double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
            double brake = input.down() ? Math.max(gain, .12 + .08 * speed) : gain;
            double keep = speed > cruise ? Math.max(cruise, speed - brake) / speed : 1;
            vx *= keep;
            vy *= keep;
            vz *= keep;
            return finish(vx, vy, vz, left, right, hands, power, 1, lx, lz, time);
        }
        double wx = 0, wy = 0, wz = 0;
        if (size > 1e-6) {
            wx = dx / size * cruise;
            wy = dy / size * cruise;
            wz = dz / size * cruise;
        }
        // A velocidade persegue a desejada com a aceleração que sobra do empuxo: as curvas viram arcos, a arrancada e
        // a freada são suaves (lentas com pouca potência, rápidas com muita).
        double ex = wx - vx, ey = wy - vy, ez = wz - vz;
        double gap = Math.sqrt(ex * ex + ey * ey + ez * ez);
        double reach = spare * HOVER_RESPONSE;
        double take = gap > reach ? reach / gap : 1;
        // Perto do alvo chega devagarinho (sem tranco no fim).
        take *= gap > 1e-9 ? Math.min(1, .25 + gap / Circuit.clamp(cruise, .05, .3)) : 1;
        vx += ex * take;
        vy += ey * take;
        vz += ez * take;
        double used = total > 0 ? Math.min(1, (hold + gap * take) / total) : 0;
        return finish(vx, vy, vz, left, right, hands, power, used, lx, lz, time);
    }

    /** O fim de todo tick: desequilíbrio entre os pés, tremor da potência e o limite de velocidade. */
    private static Step finish(double vx, double vy, double vz, double left, double right, double hands, double power, double used, double lx,
                               double lz, double time) {
        double total = left + right + hands;
        // Um pé empurrando mais que o outro inclina o corpo para o lado fraco: escorrega para lá e gira (as mãos
        // corrigem boa parte).
        double feet = left + right;
        double imbalance = feet > 0 ? (right - left) / feet * (hands > 0 ? .4 : 1) : 0;
        double slide = imbalance * total * used * .3;
        vx += lx * slide;
        vz += lz * slide;
        double spin = imbalance * 6 * used;
        // Quanto mais potência, mais tremor: ondas lentas e suaves (sobrecarga treme de verdade).
        double shake = total * (.004 + .012 * Math.min(1, power / .15) + (power > 1 ? .05 * (power - 1) : 0)) * (hands > 0 ? .45 : 1);
        vx += shake * (Math.sin(time * .21) + .5 * Math.sin(time * .53));
        vz += shake * (Math.cos(time * .19) + .5 * Math.sin(time * .47 + 1));
        vy += shake * .4 * Math.sin(time * .29);
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (speed > MAX_SPEED) {
            vx *= MAX_SPEED / speed;
            vy *= MAX_SPEED / speed;
            vz *= MAX_SPEED / speed;
        }
        return new Step(vx, vy, vz, Circuit.clamp(used, 0, 1), spin);
    }

    /** A partir desta rapidez (blocos/tick) com W apertado, o voo vira cruzeiro (a velocidade gira em vez de ser empurrada). */
    static final double CRUISE_MIN = .35;
    /** Quanto a velocidade consegue girar por tick (radianos) com o ar fluindo bem, antes de descontar a rapidez. */
    static final double STEER = .11;

    /** Gira a direção `f` em direção a `aim` (os dois de tamanho 1) no máximo `angle` radianos. */
    static double[] turn(double fx, double fy, double fz, double ax, double ay, double az, double angle) {
        double dot = Circuit.clamp(fx * ax + fy * ay + fz * az, -1, 1);
        double wanted = Math.acos(dot);
        if (wanted < 1e-6) return new double[] {fx, fy, fz};
        double sx = ax - fx * dot, sy = ay - fy * dot, sz = az - fz * dot;
        double size = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (size < 1e-8) {
            // Mirando exatamente para trás: vira por cima.
            sx = 0;
            sy = 1;
            sz = 0;
            size = 1;
        }
        double a = Math.min(wanted, angle), c = Math.cos(a), n = Math.sin(a) / size;
        return new double[] {fx * c + sx * n, fy * c + sy * n, fz * c + sz * n};
    }

    /**
     * Quanto uma manopla empurra no voo comparada a uma bota (as palmas são estabilizadores: ajudam, mas o empuxo é
     * das botas) e quanto as mãos firmam as curvas.
     */
    static final double HAND_SHARE = .35, HAND_STEER = 1.35;

    /** Velocidade máxima (blocos/tick) com Shift apertado: uns 6 m/s, bem abaixo da de batida. */
    static final double LANDING_SPEED = .3;

    /** Que fração do empuxo que sobra vira mudança de velocidade por tick (o resto segura a direção). */
    static final double RESPONSE = .6;
    /** Pairando e manobrando devagar, o estabilizador usa quase todo o empuxo de sobra (segura até o coice das mãos). */
    static final double HOVER_RESPONSE = .9;

    /** A velocidade de cruzeiro com este empuxo de sobra (blocos/tick): cresce menos que o empuxo, até o máximo. */
    static double cruiseSpeed(double spare) {
        return spare <= 0 ? 0 : Math.min(MAX_SPEED, Math.pow(spare / DRAG, 1 / DRAG_POWER));
    }

    /** Dano (meios corações) de uma batida a esta velocidade; 0 se foi devagar. Rápido demais, mata. */
    static double crashDamage(double speed) {
        return speed <= CRASH_SPEED ? 0 : (speed - CRASH_SPEED) * 6;
    }

    /** Chance (0 a 1) de uma batida quebrar uma peça de um dos repulsores. */
    static double crashBreak(double speed) {
        return Circuit.clamp((speed - CRASH_SPEED) * .8, 0, 1);
    }
}
