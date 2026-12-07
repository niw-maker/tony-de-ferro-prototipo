package br.tonydeferro;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * O voo com as botas no jogo do jogador (o movimento é dele, então é aqui que ele fica liso): no ar, segurar espaço
 * liga as botas; sem nada apertado elas pairam e freiam, espaço sobe, Shift desce e W voa para onde o jogador olha (A e
 * D para o lado). As teclas + e - mudam a potência (1% a 150%). O coice das mãos vestidas também sai daqui. O servidor
 * recebe a potência e se está voando para gastar a bateria, esquentar as peças e mostrar o raio aos outros.
 */
@Mod.EventBusSubscriber(modid = TonyDeFerro.ID, value = Dist.CLIENT)
public final class FlightClient {
    private FlightClient() {}

    private static boolean flying, wasFlying;
    private static int powerStep = java.util.Arrays.binarySearch(Flight.POWERS, Flight.POWER_DEFAULT);
    private static double throttle;
    /** O que foi mandado ao servidor por último (para só mandar quando muda). */
    private static double sentThrottle = -1, sentPower = -1;
    /** Velocidade logo antes de o jogo mover o jogador (para medir a batida) e se estava voando nos últimos ticks. */
    private static Vec3 before = Vec3.ZERO;
    private static int airborne;
    /** Ticks depois de uma batida em que outra não conta (a mesma parede encostada não bate de novo). */
    private static int calm;
    /** Quanto o campo de visão abre com a velocidade (vai e volta suavemente). */
    private static float wide;
    private static WindSound wind;

    /** O comando das botas do próprio jogador agora (0 = não estão empurrando). */
    static double command() {
        return flying && throttle > 0 ? Flight.command(power()) : 0;
    }

    static boolean flying() {
        return flying;
    }

    static double power() {
        return Flight.POWERS[powerStep];
    }

    static double throttle() {
        return throttle;
    }

    /** A filmagem automática escolhe a potência (o degrau mais perto). */
    static void reelPower(double power) {
        int best = 0;
        for (int i = 0; i < Flight.POWERS.length; i++) {
            if (Math.abs(Flight.POWERS[i] - power) < Math.abs(Flight.POWERS[best] - power)) best = i;
        }
        powerStep = best;
    }

    /** O empuxo desta bota na potência escolhida (0 se a bobina não empurra). */
    private static double thrust(Player player, ItemStack stack, Suit.Part part) {
        if (!(stack.getItem() instanceof RepulsorItem)) return 0;
        double command = Flight.command(power());
        var shot = RepulsorClient.shot(player, stack, part.name(), command);
        return shot == null ? 0 : Flight.thrust(power(), Math.min(1.2, shot.level() / command));
    }

