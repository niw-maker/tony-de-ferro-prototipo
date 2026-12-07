package br.tonydeferro;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A pose do corpo inteiro no voo: o jogador gira como uma peça só em volta da cintura (0,9 bloco acima dos pés).
 * Pairando, fica em pé e só inclina um pouco para onde acelera; rápido, deita ao longo da velocidade e inclina para
 * dentro das curvas, como um avião. Cada ângulo anda numa mola com freio ({@link FlightSpring}), calculada por tick e
 * interpolada a cada quadro. O raio dos pés sai das solas calculadas com este mesmo giro.
 */
@Mod.EventBusSubscriber(modid = TonyDeFerro.ID, value = Dist.CLIENT)
public final class FlightPose {
    private FlightPose() {}

    /** Altura da cintura (o centro do giro). */
    static final double WAIST = .9;
    private static final double DT = .05;
    private static final Map<Integer, FlightPose.State> STATES = new HashMap<>();

    /** O que cada jogador lembra entre ticks. */
    static final class State {
        final FlightSpring pitch = new FlightSpring(), bank = new FlightSpring(), legs = new FlightSpring(), legSide = new FlightSpring();
        Vec3 last, velocity = Vec3.ZERO, acceleration = Vec3.ZERO;
        double headingYaw = Double.NaN, turnRate, weight, cruise;
        float legsO, legsNow, legSideO, legSideNow, pitchO, pitchNow, bankO, bankNow;
        final Quaternionf root = new Quaternionf(), rootO = new Quaternionf();
    }

    /** O jogador está voando com as botas (o próprio jogador sabe na hora; os outros, pelo servidor). */
    static boolean flying(Player player) {
        return player == Minecraft.getInstance().player ? FlightClient.flying() : RepulsorClient.bootCommand(player) > 0;
    }

