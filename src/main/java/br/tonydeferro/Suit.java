package br.tonydeferro;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * O traje do Homem de Ferro do jogador: um lugar para cada membro (mãos e pés, cada lado separado). Fica salvo com o
 * jogador, é mostrado aos outros jogadores e, a cada tick, faz os repulsores vestidos trabalharem (os das mãos disparam
 * enquanto o jogador segura a tecla de disparo).
 */
final class Suit {
    /** Os lugares do traje, na ordem da tela; cada um aceita só o repulsor que saiu da área de mesmo nome. */
    enum Part {
        HAND_RIGHT("hand_right", WornRepulsor.Mount.HAND_RIGHT), HAND_LEFT("hand_left", WornRepulsor.Mount.HAND_LEFT),
        FOOT_RIGHT("foot_right", WornRepulsor.Mount.FOOT_RIGHT), FOOT_LEFT("foot_left", WornRepulsor.Mount.FOOT_LEFT);

        final String area;
        final WornRepulsor.Mount mount;

        Part(String area, WornRepulsor.Mount mount) {
            this.area = area;
            this.mount = mount;
        }

        /** O repulsor serve neste lugar (o vazio também serve: é tirar). */
        boolean fits(ItemStack stack) {
            return stack.isEmpty() || stack.getItem() instanceof RepulsorItem && RepulsorItem.area(stack).id().equals(area);
        }

        static Part of(ItemStack stack) {
            if (!(stack.getItem() instanceof RepulsorItem)) return null;
            var area = RepulsorItem.area(stack).id();
            for (var part : values()) if (part.area.equals(area)) return part;
            return null;
        }
    }

    private static final String KEY = "tonydeferro_suit";
    private static final Map<UUID, ItemStack[]> WORN = new HashMap<>();
    private static final Map<UUID, Boolean> FIRING = new HashMap<>();
    /** O voo de cada jogador: pulsos das botas (0 = no chão ou caindo) e a potência. */
    private static final Map<UUID, double[]> FLIGHT = new HashMap<>();
    /** Marca no jogador: fomos nós que deixamos ele ficar no ar (para devolver como estava ao tirar as botas). */
    private static final String AIR_KEY = "tonydeferro_air";
    /** Quando cada jogador bateu por último (uma batida por segundo, no máximo). */
    private static final Map<UUID, Long> CRASHED = new HashMap<>();

    private Suit() {}

    /** O que o jogador está vestindo (no servidor; carregado do jogador na primeira vez). */
    static ItemStack[] of(ServerPlayer player) {
        return WORN.computeIfAbsent(player.getUUID(), id -> load(player));
    }

    private static ItemStack[] load(Player player) {
        var tag = player.getPersistentData().getCompound(KEY);
        var stacks = new ItemStack[Part.values().length];
        for (var part : Part.values()) {
            var stack = ItemStack.of(tag.getCompound(part.name()));
            stacks[part.ordinal()] = part.fits(stack) ? stack : ItemStack.EMPTY;
        }
        return stacks;
    }

    /** Grava o traje no jogador (vai junto quando o mundo é salvo). */
    static void save(ServerPlayer player) {
        var tag = new CompoundTag();
        var stacks = of(player);
        for (var part : Part.values()) {
            if (!stacks[part.ordinal()].isEmpty()) tag.put(part.name(), stacks[part.ordinal()].save(new CompoundTag()));
        }
        player.getPersistentData().put(KEY, tag);
    }

    /** Veste o repulsor no lugar do lado dele e devolve o que estava lá (ou nada). */
    static ItemStack wear(ServerPlayer player, ItemStack stack) {
        var part = Part.of(stack);
        if (part == null) return stack;
        var stacks = of(player);
        var old = stacks[part.ordinal()];
        stacks[part.ordinal()] = stack.copy();
        save(player);
        sync(player);
        return old;
    }

    static void setFiring(ServerPlayer player, boolean firing) {
        if (FIRING.getOrDefault(player.getUUID(), false) == firing) return;
        FIRING.put(player.getUUID(), firing);
        sync(player);
    }

    /** O voo mudou: pulsos das botas e potência (manda para os outros só quando começa, para ou muda a potência). */
    static void setFlight(ServerPlayer player, double throttle, double power) {
        var old = FLIGHT.put(player.getUUID(), new double[] {throttle, power});
        if (old == null || (old[0] > 0) != (throttle > 0) || old[1] != power) sync(player);
    }

    /** O comando que a placa das botas recebe agora, pela potência escolhida (0 = não estão empurrando). */
    static float boots(ServerPlayer player) {
        var flight = FLIGHT.get(player.getUUID());
        return flight == null || flight[0] <= 0 ? 0 : (float) Flight.command(flight[1]);
    }

