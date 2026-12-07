package br.tonydeferro;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

/**
 * Os membros no voo, como camada da biblioteca playerAnimator (KosmX); o corpo inteiro é girado por {@link FlightPose}.
 * Pairando: braços para baixo e um pouco abertos, com as palmas para o chão (estabilizadores). Rápido: braços para
 * trás junto do corpo. As pernas atrasam com a inércia ({@link FlightPose#legs}). A cabeça compensa o corpo deitado
 * para continuar olhando à frente. A mão que dispara aponta para onde o jogador olha, descontando o giro do corpo.
 */
final class FlightAnimation implements IAnimation {
    /** O estado dos braços de cada jogador (voando e rápido, tick anterior e atual), para o jato das palmas. */
    private static final java.util.Map<Integer, float[]> ARMS = new java.util.HashMap<>();
    private final AbstractClientPlayer player;
    /** Tick anterior e atual: voando (0 a 1), rápido (0 a 1) e mira de cada braço (0 a 1). */
    private float fly, flyO, cruise, cruiseO, aimRight, aimRightO, aimLeft, aimLeftO;

    FlightAnimation(AbstractClientPlayer player) {
        this.player = player;
    }

    /** A mão deste lado tem manopla e está disparando. */
    private boolean aiming(Suit.Part part) {
        return RepulsorClient.handsFiring(player) && RepulsorClient.worn(player, part).getItem() instanceof RepulsorItem;
    }

    @Override
    public void tick() {
        flyO = fly;
        cruiseO = cruise;
        aimRightO = aimRight;
        aimLeftO = aimLeft;
        float weight = (float) FlightPose.weight(player);
        fly += (weight - fly) * .35f;
        // O cruzeiro vem da pose do corpo (que mede a velocidade direito; aqui a posição do tick anterior já foi atualizada).
        cruise += ((float) FlightPose.cruise(player) * weight - cruise) * .3f;
        aimRight += ((aiming(Suit.Part.HAND_RIGHT) ? 1 : 0) - aimRight) * .5f;
        aimLeft += ((aiming(Suit.Part.HAND_LEFT) ? 1 : 0) - aimLeft) * .5f;
        if (ARMS.size() > 64) ARMS.clear();
        ARMS.put(player.getId(), new float[] {flyO, fly, cruiseO, cruise});
    }

    /** Os ângulos do braço voando sem mirar (x = para trás, z = para fora, positivo no direito), como no desenho. */
    static float[] armAngles(net.minecraft.world.entity.player.Player player, float partial, boolean right) {
        var state = ARMS.get(player.getId());
        if (state == null) return new float[] {0, 0};
        float f = Mth.lerp(partial, state[0], state[1]), c = Mth.lerp(partial, state[2], state[3]);
        float sway = Mth.sin((player.tickCount + partial) * .11f);
        float side = right ? 1 : -1;
        return new float[] {f * Mth.lerp(c, .12f + sway * .05f, .25f), f * side * Mth.lerp(c, .38f, .03f)};
    }

    @Override
    public boolean isActive() {
        return fly > .01f || aimRight > .01f || aimLeft > .01f || FlightPose.weight(player) > .001 || aiming(Suit.Part.HAND_RIGHT)
                || aiming(Suit.Part.HAND_LEFT);
    }

    @Override
    public void setupAnim(float tickDelta) {}

    @Override
    public Vec3f get3DTransform(String part, TransformType type, float tickDelta, Vec3f original) {
        if (type != TransformType.ROTATION) return original;
        float f = Mth.lerp(tickDelta, flyO, fly);
        float c = Mth.lerp(tickDelta, cruiseO, cruise);
        float time = player.tickCount + tickDelta;
        float sway = Mth.sin(time * .11f);
        float legs = FlightPose.legs(player, tickDelta), side = FlightPose.legSide(player, tickDelta);
        return switch (part) {
            // O corpo deitado leva a cabeça junto: ela levanta para continuar olhando à frente.
            // Com o corpo deitado, a cabeça levanta para olhar à frente, mas só até onde o pescoço deixa (uns 50 graus).
            case "head" -> new Vec3f(Mth.clamp(original.getX() - FlightPose.pitch(player, tickDelta), -.9f, .8f),
                    original.getY() * (1 - .5f * c), original.getZ());
            case "rightArm", "leftArm" -> arm(part.equals("rightArm"), original, f, c, sway, tickDelta);
            case "rightLeg" -> leg(original, f, legs + sway * .05f * (1 - c), side + .05f);
            case "leftLeg" -> leg(original, f, legs - sway * .05f * (1 - c), side - .05f);
            default -> original;
        };
    }

    private Vec3f arm(boolean right, Vec3f original, float f, float c, float sway, float tickDelta) {
        float side = right ? 1 : -1;
        // Voando: braços para baixo e abertos (pairar) ou para trás junto do corpo (rápido).
        // Voando: braços para baixo e abertos com as palmas para o chão (pairar) ou junto do corpo com as palmas para
        // trás (rápido): as palmas são estabilizadores.
        float x = Mth.lerp(c, .12f + sway * .05f, .25f), z = side * Mth.lerp(c, .38f, .03f);
        var pose = new Vec3f(Mth.lerp(f, original.getX(), x), Mth.lerp(f, original.getY(), 0), Mth.lerp(f, original.getZ(), z));
        float aim = right ? Mth.lerp(tickDelta, aimRightO, aimRight) : Mth.lerp(tickDelta, aimLeftO, aimLeft);
        if (aim <= 0) return pose;
        // Mirando: o braço aponta para onde o jogador olha, no mundo, descontando o giro do corpo.
        var angles = FlightPose.aim(player, tickDelta, player.getViewVector(tickDelta));
        return new Vec3f(Mth.lerp(aim, pose.getX(), angles[0]), Mth.lerp(aim, pose.getY(), angles[1] - side * .1f),
                Mth.lerp(aim, pose.getZ(), 0));
    }

    /** A perna: para trás pela inércia (`back`) e para o lado (`out`, o mesmo sentido nas duas). */
    private static Vec3f leg(Vec3f original, float f, float back, float out) {
        return new Vec3f(Mth.lerp(f, original.getX(), back), Mth.lerp(f, original.getY(), 0), Mth.lerp(f, original.getZ(), out));
    }
}
