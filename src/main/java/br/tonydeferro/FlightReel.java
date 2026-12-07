package br.tonydeferro;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Filmagem automática do voo, só para conferir o visual (liga com a opção de Java `-Dtonydeferro.reel=true`, usada
 * no jogo de teste; no jogo normal não faz nada). Quando aparece o arquivo `reel/go.txt` (na pasta do jogo) com
 * "manobra ângulo", ela pilota o voo sozinha tick a tick (potência, comando e olhar), filma com uma câmera de cena que
 * acompanha o jogador (de lado, de trás, de frente ou de baixo) e salva um print por tick em
 * `screenshots/reel_<manobra>_<ângulo>_NNN.png`. No fim, escreve `reel/done.txt`.
 */
@Mod.EventBusSubscriber(modid = TonyDeFerro.ID, value = Dist.CLIENT)
public final class FlightReel {
    private FlightReel() {}

    private static final boolean ENABLED = Boolean.getBoolean("tonydeferro.reel");
    private static String take, view;
    private static int tick = -1, length;
    private static boolean capture;
    /** Para onde o jogador olhava no começo (as câmeras ficam presas a este rumo, não giram com ele). */
    private static float startYaw;
    private static Flight.Input input;
    private static boolean savedHideGui;
    private static net.minecraft.client.CameraType savedCamera;

    /** A filmagem está pilotando o voo agora. */
    static boolean active() {
        return take != null && tick >= 0;
    }

