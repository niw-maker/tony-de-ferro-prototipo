package br.tonydeferro;

import static br.tonydeferro.WorkbenchRenderer.FULL_BRIGHT;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * O repulsor no corpo, no jogo do jogador: o traje de cada jogador (recebido do servidor), as teclas do traje, as
 * manoplas nos antebraços e as botas nas pernas, o raio saindo das mãos ou dos pés de quem está disparando e a carga
 * das baterias na tela. O circuito é resolvido aqui também, só para mostrar (quem fere e gasta é o servidor).
 */
@Mod.EventBusSubscriber(modid = TonyDeFerro.ID, value = Dist.CLIENT)
public final class RepulsorClient {
    private RepulsorClient() {}

    /** O traje de cada jogador visível (pelo id da entidade) e se as mãos dele estão disparando. */
    private static final Map<Integer, ItemStack[]> SUITS = new HashMap<>();
    private static final Map<Integer, Boolean> FIRING = new HashMap<>();
    /** O comando das botas de cada jogador visível (0 = não está voando). */
    private static final Map<Integer, Float> BOOTS = new HashMap<>();
    private static boolean fireDown;

    static void receive(int player, ItemStack[] stacks, boolean firing, float boots) {
        SUITS.put(player, stacks);
        FIRING.put(player, firing);
        BOOTS.put(player, boots);
    }

    /** O comando das botas deste jogador agora (o próprio jogador sabe na hora; os outros, pelo servidor). */
    static double bootCommand(Player player) {
        return player == Minecraft.getInstance().player ? FlightClient.command() : BOOTS.getOrDefault(player.getId(), 0f);
    }

    /** O que este jogador veste num lugar do traje (vazio se nada). */
    static ItemStack worn(Player player, Suit.Part part) {
        var stacks = SUITS.get(player.getId());
        return stacks == null || part.ordinal() >= stacks.length ? ItemStack.EMPTY : stacks[part.ordinal()];
    }

    /** A filmagem automática aperta e solta a tecla de disparo. */
    static void reelFire(boolean down) {
        if (down == fireDown) return;
        fireDown = down;
        Network.suitKey(false, down);
    }

    /** As mãos deste jogador estão disparando (o próprio jogador usa a tecla na hora, sem esperar o servidor). */
    static boolean handsFiring(Player player) {
        return player == Minecraft.getInstance().player ? fireDown : FIRING.getOrDefault(player.getId(), false);
    }

