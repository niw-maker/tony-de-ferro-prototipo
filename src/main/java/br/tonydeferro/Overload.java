package br.tonydeferro;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * O que acontece quando o jogador exagera na fonte (ou liga algo errado), sem nada do Minecraft (testado com JUnit).
 * É um jogo, não um laboratório: os limites são generosos para o uso normal e cruéis com o exagero.
 *
 * <p>Cada peça acumula calor enquanto passa do limite e esfria devagar quando volta ao normal; com o calor cheio, ela
 * queima e para de funcionar até ser trocada:
 * <ul>
 *   <li>bobina: potência acima de {@link #COIL_SAFE_W} (um pouco acima de 100%); quanto mais, mais rápido;</li>
 *   <li>chip: entrada acima de {@link #CHIP_MAX_IN}, ou tensão entrando pela saída da placa (uma fonte ligada nela);</li>
 *   <li>capacitor: tensão acima de {@link #CAP_MAX} nas perninhas (estufa e estoura);</li>
 *   <li>fio: corrente acima de {@link #WIRE_MAX_A} (a capa derrete e o fio abre);</li>
 *   <li>bateria: corrente acima de {@link #BATTERY_MAX_A}, num curto (estufa e para de dar tensão);</li>
 *   <li>chip ligado ao contrário (+ e − trocados na entrada da placa).</li>
 * </ul>
 * Ids das peças: "coil", "chip", "cap_1" a "cap_4", "battery" e "wire:<id do fio>".
 */
final class Overload {
    static final double COIL_SAFE_W = 60, CHIP_MAX_IN = 20, CAP_MAX = 25, WIRE_MAX_A = 10, BATTERY_MAX_A = 30, CHIP_REVERSE = 2;
    /** Quanto o calor cai por tick fora do limite (de 1, cheio, até 0 em uns 5 segundos). */
    static final double COOL = .01;
    /** Calor a partir do qual a peça já mostra que está sofrendo (brilho alaranjado, fumaça). */
    static final double HOT = .35;

    static final List<String> CAPS = List.of("cap_1", "cap_2", "cap_3", "cap_4");

    private final Map<String, Double> heat = new HashMap<>();

    /** O id de um fio para o calor e para a lista de queimados. */
    static String wire(Wiring.Wire wire) {
        return "wire:" + wire.id();
    }

    /** Calor de uma peça agora (0 a 1). */
    double heat(String part) {
        return heat.getOrDefault(part, 0.0);
    }

    Map<String, Double> heats() {
        return heat;
    }

    /** Nada mais quente (dá para esquecer este membro). */
    boolean cold() {
        return heat.isEmpty();
    }

    /** Um tick: esquenta o que passou do limite, esfria o resto; devolve as peças que queimaram agora. */
    List<String> tick(Circuit.Limb limb, Circuit.Result result) {
        var stress = stress(limb, result);
        var burnt = new ArrayList<String>();
        for (var part : new ArrayList<>(heat.keySet())) if (!stress.containsKey(part)) stress.put(part, 0.0);
        stress.forEach((part, add) -> {
            double now = Math.max(0, heat(part) + add - COOL);
            if (now >= 1) {
                burnt.add(part);
                heat.remove(part);
            } else if (now <= 0) {
                heat.remove(part);
            } else {
                heat.put(part, now);
            }
        });
        return burnt;
    }

    /** Quanto calor cada peça ganha neste tick (antes de esfriar). */
    static Map<String, Double> stress(Circuit.Limb limb, Circuit.Result result) {
        var stress = new HashMap<String, Double>();
        if (limb.installed().contains(Assembly.COIL_SLOT) && !limb.broken("coil")) {
            double watts = result.coilVolts() * result.coilVolts() / Circuit.COIL_R;
            // 75 W (15 V) queima em uns 10 s; 133 W (20 V) em 2 s; 300 W (30 V) em menos de 1 s.
            if (watts > COIL_SAFE_W) stress.put("coil", (watts - COIL_SAFE_W) / 3000 + COOL);
        }
        var pads = limb.pads();
        if (pads.contains("chip") && !limb.broken("chip")) {
            double vin = result.between("chip#0", "chip#2"), vout = result.between("chip#1", "chip#2");
            double add = 0;
            if (vin > CHIP_MAX_IN) add += (vin - CHIP_MAX_IN) / 15;
            // Ligado ao contrário: o chip não aguenta tensão negativa na entrada.
            if (vin < -CHIP_REVERSE) add += (-vin - CHIP_REVERSE) / 10;
            // Tensão entrando pela saída: o chip não foi feito para isso.
            double back = vout - Math.max(result.chipSetpoint(), 0) - 1.5;
            if (back > 0 && vout > 3) add += back / 30;
            if (add > 0) stress.put("chip", add + COOL);
        }
        for (var cap : CAPS) {
            if (!pads.contains(cap) || limb.broken(cap)) continue;
            double volts = Math.abs(result.between(cap + "#0", cap + "#1"));
            if (volts > CAP_MAX) stress.put(cap, (volts - CAP_MAX) / 8 + COOL);
        }
        if (!limb.broken(Assembly.BATTERY_SLOT) && Math.abs(result.batteryAmps()) > BATTERY_MAX_A) {
            // Curto na bateria: 60 A estufa em uns 3 s; um curto franco (centenas de ampères), quase na hora.
            stress.put(Assembly.BATTERY_SLOT, (Math.abs(result.batteryAmps()) - BATTERY_MAX_A) / 400 + COOL);
        }
        for (var wire : limb.wires()) {
            var id = wire(wire);
            if (limb.broken(id)) continue;
            double amps = Math.abs(result.between("wire:" + wire.id() + "#0", "wire:" + wire.id() + "#1")) / Circuit.WIRE_R;
            if (amps > WIRE_MAX_A) stress.put(id, (amps - WIRE_MAX_A) / 150 + COOL);
        }
        return stress;
    }

    /** Onde fica uma peça (coordenadas da mesa): para a fumaça e as faíscas. */
    static double[] where(Assembly.Area area, Circuit.Limb limb, String part) {
        if (part.equals("coil") || part.equals(Assembly.BATTERY_SLOT)) return center(area.place(area.project().slot(part).box()));
        if (part.startsWith("wire:")) {
            for (var wire : limb.wires()) {
                if (!wire(wire).equals(part)) continue;
                var a = Wiring.cup(area, Assembly.pinRef(wire.a()));
                var b = Wiring.cup(area, Assembly.pinRef(wire.b()));
                return new double[] {(a[0] + b[0]) / 2, Math.max(a[1], b[1]) + 1, (a[2] + b[2]) / 2};
            }
            return null;
        }
        var pad = Assembly.pad(part);
        return pad == null ? null : center(Assembly.onHost(area, pad.host(), pad.box()));
    }

    private static double[] center(Assembly.Box b) {
        return new double[] {(b.minX() + b.maxX()) / 2, b.maxY(), (b.minZ() + b.maxZ()) / 2};
    }
}