    private static double wrap(double a) {
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            if (mc.level == null) STATES.clear();
            return;
        }
        STATES.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof Player));
        for (var player : mc.level.players()) {
            boolean flying = flying(player);
            var state = STATES.get(player.getId());
            if (state == null) {
                if (!flying) continue;
                state = new State();
                STATES.put(player.getId(), state);
            }
            step(state, player, flying);
        }
    }

    /** Um tick da pose: mede a velocidade e a aceleração pela posição e anda as molas até os alvos. */
    private static void step(State s, Player player, boolean flying) {
        Vec3 here = player.position();
        Vec3 velocity = s.last == null ? Vec3.ZERO : here.subtract(s.last);
        if (velocity.lengthSqr() > 12 * 12) velocity = s.velocity;
        s.last = here;
        // Aceleração suavizada (blocos/tick a cada tick), para a pose não tremer com o ruído da posição.
        s.acceleration = s.acceleration.lerp(velocity.subtract(s.velocity), .35);
        s.velocity = velocity;
        double speed = velocity.length();
        double horizontal = Math.hypot(velocity.x, velocity.z);
        float lookYaw = player.getYRot() * Mth.DEG_TO_RAD;
        if (Double.isNaN(s.headingYaw)) s.headingYaw = lookYaw;
        // Mirando com as mãos, o corpo fica de frente para o alvo (o coice só inclina para trás). Em cruzeiro (indo
        // para onde olha, rápido), o rumo segue a velocidade; fora disso, segue o olhar. Vira no máximo 24 graus por tick.
        boolean aiming = RepulsorClient.handsFiring(player) && (RepulsorClient.worn(player, Suit.Part.HAND_LEFT).getItem() instanceof RepulsorItem
                || RepulsorClient.worn(player, Suit.Part.HAND_RIGHT).getItem() instanceof RepulsorItem);
        var look = player.getLookAngle();
        double along = speed > 1e-6 ? velocity.dot(look) / speed : 0;
        boolean cruising = flying && !aiming && along > .5;
        double target = cruising && s.cruise > .3 && horizontal > Math.max(.06, speed * .1) ? Math.atan2(-velocity.x, velocity.z) : lookYaw;
        double turn = Mth.clamp(wrap(target - s.headingYaw), -Math.toRadians(24), Math.toRadians(24));
        s.headingYaw = wrap(s.headingYaw + turn);
        s.turnRate += (turn / DT - s.turnRate) * .3;
        s.weight += ((flying && !player.onGround() ? 1 : 0) - s.weight) * (1 - Math.exp(-DT * 10));
        s.cruise += ((cruising ? Circuit.clamp((speed - .2) / .35, 0, 1) : 0) - s.cruise) * (1 - Math.exp(-DT * 6));
        // Quanto da velocidade e da aceleração vão para a frente e para o lado do rumo (em m/s e m/s²).
        double fx = -Math.sin(s.headingYaw), fz = Math.cos(s.headingYaw), rx = -fz, rz = fx;
        double ahead = (velocity.x * fx + velocity.z * fz) * 20, push = (s.acceleration.x * fx + s.acceleration.z * fz) * 400;
        double sideways = (s.acceleration.x * rx + s.acceleration.z * rz) * 400;
        // Inclinação: pairando, uns graus para onde vai e acelera; rápido, ao longo da velocidade (deitado na
        // horizontal, quase em pé subindo, de cabeça para baixo mergulhando).
        double hover = Math.toRadians(Circuit.clamp(push * .45 + ahead * .9, -15, 14));
        double travel = Math.PI / 2 - Math.atan2(velocity.y, Math.max(horizontal, 1e-6));
        double pitchTarget = (hover + (travel - hover) * s.cruise) * s.weight;
        // Inclinação lateral: pairando, contra o empurrão para o lado; rápido, para dentro da curva.
        double blend = Circuit.clamp((speed * 20 - 4) / 20, 0, 1);
        double hoverBank = Math.toRadians(Circuit.clamp(-sideways * .3, -14, 14));
        double cruiseBank = Math.toRadians(Circuit.clamp((-sideways * .8 + Math.toDegrees(s.turnRate) * .55) * blend, -55, 55));
        double bankTarget = (hoverBank + (cruiseBank - hoverBank) * s.cruise) * s.weight;
        s.pitchO = s.pitchNow;
        s.bankO = s.bankNow;
        s.legsO = s.legsNow;
        s.legSideO = s.legSideNow;
        s.pitchNow = (float) s.pitch.step(pitchTarget, DT, 16, 1, Math.PI * .95);
        s.bankNow = (float) s.bank.step(bankTarget, DT, 14, .9, Math.toRadians(60));
        // As pernas atrasam com a inércia (vão para trás ao acelerar) e balançam um pouco antes de assentar.
        // Em cruzeiro as pernas ficam alinhadas com o corpo; o atraso aparece nas arrancadas e devagar.
        double trail = Math.toRadians(Circuit.clamp(push * .1 * (1 - s.cruise * .5) + ahead * .6 * (1 - s.cruise), -10, 20)) * s.weight;
        // As pernas balançam para fora das curvas pela inércia; rápido, quase nada (a inclinação do corpo já mostra a curva).
        double sway = 20 - 14 * s.cruise;
        double drift = Math.toRadians(Circuit.clamp(-sideways * .7 * (1 - s.cruise * .7), -sway, sway)) * s.weight;
        s.legsNow = (float) s.legs.step(trail, DT, 9, .65, Math.toRadians(30));
        s.legSideNow = (float) s.legSide.step(drift, DT, 8.5, .7, Math.toRadians(22));
        s.rootO.set(s.root);
        s.root.set(orientation(s.headingYaw, s.pitchNow, s.bankNow));
        if (s.weight < .001 && !flying) STATES.remove(player.getId());
    }

    /**
     * O giro do corpo no mundo: rumo, depois deitar para a frente (`pitch`) e inclinar em volta do comprimento do
     * corpo (`bank`, positivo = topo para a direita). Na base deste giro o jogador olha para +Z com o topo em +Y.
     */
    static Quaternionf orientation(double yaw, double pitch, double bank) {
        return new Quaternionf().rotationY((float) -yaw).rotateX((float) pitch).rotateY((float) -bank);
    }

    /** O giro do corpo agora (interpolado), ou null se ele não está girado pelo voo. */
    static Quaternionf root(Player player, float partial) {
        var s = STATES.get(player.getId());
        if (s == null || s.weight < .001) return null;
        return new Quaternionf(s.rootO).slerp(s.root, Mth.clamp(partial, 0, 1));
    }

    /** O quanto o jogador está em cruzeiro (0 = pairando, 1 = voando rápido para onde olha). */
    static double cruise(Player player) {
        var s = STATES.get(player.getId());
        return s == null ? 0 : s.cruise;
    }

    /** O quanto o voo comanda a pose (0 a 1). */
    static double weight(Player player) {
        var s = STATES.get(player.getId());
        return s == null ? 0 : s.weight;
    }

    /** A inclinação do corpo (radianos) agora, para a cabeça compensar. */
    static float pitch(Player player, float partial) {
        var s = STATES.get(player.getId());
        return s == null ? 0 : Mth.lerp(partial, s.pitchO, s.pitchNow) * (float) s.weight;
    }

    /** A inclinação lateral (radianos) agora, para a câmera acompanhar. */
    static float bank(Player player, float partial) {
        var s = STATES.get(player.getId());
        return s == null ? 0 : Mth.lerp(partial, s.bankO, s.bankNow) * (float) s.weight;
    }

    /** O atraso das pernas (para trás, radianos) e o desvio para o lado. */
    static float legs(Player player, float partial) {
        var s = STATES.get(player.getId());
        return s == null ? 0 : Mth.lerp(partial, s.legsO, s.legsNow);
    }

    static float legSide(Player player, float partial) {
        var s = STATES.get(player.getId());
        return s == null ? 0 : Mth.lerp(partial, s.legSideO, s.legSideNow);
    }

    /** Leva um ponto do corpo (base do giro: frente +Z, topo +Y, em blocos a partir dos pés) para o mundo. */
    static Vec3 world(Player player, float partial, Quaternionf root, double x, double y, double z) {
        var v = new Vector3f((float) x, (float) (y - WAIST), (float) z).rotate(root);
        return player.getPosition(partial).add(v.x, v.y + WAIST, v.z);
    }

    /** Um vetor do corpo levado para o mundo (só giro). */
    static Vec3 direction(Quaternionf root, double x, double y, double z) {
        var v = new Vector3f((float) x, (float) y, (float) z).rotate(root);
        return new Vec3(v.x, v.y, v.z);
    }

    /**
     * A sola de um pé e para onde o raio dela sai, no mundo. A perna gira no quadril (0,75 acima dos pés) pelo atraso
     * da inércia e pelo desvio para o lado; o pé direito fica em -X na base do giro.
     */
    static Vec3[] sole(Player player, float partial, boolean right) {
        var root = root(player, partial);
        if (root == null) {
            float yaw = Mth.lerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            root = orientation(yaw, 0, 0);
        }
        double back = legs(player, partial), out = legSide(player, partial);
        double side = right ? -.12 : .12;
        // A perna aponta para baixo, inclinada para trás (atraso) e para o lado (desvio: positivo vai para a direita do
        // jogador, que é -X na base do giro).
        double dx = -Math.sin(out), dy = -Math.cos(back) * Math.cos(out), dz = -Math.sin(back) * Math.cos(out);
        var dir = direction(root, dx, dy, dz).normalize();
        var hip = world(player, partial, root, side, .75, 0);
        return new Vec3[] {hip.add(dir.scale(.75)), dir};
    }

    /**
     * A palma da mão que mira e para onde o raio dela sai, no mundo: do ombro (1,375 acima dos pés, 0,31 para o lado),
     * o braço inteiro (0,7) na direção do olhar, com o mesmo giro do corpo.
     */
    static Vec3[] palm(Player player, float partial, boolean right) {
        var root = root(player, partial);
        if (root == null) {
            float yaw = Mth.lerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            root = orientation(yaw, 0, 0);
        }
        var look = player.getViewVector(partial);
        var shoulder = world(player, partial, root, right ? -.3125 : .3125, 1.375, 0);
        return new Vec3[] {shoulder.add(look.scale(.7)), look};
    }

    /**
     * A palma de um braço voando (sem mirar) e para onde sai o jato dela: ao longo do braço, do ombro para a mão
     * (para baixo pairando, para trás em cruzeiro), com o mesmo giro do corpo.
     */
    static Vec3[] palmJet(Player player, float partial, boolean right) {
        var root = root(player, partial);
        if (root == null) {
            float yaw = Mth.lerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            root = orientation(yaw, 0, 0);
        }
        var angles = FlightAnimation.armAngles(player, partial, right);
        double x = angles[0], z = angles[1];
        var dir = direction(root, -Math.sin(z), -Math.cos(x) * Math.cos(z), -Math.sin(x) * Math.cos(z)).normalize();
        var shoulder = world(player, partial, root, right ? -.3125 : .3125, 1.375, 0);
        return new Vec3[] {shoulder.add(dir.scale(.72)), dir};
    }

    /** Gira o desenho do jogador em volta da cintura pelo giro do voo (o jogo depois aplica o giro do corpo dele). */
    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        var root = root(player, event.getPartialTick());
        if (root == null) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        float bodyYaw = Mth.lerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
        pose.translate(0, WAIST, 0);
        pose.mulPose(root);
        // O jogo vai girar o corpo pelo yBodyRot; desfaz para o rumo do voo valer.
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(bodyYaw));
        pose.translate(0, -WAIST, 0);
        PUSHED.add(player.getId());
    }

    private static final java.util.Set<Integer> PUSHED = new java.util.HashSet<>();

    @SubscribeEvent
    public static void after(RenderPlayerEvent.Post event) {
        if (PUSHED.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }

    /**
     * Para onde o braço deve apontar (ângulos do modelo, x e y) para mirar na direção `look` do mundo, com o corpo
     * girado pelo voo (ou só pelo giro do corpo, sem voo).
     */
    static float[] aim(AbstractClientPlayer player, float partial, Vec3 look) {
        var root = root(player, partial);
        if (root == null) {
            float yaw = Mth.lerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            root = orientation(yaw, 0, 0);
        }
        var local = new Vector3f((float) look.x, (float) look.y, (float) look.z).rotate(new Quaternionf(root).conjugate());
        float pitch = (float) -Math.asin(Mth.clamp(local.y, -1, 1));
        float yaw = (float) Math.atan2(-local.x, local.z);
        return new float[] {-Mth.HALF_PI + pitch, yaw};
    }
}