    /**
     * O jogador bateu voando: machuca conforme a velocidade e pode quebrar uma peça de um repulsor vestido (a bobina, o
     * chip, a bateria ou um fio).
     */
    static void crash(ServerPlayer player, double speed) {
        var stacks = of(player);
        boolean boots = false;
        for (var part : Part.values()) boots |= part.mount.foot() && stacks[part.ordinal()].getItem() instanceof RepulsorItem;
        if (!boots) return;
        double damage = Flight.crashDamage(speed);
        if (damage <= 0) return;
        long now = player.level().getGameTime();
        Long last = CRASHED.put(player.getUUID(), now);
        if (last != null && now - last < 20) return;
        player.hurt(player.damageSources().flyIntoWall(), (float) damage);
        var random = player.getRandom();
        if (random.nextDouble() >= Flight.crashBreak(speed)) return;
        var worn = new java.util.ArrayList<ItemStack>();
        for (var stack : stacks) if (stack.getItem() instanceof RepulsorItem) worn.add(stack);
        var stack = worn.get(random.nextInt(worn.size()));
        var limb = RepulsorItem.limb(stack, Circuit.STANDBY);
        var parts = new java.util.ArrayList<String>();
        for (var id : java.util.List.of(Assembly.COIL_SLOT, "chip", Assembly.BATTERY_SLOT)) {
            if (limb.installed().contains(id) && !limb.broken(id)) parts.add(id);
        }
        for (var wire : limb.wires()) if (!limb.broken(Overload.wire(wire))) parts.add(Overload.wire(wire));
        if (parts.isEmpty()) return;
        var broken = parts.get(random.nextInt(parts.size()));
        var tag = RepulsorItem.limbTag(stack);
        var list = tag.getList("broken", 8);
        list.add(net.minecraft.nbt.StringTag.valueOf(broken));
        tag.put("broken", list);
        String kind = broken.startsWith("wire:") ? "wire" : broken;
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.tonydeferro.crash." + kind,
                net.minecraft.network.chat.Component.translatable("area.tonydeferro." + RepulsorItem.area(stack).id()))
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        player.level().playSound(null, player.getX(), player.getY() + 1, player.getZ(),
                net.minecraft.sounds.SoundEvents.ANVIL_LAND, net.minecraft.sounds.SoundSource.PLAYERS, .6f, 1.4f);
        save(player);
        sync(player);
    }

    /**
     * Com botas, o jogador pode ficar no ar sem o servidor achar que é trapaça (a mesma permissão do voo do criativo,
     * que o jogo dele desliga a cada tick para o voo ser só o das botas). Sem botas, devolve como estava.
     */
    private static void allowAir(ServerPlayer player, boolean boots) {
        var abilities = player.getAbilities();
        var data = player.getPersistentData();
        boolean special = player.isCreative() || player.isSpectator();
        if (boots && !special && !abilities.mayfly) {
            abilities.mayfly = true;
            data.putBoolean(AIR_KEY, true);
            player.onUpdateAbilities();
        } else if ((!boots || special) && data.getBoolean(AIR_KEY)) {
            data.remove(AIR_KEY);
            if (!special) {
                abilities.mayfly = false;
                abilities.flying = false;
                player.onUpdateAbilities();
            }
        }
        if (boots && !player.isSpectator() && abilities.flying) {
            abilities.flying = false;
            player.onUpdateAbilities();
        }
    }

    /** Manda o traje (e se as mãos estão disparando) para o próprio jogador e para quem está vendo ele. */
    static void sync(ServerPlayer player) {
        Network.suitSync(player, of(player), FIRING.getOrDefault(player.getUUID(), false), boots(player), null);
    }

    /** A tela do traje usa um baú de 4 lugares que grava no traje a cada mudança. */
    static final class Container extends SimpleContainer {
        private final ServerPlayer player;
        /** Enquanto enche os lugares ao abrir, não grava (cada setItem avisa "mudou" com o traje ainda pela metade). */
        private boolean loading = true;

        Container(ServerPlayer player) {
            super(Part.values().length);
            this.player = player;
            var stacks = of(player);
            for (int i = 0; i < stacks.length; i++) setItem(i, stacks[i].copy());
            loading = false;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (loading) return;
            var stacks = of(player);
            for (int i = 0; i < stacks.length; i++) stacks[i] = getItem(i).copy();
            save(player);
            sync(player);
        }
    }

    @Mod.EventBusSubscriber(modid = TonyDeFerro.ID)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void tick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
            var stacks = of(player);
            boolean firing = FIRING.getOrDefault(player.getUUID(), false);
            float boots = boots(player);
            boolean worn = false, feet = false;
            for (var part : Part.values()) {
                var stack = stacks[part.ordinal()];
                if (!(stack.getItem() instanceof RepulsorItem)) continue;
                worn = true;
                feet |= part.mount.foot();
                // As mãos disparam em 100% com a tecla; as botas trabalham na potência escolhida enquanto voa.
                double command = firing && !part.mount.foot() ? 1 : boots > 0 ? boots : Circuit.STANDBY;
                WornRepulsor.tick(player, stack, part.mount, command);
            }
            allowAir(player, feet);
            // Voando, quem segura a queda são as botas (até nos pulsos fracos do pairar).
            if (boots > 0) player.fallDistance = 0;
            // A carga e as peças queimadas mudam dentro dos itens: grava e mostra uma vez por segundo.
            if (worn && player.tickCount % 20 == 0) {
                save(player);
                sync(player);
            }
        }

        @SubscribeEvent
        public static void login(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) sync(player);
        }

        @SubscribeEvent
        public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            save(player);
            WORN.remove(player.getUUID());
            FIRING.remove(player.getUUID());
            FLIGHT.remove(player.getUUID());
            CRASHED.remove(player.getUUID());
        }

        /** Quem começa a ver outro jogador recebe o traje dele. */
        @SubscribeEvent
        public static void tracking(PlayerEvent.StartTracking event) {
            if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
                Network.suitSync(target, of(target), FIRING.getOrDefault(target.getUUID(), false), boots(target), watcher);
            }
        }

        /** O traje continua com o jogador depois de morrer ou voltar do End. */
        @SubscribeEvent
        public static void clone(PlayerEvent.Clone event) {
            var old = event.getOriginal().getPersistentData();
            if (old.contains(KEY)) event.getEntity().getPersistentData().put(KEY, old.getCompound(KEY).copy());
        }
    }
}
