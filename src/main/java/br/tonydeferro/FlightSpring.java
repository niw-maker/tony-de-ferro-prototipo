package br.tonydeferro;

/**
 * Uma mola com freio (oscilador harmônico amortecido) para um ângulo da pose: em vez de ir em linha reta até o alvo,
 * o ângulo acelera, chega e assenta como algo com peso. `omega` é a rapidez (rad/s) e `damping` o freio (1 = chega sem
 * passar do alvo; menos que 1 = passa um pouco e volta). O passo usa a solução exata, então não explode com passos
 * grandes.
 */
final class FlightSpring {
    private double angle, rate;

    double value() {
        return angle;
    }

    void reset() {
        angle = rate = 0;
    }

    double step(double target, double seconds, double omega, double damping, double bound) {
        if (!Double.isFinite(target) || seconds <= 0) return angle;
        target = Circuit.clamp(target, -bound, bound);
        double x = angle - target, v = rate;
        if (damping < .999) {
            double a = omega * damping, w = omega * Math.sqrt(1 - damping * damping);
            double e = Math.exp(-a * seconds), c = Math.cos(w * seconds), s = Math.sin(w * seconds);
            double b = (v + a * x) / w;
            angle = target + e * (x * c + b * s);
            rate = e * (v * c - (a * b + w * x) * s);
        } else {
            double e = Math.exp(-omega * seconds), b = v + omega * x;
            angle = target + (x + b * seconds) * e;
            rate = (v - omega * b * seconds) * e;
        }
        if (Math.abs(angle) > bound) {
            angle = Circuit.clamp(angle, -bound, bound);
            rate = 0;
        }
        return angle;
    }
}
