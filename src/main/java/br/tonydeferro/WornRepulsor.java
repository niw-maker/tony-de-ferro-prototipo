package br.tonydeferro;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * O repulsor no corpo, no servidor: a cada tick resolve o circuito guardado no item, esquenta e queima o que passar do
 * limite, descarrega a bateria e, se a bobina empurra, dispara o raio (para onde o jogador olha, na mão; para baixo, no
 * pé), com o coice empurrando o jogador para o lado contrário.
 */
final class WornRepulsor {
    /** Coice por tick para cada 1 de brilho: a mão empurra o jogador para trás; o pé, para cima (contra a gravidade). */
    static final double RECOIL_HAND = .05, RECOIL_FOOT = .1;

    private WornRepulsor() {}

    /** O que cada repulsor vestido lembra entre ticks (calor, corrente acumulada, se já estava disparando). */
    private static final class State {
        final Overload overload = new Overload();
        double amps;
        long tick = -1;
        boolean firing;
    }

    private static final Map<String, State> STATES = new HashMap<>();

    /** Onde o repulsor está: segurado na mão (principal ou secundária) ou vestido no traje (mão ou pé de um lado). */
    enum Mount {
        MAIN_HAND, OFF_HAND, HAND_LEFT, HAND_RIGHT, FOOT_LEFT, FOOT_RIGHT;

        boolean foot() {
            return this == FOOT_LEFT || this == FOOT_RIGHT;
        }

        static Mount held(InteractionHand hand) {
            return hand == InteractionHand.MAIN_HAND ? MAIN_HAND : OFF_HAND;
        }

        /** O lado do corpo: 1 = direita do jogador, -1 = esquerda. */
        int side(net.minecraft.world.entity.player.Player player) {
            boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
            return switch (this) {
                case MAIN_HAND -> rightMain ? 1 : -1;
                case OFF_HAND -> rightMain ? -1 : 1;
                case HAND_RIGHT, FOOT_RIGHT -> 1;
                case HAND_LEFT, FOOT_LEFT -> -1;
            };
        }

        /** De onde sai o raio: da mão (na altura do peito, do lado dela) ou da sola do pé. */
        Vec3 origin(net.minecraft.world.entity.player.Player player, float partial) {
            var look = player.getViewVector(partial);
            var right = look.cross(new Vec3(0, 1, 0)).normalize();
            if (foot()) return player.getPosition(partial).add(right.scale(.12 * side(player))).add(0, .1, 0);
            return player.getEyePosition(partial).add(look.scale(.5)).add(right.scale(.35 * side(player))).add(0, -.25, 0);
        }

        /** Para onde vai o raio: para onde o jogador olha (mão) ou para baixo (pé). */
        Vec3 dir(net.minecraft.world.entity.player.Player player, float partial) {
            return foot() ? new Vec3(0, -1, 0) : player.getViewVector(partial);
        }
    }

    /** Segurado na mão: dispara em 100% com o botão apertado e fica em espera sem ele. */
    static void tick(ServerPlayer player, ItemStack stack, Mount mount, boolean trigger) {
        tick(player, stack, mount, trigger ? 1 : Circuit.STANDBY);
    }

    /**
     * Um tick do repulsor em `mount` com este comando na placa. O coice do repulsor vestido (mãos e botas) é feito no
     * jogo do próprio jogador, junto com o voo, para o movimento ficar liso; aqui só o segurado na mão empurra.
     */
    static void tick(ServerPlayer player, ItemStack stack, Mount mount, double command) {
        var level = (ServerLevel) player.level();
        long time = level.getGameTime();
        var state = STATES.computeIfAbsent(player.getUUID() + ":" + mount.name(), k -> new State());
        if (state.tick == time) return;
        state.tick = time;
        var area = RepulsorItem.area(stack);
        var limb = RepulsorItem.limb(stack, command);
        var result = Circuit.solve(limb, null, area.id(), time);
        for (var part : state.overload.tick(limb, result)) burn(player, stack, part);
        if (limb.installed().contains(Assembly.BATTERY_SLOT) && !limb.broken(Assembly.BATTERY_SLOT)) {
            state.amps += result.batteryAmps();
            // A carga muda devagar: grava no item uma vez por segundo (cada gravação manda o item de novo ao jogador).
            if (time % 20 == 0) {
                var tag = RepulsorItem.limbTag(stack);
                tag.putDouble("charge", Firing.drain(limb.charge(), state.amps));
                state.amps = 0;
            }
        }
        var shot = Firing.shot(Circuit.coil(limb, result.coilVolts()));
        if (shot == null) {
            state.firing = false;
            return;
        }
        var origin = mount.origin(player, 1);
        var dir = mount.dir(player, 1);
        if (!state.firing) level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1, 1.6f);
        state.firing = true;
        if (time % 20 == 0) level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1, 1.8f);
        Beam.strike(level, origin, dir, shot, time, player);
        if (mount == Mount.MAIN_HAND || mount == Mount.OFF_HAND) {
            var kick = dir.scale(-RECOIL_HAND * shot.level());
            player.push(kick.x, kick.y, kick.z);
            player.hurtMarked = true;
        }
        if (mount.foot()) player.fallDistance = 0;
    }

    /** Uma peça do repulsor vestido queimou: marca no item, estala e avisa. */
    private static void burn(ServerPlayer player, ItemStack stack, String part) {
        var tag = RepulsorItem.limbTag(stack);
        var list = tag.getList("broken", 8);
        list.add(StringTag.valueOf(part));
        tag.put("broken", list);
        String kind = part.equals("coil") || part.equals("chip") || part.equals(Assembly.BATTERY_SLOT) ? part
                : part.startsWith("wire:") ? "wire" : "cap";
        player.displayClientMessage(Component.translatable("message.tonydeferro.burn." + kind).withStyle(ChatFormatting.RED), true);
        player.level().playSound(null, player.getX(), player.getY() + 1, player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, .7f, .8f);
    }

    /** O jogador saiu: esquece os repulsores dele. */
    static void forget(ServerPlayer player) {
        STATES.keySet().removeIf(key -> key.startsWith(player.getUUID() + ":"));
    }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = TonyDeFerro.ID)
    public static final class Events {
        private Events() {}

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) forget(player);
        }
    }
}