    /** O comando de voo da filmagem neste tick. */
    static Flight.Input input() {
        return input;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.START) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        // Nunca prende o mouse do Lucas.
        if (mc.mouseHandler.isMouseGrabbed()) mc.mouseHandler.releaseMouse();
        var dir = mc.gameDirectory.toPath().resolve("reel");
        if (take == null) {
            var go = dir.resolve("go.txt");
            if (!Files.exists(go)) return;
            try {
                var words = Files.readString(go).trim().split("\\s+");
                Files.delete(go);
                start(mc, words[0], words.length > 1 ? words[1] : "lado");
            } catch (Exception e) {
                System.out.println("REEL erro ao ler go.txt: " + e);
            }
            return;
        }
        tick++;
        if (tick >= length) {
            finish(mc, dir);
            return;
        }
        script(mc, take, tick);
        if (tick % 50 == 0) {
            System.out.println("REEL tick " + tick + " jogador " + mc.player.position());
        }
        capture = true;
    }

    private static void start(Minecraft mc, String name, String angle) {
        take = name;
        view = angle;
        tick = -1;
        length = switch (name) {
            case "decolar" -> 200;
            case "cruzeiro" -> 290;
            case "tiro" -> 120;
            case "pousar", "pousar10" -> 200;
            case "curvas" -> 260;
            default -> 100;
        };
        startYaw = mc.player.getYRot();
        input = new Flight.Input(0, 0, true, false);
        savedHideGui = mc.options.hideGui;
        mc.options.hideGui = true;
        savedCamera = mc.options.getCameraType();
        mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        place(mc);
        System.out.println("REEL começou " + name + " " + angle);
    }

    private static void finish(Minecraft mc, Path dir) {
        mc.options.setCameraType(savedCamera);
        mc.options.hideGui = savedHideGui;
        RepulsorClient.reelFire(false);
        System.out.println("REEL terminou " + take + " " + view + " (" + length + " quadros)");
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("done.txt"), take + " " + view);
        } catch (Exception e) {
            System.out.println("REEL erro ao escrever done.txt: " + e);
        }
        take = null;
        tick = -1;
        offset = null;
        input = null;
    }

    /** O roteiro de cada manobra: potência, comando e para onde olhar, tick a tick. */
    private static void script(Minecraft mc, String name, int t) {
        var p = mc.player;
        float yaw = p.getYRot(), pitch = p.getXRot();
        boolean fire = false;
        switch (name) {
            case "decolar" -> {
                // 2%: sobe, paira, anda devagar, freia e desce.
                FlightClient.reelPower(.02);
                pitch = 0;
                input = t < 40 ? new Flight.Input(0, 0, true, false) : t < 70 ? none() : t < 130 ? new Flight.Input(1, 0, false, false)
                        : t < 170 ? none() : new Flight.Input(0, 0, false, true);
            }
            case "cruzeiro" -> {
                // 10%: arranca reto, curva para a direita, para a esquerda, sobe, mergulha, nivela e freia.
                FlightClient.reelPower(t < 10 ? .02 : .1);
                input = t < 10 ? new Flight.Input(0, 0, true, false) : t < 240 ? new Flight.Input(1, 0, false, false) : none();
                if (t >= 70 && t < 130) yaw += 2.5f;
                else if (t >= 130 && t < 160) yaw -= 3f;
                pitch = t >= 160 && t < 185 ? Math.max(pitch - 3, -35) : t >= 185 && t < 215 ? Math.min(pitch + 4, 40)
                        : t >= 215 ? approach(pitch, 0, 4) : 0;
            }
            case "curvas" -> {
                // 3%: voo devagar fazendo zigue-zague e um círculo (curvas suaves de perto).
                FlightClient.reelPower(.03);
                input = t < 10 ? new Flight.Input(0, 0, true, false) : t < 230 ? new Flight.Input(1, 0, false, false) : none();
                pitch = 0;
                if (t >= 40 && t < 80) yaw += 3;
                else if (t >= 80 && t < 120) yaw -= 3;
                else if (t >= 130 && t < 220) yaw += 4;
            }
            case "pousar", "pousar10" -> {
                // Sobe um pouco e pousa segurando Shift (2% ou 10%); no fim, vem rápido para o chão com Shift e W.
                FlightClient.reelPower(name.equals("pousar") ? .02 : .1);
                input = t < 12 ? new Flight.Input(0, 0, true, false) : new Flight.Input(t >= 140 ? 1 : 0, 0, false, true);
                pitch = t >= 140 ? 45 : 0;
            }
            case "tiro" -> {
                // 2%: pairando, dispara as mãos olhando para a frente e depois para o lado e para baixo.
                FlightClient.reelPower(.02);
                input = t < 15 ? new Flight.Input(0, 0, true, false) : none();
                fire = t >= 30 && t < 110;
                if (t >= 60 && t < 80) yaw += 3;
                pitch = t >= 85 ? Math.min(pitch + 2, 30) : 0;
            }
            default -> input = none();
        }
        RepulsorClient.reelFire(fire);
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.setYHeadRot(yaw);
    }

    private static float approach(float from, float to, float step) {
        return from < to ? Math.min(from + step, to) : Math.max(from - step, to);
    }

    private static Flight.Input none() {
        return new Flight.Input(0, 0, false, false);
    }

    /** O lado de onde a câmera filma (preso ao rumo do começo, não gira com o jogador) e o olhar dela. */
    private static void place(Minecraft mc) {
        double rad = Math.toRadians(startYaw);
        var forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        var right = new Vec3(-forward.z, 0, forward.x);
        offset = switch (view) {
            case "tras" -> forward.scale(-4.5).add(0, 1.2, 0);
            case "frente" -> forward.scale(4.5).add(0, .6, 0);
            case "baixo" -> right.scale(1).add(0, -3.5, 0).add(forward.scale(.4));
            default -> right.scale(-4.5).add(0, .4, 0);
        };
        var look = offset.scale(-1);
        camYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        camPitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
    }

    @SubscribeEvent
    public static void camera(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        if (!ENABLED || take == null || offset == null) return;
        float t = (float) event.getPartialTick();
        // Presa à posição do jogador neste quadro (a mesma que o desenho usa), sempre do mesmo lado e à mesma distância.
        var player = Minecraft.getInstance().player;
        var off = offset;
        float yaw = camYaw, pitch = camPitch;
        if (view.equals("persegue")) {
            // Atrás do jogador, girando com o olhar dele (câmera de perseguição).
            float look = player.getViewYRot(t);
            double rad = Math.toRadians(look);
            off = new Vec3(Math.sin(rad) * 4.5, 1.1, -Math.cos(rad) * 4.5);
            yaw = look;
            pitch = (float) Math.toDegrees(Math.atan2(1.1, 4.5));
        }
        var at = player.getPosition(t).add(0, FlightPose.WAIST, 0).add(off);
        event.setYaw(yaw);
        event.setPitch(pitch);
        event.setRoll(0);
        try {
            if (setPosition == null) {
                setPosition = net.minecraft.client.Camera.class.getDeclaredMethod("setPosition", Vec3.class);
                setPosition.setAccessible(true);
            }
            setPosition.invoke(event.getCamera(), at);
        } catch (ReflectiveOperationException e) {
            System.out.println("REEL câmera: " + e);
        }
    }

    private static java.lang.reflect.Method setPosition;
    private static Vec3 offset;
    private static float camYaw, camPitch;

    @SubscribeEvent
    public static void rendered(TickEvent.RenderTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END || !capture || take == null) return;
        capture = false;
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, String.format("reel_%s_%s_%03d.png", take, view, tick), mc.getMainRenderTarget(), msg -> {});
    }
}