    @SubscribeEvent
    public static void keys(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) {
            SUITS.clear();
            FIRING.clear();
            BOOTS.clear();
            return;
        }
        while (TonyDeFerroClient.SUIT_KEY.consumeClick()) Network.suitKey(true, false);
        boolean down = TonyDeFerroClient.FIRE_KEY.isDown() && mc.screen == null;
        if (FlightReel.active()) down = fireDown;
        if (down != fireDown) {
            fireDown = down;
            Network.suitKey(false, down);
        }
    }

    private record Cached(long time, Firing.Shot shot) {}

    private static final Map<String, Cached> SHOTS = new HashMap<>();

    /**
     * O raio que este repulsor solta com este comando na placa (null = nenhum), resolvido no máximo uma vez por tick.
     */
    static Firing.Shot shot(Player player, ItemStack stack, String where, double command) {
        long time = player.level().getGameTime();
        var key = player.getId() + ":" + where + ":" + command;
        var cached = SHOTS.get(key);
        if (cached != null && cached.time == time) return cached.shot;
        if (SHOTS.size() > 128) SHOTS.clear();
        var limb = RepulsorItem.limb(stack, command);
        var result = Circuit.solve(limb, null, RepulsorItem.area(stack).id(), time);
        var shot = Firing.shot(Circuit.coil(limb, result.coilVolts()));
        SHOTS.put(key, new Cached(time, shot));
        return shot;
    }

    @SubscribeEvent
    public static void beams(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        var out = buffers.getBuffer(SmokeRenderType.GLOW);
        var pose = event.getPoseStack();
        float partial = event.getPartialTick();
        float time = mc.level.getGameTime() + partial;
        boolean any = false;
        for (var player : mc.level.players()) {
            if (player.distanceToSqr(camera) > 96 * 96) continue;
            // Segurado na mão.
            for (var hand : InteractionHand.values()) {
                var stack = player.getItemInHand(hand);
                if (!(stack.getItem() instanceof RepulsorItem item) || item.boot) continue;
                boolean trigger = player.isUsingItem() && player.getUseItem() == stack;
                var shot = shot(player, stack, hand.name(), trigger ? 1 : Circuit.STANDBY);
                if (shot == null) continue;
                var mount = WornRepulsor.Mount.held(hand);
                beam(pose, out, mount.origin(player, partial), mount.dir(player, partial), shot, camera, time);
                any = true;
            }
            // Vestido no traje.
            for (var part : Suit.Part.values()) {
                var stack = worn(player, part);
                if (!(stack.getItem() instanceof RepulsorItem)) continue;
                double boots = bootCommand(player);
                boolean firing = !part.mount.foot() && handsFiring(player);
                double command = firing ? 1 : boots > 0 ? boots : Circuit.STANDBY;
                var shot = shot(player, stack, part.name(), command);
                if (shot == null) continue;
                var origin = part.mount.origin(player, partial);
                var dir = part.mount.dir(player, partial);
                if (firing) {
                    // O raio das mãos sai da palma, na ponta do braço que mira.
                    var palm = FlightPose.palm(player, partial, part == Suit.Part.HAND_RIGHT);
                    origin = palm[0];
                    dir = palm[1];
                } else if (!part.mount.foot() && boots > 0) {
                    // Voando, as palmas estabilizam: jato curto ao longo do braço.
                    var palm = FlightPose.palmJet(player, partial, part == Suit.Part.HAND_RIGHT);
                    origin = palm[0];
                    dir = palm[1];
                    shot = new Firing.Shot(shot.level(), Math.min(shot.reach(), .5 + .9 * shot.level()), shot.damage());
                }
                if (part.mount.foot()) {
                    // O raio sai sempre da sola, ao longo da perna, com o mesmo giro que desenha o corpo.
                    var sole = FlightPose.sole(player, partial, part == Suit.Part.FOOT_RIGHT);
                    origin = sole[0];
                    dir = sole[1];
                    // Nas botas o empuxo é um jato curto saindo da sola (o raio longo é o tiro das mãos).
                    shot = new Firing.Shot(shot.level(), Math.min(shot.reach(), JET_MIN + JET_GAIN * shot.level()), shot.damage());
                }
                beam(pose, out, origin, dir, shot, camera, time);
                any = true;
            }
        }
        if (any) buffers.endBatch(SmokeRenderType.GLOW);
    }

    /** Comprimento (blocos) do jato das botas: um pouco mais longo com mais brilho. */
    static final double JET_MIN = .8, JET_GAIN = 1.4;

    /** O raio em coordenadas do mundo: núcleo branco e halo azul. */
    private static void beam(PoseStack pose, VertexConsumer out, Vec3 origin, Vec3 dir, Firing.Shot shot, Vec3 camera, float time) {
        var from = origin.subtract(camera).scale(16);
        var to = origin.add(dir.scale(shot.reach())).subtract(camera).scale(16);
        double wobble = .9 + .1 * Math.sin(time * 1.9);
        var points = List.of(new double[] {from.x, from.y, from.z}, new double[] {to.x, to.y, to.z});
        WireRenderer.tube(pose, out, points, .35 * wobble, 0xE8FCFF, .9f, FULL_BRIGHT, 0, false);
        WireRenderer.tube(pose, out, points, 1.1 * wobble * Math.min(1.6, shot.level()), 0x7FE8FF, .28f, FULL_BRIGHT, 0, false);
    }

    /** A carga dos repulsores (vestidos e segurados), embaixo à esquerda da barra. */
    @SubscribeEvent
    public static void hud(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        var stacks = new ArrayList<ItemStack>();
        for (var part : Suit.Part.values()) stacks.add(worn(player, part));
        stacks.add(player.getOffhandItem());
        stacks.add(player.getMainHandItem());
        var graphics = event.getGuiGraphics();
        int y = event.getWindow().getGuiScaledHeight() - 14;
        for (var stack : stacks) {
            if (!(stack.getItem() instanceof RepulsorItem)) continue;
            var limb = RepulsorItem.limb(stack, Circuit.STANDBY);
            int percent = (int) Math.ceil(limb.charge() * 100);
            boolean dead = !limb.installed().contains(Assembly.BATTERY_SLOT) || limb.broken(Assembly.BATTERY_SLOT);
            var line = Component.translatable("screen.tonydeferro.hud.repulsor",
                    Component.translatable("area.tonydeferro." + RepulsorItem.area(stack).id()), dead ? "—" : percent + "%");
            graphics.drawString(mc.font, line, 6, y, dead ? 0xFF6050 : percent > 50 ? 0x60E070 : percent > 15 ? 0xF0C040 : 0xFF6050);
            y -= 11;
        }
        // Com botas: a potência escolhida (vermelha acima de 100%) e os pulsos do estabilizador enquanto voa.
        if (worn(player, Suit.Part.FOOT_LEFT).getItem() instanceof RepulsorItem || worn(player, Suit.Part.FOOT_RIGHT).getItem() instanceof RepulsorItem) {
            int power = (int) Math.round(FlightClient.power() * 100);
            var line = FlightClient.flying()
                    ? Component.translatable("screen.tonydeferro.hud.flying", power, (int) Math.round(FlightClient.throttle() * 100))
                    : Component.translatable("screen.tonydeferro.hud.boots", power);
            graphics.drawString(mc.font, line, 6, y, power > 100 ? 0xFF6050 : 0x7FE8FF);
        }
    }

    /** A manopla vestida também aparece no braço em primeira pessoa (a mão vazia mostra o braço do jogador). */
    @SubscribeEvent
    public static void firstPersonArm(RenderArmEvent event) {
        var player = event.getPlayer();
        var part = event.getArm() == HumanoidArm.RIGHT ? Suit.Part.HAND_RIGHT : Suit.Part.HAND_LEFT;
        var stack = worn(player, part);
        if (!(stack.getItem() instanceof RepulsorItem)) return;
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        var arm = event.getArm() == HumanoidArm.RIGHT ? renderer.getModel().rightArm : renderer.getModel().leftArm;
        var pose = event.getPoseStack();
        pose.pushPose();
        float xRot = arm.xRot;
        arm.xRot = 0;
        arm.translateAndRotate(pose);
        arm.xRot = xRot;
        gauntlet(pose, event.getMultiBufferSource(), event.getPackedLight(), stack, event.getArm() == HumanoidArm.RIGHT, false);
        pose.popPose();
    }

    /** Cor das cintas de metal que prendem o repulsor de teste no braço e na perna. */

    /**
     * O repulsor de mão vestido: o membro montado exatamente como está na mesa (o projeto que o jogador fez, com tudo à
     * mostra). O braço encaixa nas presilhas, os componentes ficam nas costas do antebraço e a bobina com o repulsor fica
     * na mão. No espaço do braço do modelo: do ombro para baixo, 12 pixels; o braço vai de -3 a 1 (direito) ou de -1 a 3
     * (esquerdo) em X, e as costas ficam em +Z.
     */
    static void gauntlet(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack, boolean right, boolean slim) {
        double x1 = right ? (slim ? -2 : -3) : -1, x2 = right ? 1 : (slim ? 2 : 3);
        mount(pose, buffers, light, stack, (x1 + x2) / 2, (x2 - x1) / 2, 90);
    }

    /**
     * O repulsor de pé vestido: a canela encaixa nas presilhas, os componentes ficam na frente dela e a bobina com o
     * repulsor fica na sola. No espaço da perna do modelo: do quadril para baixo, 12 pixels; a frente fica em -Z.
     */
    static void boot(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack) {
        mount(pose, buffers, light, stack, 0, 2, -90);
    }

    /**
     * Prende o membro no braço ou na perna: o X da mesa (do cotovelo ou joelho para a ponta) desce pelo membro do corpo,
     * do alto até a mão ou a sola; o eixo das presilhas ({@link Assembly#LIMB_AXIS}) fica no eixo dele, e o alto das
     * peças vai para o lado `turn` (90 = costas do braço, -90 = frente da perna). O corte é ampliado até as presilhas
     * vestirem o membro do corpo (meia largura `half`), e o comprimento até a ponta chegar na mão ou na sola.
     */
    private static void mount(PoseStack pose, MultiBufferSource buffers, int light, ItemStack stack, double cx, double half, int turn) {
        var area = RepulsorItem.area(stack);
        var limb = RepulsorItem.limb(stack, Circuit.STANDBY);
        var b = LimbModel.bounds(area, limb);
        if (b == null) return;
        var housing = area.place(area.project().housing().box());
        // Por dentro, o anel mede (eixo - tampo - metal) para cima e para baixo, e (largura / 2 - metal) para os lados.
        double inside = Math.min(Assembly.LIMB_AXIS - housing.minY(), (housing.maxZ() - housing.minZ()) / 2) - Assembly.RING_WALL;
        float across = (float) ((half + .15) / inside), along = (float) (12.6 / (b.maxX() - b.minX()));
        pose.pushPose();
        pose.translate(cx / 16, 0, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(turn));
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
        pose.scale(along, across, across);
        pose.translate(-b.minX() / 16, -Assembly.LIMB_AXIS / 16, -(housing.minZ() + housing.maxZ()) / 32);
        LimbModel.draw(pose, buffers, light, area, limb);
        pose.popPose();
    }

    /** O traje desenhado no corpo do jogador: manoplas nos antebraços e botas nas pernas. */
    static final class SuitLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private final boolean slim;

        SuitLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
            super(parent);
            this.slim = slim;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                           float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            var model = getParentModel();
            var handRight = worn(player, Suit.Part.HAND_RIGHT);
            var handLeft = worn(player, Suit.Part.HAND_LEFT);
            var footRight = worn(player, Suit.Part.FOOT_RIGHT);
            var footLeft = worn(player, Suit.Part.FOOT_LEFT);
            draw(pose, model.rightArm, handRight, () -> gauntlet(pose, buffers, light, handRight, true, slim));
            draw(pose, model.leftArm, handLeft, () -> gauntlet(pose, buffers, light, handLeft, false, slim));
            draw(pose, model.rightLeg, footRight, () -> boot(pose, buffers, light, footRight));
            draw(pose, model.leftLeg, footLeft, () -> boot(pose, buffers, light, footLeft));
        }

        private static void draw(PoseStack pose, ModelPart part, ItemStack stack, Runnable drawing) {
            if (!(stack.getItem() instanceof RepulsorItem)) return;
            pose.pushPose();
            part.translateAndRotate(pose);
            drawing.run();
            pose.popPose();
        }
    }
}