    @SubscribeEvent
    public static void keys(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int old = powerStep;
        while (TonyDeFerroClient.POWER_UP_KEY.consumeClick()) powerStep++;
        while (TonyDeFerroClient.POWER_DOWN_KEY.consumeClick()) powerStep--;
        powerStep = Math.max(0, Math.min(Flight.POWERS.length - 1, powerStep));
        if (powerStep != old) {
            mc.player.displayClientMessage(Component.translatable("message.tonydeferro.flight.power", Math.round(power() * 100))
                    .withStyle(power() > 1 ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.AQUA), true);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (!(event.player instanceof LocalPlayer player) || player != Minecraft.getInstance().player) return;
        if (event.phase == TickEvent.Phase.START) fly(player);
        else land(player);
    }

    /** Antes do jogo mover o jogador: o empuxo das botas e o coice das mãos. */
    private static void fly(LocalPlayer player) {
        var left = RepulsorClient.worn(player, Suit.Part.FOOT_LEFT);
        var right = RepulsorClient.worn(player, Suit.Part.FOOT_RIGHT);
        boolean boots = left.getItem() instanceof RepulsorItem || right.getItem() instanceof RepulsorItem;
        // Com botas, o voo do criativo fica desligado: quem voa são elas.
        if (boots && !player.isSpectator() && player.getAbilities().flying) player.getAbilities().flying = false;
        var keys = player.input;
        // O comando: as teclas do jogador, ou o roteiro da filmagem automática.
        var command = FlightReel.active() ? FlightReel.input()
                : new Flight.Input(keys.forwardImpulse, keys.leftImpulse, keys.jumping, keys.shiftKeyDown);
        double thrustLeft = boots ? thrust(player, left, Suit.Part.FOOT_LEFT) : 0;
        double thrustRight = boots ? thrust(player, right, Suit.Part.FOOT_RIGHT) : 0;
        double total = thrustLeft + thrustRight;
        // As manoplas são estabilizadores: enquanto não atiram, as palmas empurram junto (menos que as botas).
        double hands = 0;
        if (boots && !RepulsorClient.handsFiring(player)) {
            hands = (thrust(player, RepulsorClient.worn(player, Suit.Part.HAND_LEFT), Suit.Part.HAND_LEFT)
                    + thrust(player, RepulsorClient.worn(player, Suit.Part.HAND_RIGHT), Suit.Part.HAND_RIGHT)) * Flight.HAND_SHARE;
        }
        if (!boots || player.onGround() || player.isInWater() || player.isPassenger() || player.isSpectator()) flying = false;
        else if (command.up() && total > 0) flying = true;
        // Na filmagem automática ninguém aperta espaço: no chão, o roteiro pula para decolar.
        if (FlightReel.active() && command.up() && player.onGround()) player.jumpFromGround();
        var velocity = player.getDeltaMovement();
        // Voando desde o tick anterior: desfaz o freio e a queda que o jogo aplicou depois de mover (no ar ele guarda
        // 91% da velocidade na horizontal e tira a gravidade na vertical), para o voo ter só a física das botas.
        if (flying && wasFlying) velocity = new Vec3(velocity.x / .91, velocity.y / .98 + Flight.GRAVITY, velocity.z / .91);
        throttle = 0;
        if (flying) {
            var look = player.getLookAngle();
            var step = Flight.step(thrustLeft, thrustRight, hands, power(), new double[] {velocity.x, velocity.y, velocity.z},
                    new double[] {look.x, look.y, look.z}, player.getYRot(), command, player.tickCount);
            velocity = new Vec3(step.vx(), step.vy(), step.vz());
            throttle = step.throttle();
            if (step.spin() != 0) player.setYRot(player.getYRot() + (float) step.spin());
            player.fallDistance = 0;
        }
        wasFlying = flying;
        camera(player, velocity);
        // O coice das mãos vestidas: empurra para o lado contrário de onde o raio vai.
        if (RepulsorClient.handsFiring(player)) {
            for (var part : new Suit.Part[] {Suit.Part.HAND_LEFT, Suit.Part.HAND_RIGHT}) {
                var stack = RepulsorClient.worn(player, part);
                if (!(stack.getItem() instanceof RepulsorItem)) continue;
                var shot = RepulsorClient.shot(player, stack, part.name(), 1);
                if (shot != null) velocity = velocity.add(part.mount.dir(player, 1).scale(-WornRepulsor.RECOIL_HAND * shot.level()));
            }
        }
        player.setDeltaMovement(velocity);
        before = velocity;
        airborne = flying ? 10 : Math.max(0, airborne - 1);
        double sendThrottle = Math.round(throttle * 20) / 20.0;
        if (sendThrottle != sentThrottle || power() != sentPower) {
            sentThrottle = sendThrottle;
            sentPower = power();
            Network.flightInput(sendThrottle, power());
        }
    }

    /**
     * A câmera acompanha o voo: inclina para dentro das curvas (mais quanto mais rápido) e o campo de visão abre com a
     * velocidade. Tudo vai e volta suavemente.
     */
    private static void camera(LocalPlayer player, Vec3 velocity) {
        double speed = velocity.length();
        float wideTarget = flying ? (float) Math.min(.3, Math.max(0, speed - .3) * .05) : 0;
        wide += (wideTarget - wide) * .1f;
        // O vento: um som em laço que cresce com a velocidade (o jogo tira quando ele termina).
        if (flying && (wind == null || wind.isStopped())) {
            wind = new WindSound(player);
            Minecraft.getInstance().getSoundManager().play(wind);
        }
    }

    /** A câmera inclina junto com o corpo nas curvas (metade do ângulo dele, para não enjoar). */
    @SubscribeEvent
    public static void roll(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        var player = Minecraft.getInstance().player;
        if (player == null || Minecraft.getInstance().getCameraEntity() != player || FlightReel.active()) return;
        float bank = FlightPose.bank(player, (float) event.getPartialTick());
        boolean front = Minecraft.getInstance().options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
        if (Math.abs(bank) > .001f) event.setRoll(event.getRoll() + (float) Math.toDegrees(bank) * .5f * (front ? -1 : 1));
    }

    /** O vento do voo: volume e tom crescem com a velocidade; some quando o jogador para de voar. */
    static final class WindSound extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        private final LocalPlayer player;

        WindSound(LocalPlayer player) {
            super(net.minecraft.sounds.SoundEvents.ELYTRA_FLYING, net.minecraft.sounds.SoundSource.PLAYERS,
                    net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            this.player = player;
            looping = true;
            delay = 0;
            volume = .0001f;
            relative = true;
        }

        @Override
        public void tick() {
            if (player.isRemoved() || (!flying && volume < .01f)) {
                stop();
                return;
            }
            double speed = player.position().subtract(player.xo, player.yo, player.zo).length();
            float target = flying ? (float) Circuit.clamp((speed - .2) / 3, 0, 1) * .9f : 0;
            volume += (target - volume) * .15f;
            pitch = (float) Circuit.clamp(.7 + speed * .08, .7, 1.4);
        }
    }

    @SubscribeEvent
    public static void fov(net.minecraftforge.client.event.ComputeFovModifierEvent event) {
        if (wide > .001f) event.setNewFovModifier(event.getNewFovModifier() * (1 + wide));
    }

    /** Depois de mover: bateu numa parede ou no chão rápido demais logo depois de voar? */
    private static void land(LocalPlayer player) {
        if (calm > 0) calm--;
        if (airborne == 0 || calm > 0) return;
        double horizontal = Math.hypot(before.x, before.z);
        double speed = 0;
        if (player.horizontalCollision) speed = horizontal;
        if (player.verticalCollision) speed = Math.max(speed, Math.abs(before.y));
        if (speed > Flight.CRASH_SPEED) {
            Network.crash(speed);
            airborne = 0;
            calm = 20;
        }
    }
}
