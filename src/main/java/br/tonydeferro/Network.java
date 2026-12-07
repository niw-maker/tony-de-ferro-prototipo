package br.tonydeferro;

import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Mensagens entre o servidor e o jogo do jogador. */
final class Network {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(TonyDeFerro.id("main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private Network() {}

    static void register() {
        CHANNEL.messageBuilder(OpenCloseUp.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenCloseUp::encode).decoder(OpenCloseUp::decode).consumerMainThread(OpenCloseUp::handle).add();
        CHANNEL.messageBuilder(BoardAction.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BoardAction::encode).decoder(BoardAction::decode).consumerMainThread(BoardAction::handle).add();
        CHANNEL.messageBuilder(SolderAction.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SolderAction::encode).decoder(SolderAction::decode).consumerMainThread(SolderAction::handle).add();
        CHANNEL.messageBuilder(WireAction.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder(WireAction::encode).decoder(WireAction::decode).consumerMainThread(WireAction::handle).add();
        CHANNEL.messageBuilder(SupplyAction.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SupplyAction::encode).decoder(SupplyAction::decode).consumerMainThread(SupplyAction::handle).add();
        CHANNEL.messageBuilder(ControlAction.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ControlAction::encode).decoder(ControlAction::decode).consumerMainThread(ControlAction::handle).add();
        CHANNEL.messageBuilder(SuitKey.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SuitKey::encode).decoder(SuitKey::decode).consumerMainThread(SuitKey::handle).add();
        CHANNEL.messageBuilder(SuitSync.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SuitSync::encode).decoder(SuitSync::decode).consumerMainThread(SuitSync::handle).add();
        CHANNEL.messageBuilder(FlightInput.class, 8, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FlightInput::encode).decoder(FlightInput::decode).consumerMainThread(FlightInput::handle).add();
        CHANNEL.messageBuilder(Crash.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Crash::encode).decoder(Crash::decode).consumerMainThread(Crash::handle).add();
    }

    /** O que o jogador fez num fio (as ações de {@link WireAction}). */
    enum WireOp { LAY, CUT, TRIM, REMOVE, STRIP, TUBE, SHRINK }

    /** Estende um fio novo de `a` até `b`. */
    static void layWire(BlockPos master, Assembly.Area area, Assembly.PinRef a, Assembly.PinRef b, boolean red) {
        CHANNEL.sendToServer(new WireAction(master, area.id(), WireOp.LAY.ordinal(), a.id(), b.id(), red ? 1 : 0, 0, 0));
    }

    /** Uma ação num fio que já existe; `end` é a ponta (0 ou 1) e `value`/`value2` dependem da ação. */
    static void wireAction(BlockPos master, Assembly.Area area, WireOp op, Wiring.Wire wire, int end, double value, double value2) {
        CHANNEL.sendToServer(new WireAction(master, area.id(), op.ordinal(), wire.a(), wire.b(), end, (float) value, (float) value2));
    }

    /**
     * Uma ação num fio. O tempo de desencapar e de encolher o tubo corre no jogo do jogador; o servidor confere o resto:
     * distância, copinhos acessíveis, a ferramenta no inventário (ou o soprador perto da mesa) e as regras de
     * {@link Wiring}. Fio e tubo termo-retrátil são gastos (o fio volta quando é tirado).
     */
    record WireAction(BlockPos master, String area, int op, String a, String b, int end, float value, float value2) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(master);
            buf.writeUtf(area);
            buf.writeVarInt(op);
            buf.writeUtf(a);
            buf.writeUtf(b);
            buf.writeVarInt(end);
            buf.writeFloat(value);
            buf.writeFloat(value2);
        }

        static WireAction decode(FriendlyByteBuf buf) {
            return new WireAction(buf.readBlockPos(), buf.readUtf(), buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readVarInt(),
                    buf.readFloat(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            var area = Assembly.area(this.area);
            var ops = WireOp.values();
            if (player == null || area == null || op < 0 || op >= ops.length || end < 0 || end > 1
                    || !Float.isFinite(value) || !Float.isFinite(value2)
                    || player.distanceToSqr(Vec3.atCenterOf(master)) > BoardAction.REACH * BoardAction.REACH
                    || !(player.level().getBlockEntity(master) instanceof WorkbenchBlockEntity bench)) return;
            var level = player.level();
            var installed = bench.installed().getOrDefault(area.id(), Set.of());
            var pads = bench.pads(area);
            var joints = bench.joints(area);
            boolean creative = player.getAbilities().instabuild;
            var kind = ops[op];
            if (kind == WireOp.LAY) {
                var ra = Assembly.pinRef(a);
                var rb = Assembly.pinRef(b);
                if (ra == null || rb == null || !usable(area, installed, pads, ra) || !usable(area, installed, pads, rb)) return;
                var step = Wiring.lay(bench.wires(area), ra, rb, end == 1);
                if (!step.ok() || !creative && !SolderAction.take(player, "copper_wire")) return;
                bench.setWire(area, null, step.wire());
                level.playSound(null, master, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, .4f, 1.6f);
                return;
            }
            var wire = bench.wire(area, a + ">" + b);
            var ref = wire == null ? null : Assembly.pinRef(wire.pin(end));
            if (ref == null || !usable(area, installed, pads, ref)) return;
            boolean soldered = joints.containsKey(wire.pin(end));
            Wiring.Step step;
            switch (kind) {
                case CUT, TRIM, REMOVE -> {
                    if (!creative && !SolderAction.has(player, "wire_cutter")) return;
                    step = kind == WireOp.CUT ? Wiring.cutReel(wire) : kind == WireOp.TRIM ? Wiring.trim(wire, end, soldered)
                            : Wiring.remove(wire, joints.containsKey(wire.a()), joints.containsKey(wire.b()));
                }
                case STRIP -> {
                    if (!creative && !SolderAction.has(player, "wire_stripper")) return;
                    step = Wiring.strip(wire, end, value, soldered);
                }
                case TUBE -> {
                    step = Wiring.tube(wire, end, soldered);
                    boolean newTube = step.ok() && wire.end(end).tube() == Wiring.Tube.NONE;
                    if (newTube && !creative && !SolderAction.take(player, "heat_shrink_tube")) return;
                }
                case SHRINK -> {
                    var state = level.getBlockState(master);
                    if (!(state.getBlock() instanceof WorkbenchBlock) || !WorkbenchBlock.equipmentNear(level, master,
                            state.getValue(WorkbenchBlock.FACING)).contains(EquipmentBlock.Kind.HEAT_GUN)) return;
                    step = Wiring.shrink(wire, end, value, value2);
                }
                default -> {
                    return;
                }
            }
            if (!step.ok()) return;
            boolean melted = bench.broken(area).contains(Overload.wire(wire));
            bench.setWire(area, wire.id(), step.wire());
            if (kind == WireOp.REMOVE && !creative && !melted) {
                var stack = WorkbenchBlockEntity.stack(TonyDeFerro.ID + ":copper_wire");
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
            if (kind == WireOp.CUT || kind == WireOp.TRIM || kind == WireOp.REMOVE) {
                level.playSound(null, master, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, .35f, 1.7f);
            } else if (kind == WireOp.TUBE) {
                level.playSound(null, master, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, .3f, 2f);
            }
        }

        /** O copinho existe neste membro e dá para mexer nele (a peça dele está montada e sem nada por cima). */
        static boolean usable(Assembly.Area area, Set<String> installed, Set<String> pads, Assembly.PinRef ref) {
            return Assembly.present(pads, ref.pad()) && Assembly.hostAccess(area, installed, ref.pad().host()).ok();
        }
    }

    /** Abre a tela do traje (`open`) ou avisa se a tecla de disparo das mãos está apertada (`fire`). */
    static void suitKey(boolean open, boolean fire) {
        CHANNEL.sendToServer(new SuitKey(open, fire));
    }

    record SuitKey(boolean open, boolean fire) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(open);
            buf.writeBoolean(fire);
        }

        static SuitKey decode(FriendlyByteBuf buf) {
            return new SuitKey(buf.readBoolean(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            if (player == null) return;
            if (open) {
                net.minecraftforge.network.NetworkHooks.openScreen(player, new net.minecraft.world.SimpleMenuProvider(
                        (id, inventory, who) -> new SuitMenu(id, inventory, new Suit.Container(player)),
                        net.minecraft.network.chat.Component.translatable("screen.tonydeferro.suit")));
            } else {
                Suit.setFiring(player, fire);
            }
        }
    }

    /** O voo do jogador: os pulsos das botas agora (0 = não está voando) e a potência escolhida. */
    static void flightInput(double throttle, double power) {
        CHANNEL.sendToServer(new FlightInput((float) throttle, (float) power));
    }

    record FlightInput(float throttle, float power) {
        void encode(FriendlyByteBuf buf) {
            buf.writeFloat(throttle);
            buf.writeFloat(power);
        }

        static FlightInput decode(FriendlyByteBuf buf) {
            return new FlightInput(buf.readFloat(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            if (player == null || !Float.isFinite(throttle) || !Float.isFinite(power)) return;
            Suit.setFlight(player, Circuit.clamp(throttle, 0, 1),
                    Circuit.clamp(power, Flight.POWERS[0], Flight.POWERS[Flight.POWERS.length - 1]));
        }
    }

    /** O jogador bateu voando a esta velocidade (blocos por tick). */
    static void crash(double speed) {
        CHANNEL.sendToServer(new Crash((float) speed));
    }

    record Crash(float speed) {
        void encode(FriendlyByteBuf buf) {
            buf.writeFloat(speed);
        }

        static Crash decode(FriendlyByteBuf buf) {
            return new Crash(buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            if (player == null || !Float.isFinite(speed)) return;
            Suit.crash(player, Circuit.clamp(speed, 0, 3));
        }
    }

    /** Manda o traje de `player` para ele e para quem o vê (ou só para `to`, quando não é null). */
    static void suitSync(ServerPlayer player, net.minecraft.world.item.ItemStack[] stacks, boolean firing, float boots, ServerPlayer to) {
        var message = new SuitSync(player.getId(), stacks.clone(), firing, boots);
        if (to != null) CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), message);
        else CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), message);
    }

    /** O traje de um jogador, se as mãos disparam e o comando das botas (0 = não está voando). */
    record SuitSync(int player, net.minecraft.world.item.ItemStack[] stacks, boolean firing, float boots) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeVarInt(stacks.length);
            for (var stack : stacks) buf.writeItem(stack);
            buf.writeBoolean(firing);
            buf.writeFloat(boots);
        }

        static SuitSync decode(FriendlyByteBuf buf) {
            int id = buf.readVarInt();
            var stacks = new net.minecraft.world.item.ItemStack[Math.min(buf.readVarInt(), 8)];
            for (int i = 0; i < stacks.length; i++) stacks[i] = buf.readItem();
            return new SuitSync(id, stacks, buf.readBoolean(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RepulsorClient.receive(player, stacks, firing, boots));
        }
    }

    /** O que o jogador fez no painel de testes (as ações de {@link ControlAction}). */
    enum ControlOp { THROTTLE, FIRE, STOP, PLUG, UNPLUG }

    /** Uma ação no painel de testes; `area` só conta para ligar o cabo, `throttle` só para mudar a potência. */
    static void control(BlockPos master, Assembly.Area area, ControlOp op, double throttle) {
        CHANNEL.sendToServer(new ControlAction(master, area.id(), (float) throttle, op.ordinal()));
    }

    /**
     * Uma ação no painel de testes. O servidor confere a distância, o painel perto da mesa e, para ligar o cabo, se o
     * conector de controle está encaixado e dá para alcançar.
     */
    record ControlAction(BlockPos master, String area, float throttle, int fire) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(master);
            buf.writeUtf(area);
            buf.writeFloat(throttle);
            buf.writeVarInt(fire + 1);
        }

        static ControlAction decode(FriendlyByteBuf buf) {
            return new ControlAction(buf.readBlockPos(), buf.readUtf(), buf.readFloat(), buf.readVarInt() - 1);
        }

        /** `fire` guarda a ação ({@link ControlOp}). */

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            var area = Assembly.area(this.area);
            if (player == null || area == null || !Float.isFinite(throttle)
                    || player.distanceToSqr(Vec3.atCenterOf(master)) > BoardAction.REACH * BoardAction.REACH
                    || !(player.level().getBlockEntity(master) instanceof WorkbenchBlockEntity bench)) return;
            var level = player.level();
            var state = level.getBlockState(master);
            if (!(state.getBlock() instanceof WorkbenchBlock) || !WorkbenchBlock.equipmentNear(level, master,
                    state.getValue(WorkbenchBlock.FACING)).contains(EquipmentBlock.Kind.TEST_CONSOLE)) return;
            var ops = ControlOp.values();
            if (fire < 0 || fire >= ops.length) return;
            var control = bench.control();
            switch (ops[fire]) {
                case THROTTLE -> control = control.set(throttle);
                case FIRE, STOP -> {
                    control = control.fire(ops[fire] == ControlOp.FIRE);
                    level.playSound(null, master, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, .5f, control.firing() ? 1.2f : .9f);
                }
                case PLUG -> {
                    var connector = Assembly.pad("connector_3");
                    var installed = bench.installed().getOrDefault(area.id(), Set.of());
                    if (!WireAction.usable(area, installed, bench.pads(area), new Assembly.PinRef(connector, 0))) return;
                    control = control.plug(area.id());
                    level.playSound(null, master, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .5f, 1.8f);
                }
                case UNPLUG -> {
                    control = control.unplug();
                    level.playSound(null, master, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, .5f, 1.8f);
                }
            }
            bench.setControl(control);
        }
    }

    /** O que o jogador fez na fonte de bancada (as ações de {@link SupplyAction}). */
    enum SupplyOp { CLIP_RED, CLIP_BLACK, UNCLIP, SET, POWER }

    /** Prende ou solta uma garra da fonte numa perninha. */
    static void supplyClip(BlockPos master, Assembly.Area area, SupplyOp op, Assembly.PinRef pin) {
        CHANNEL.sendToServer(new SupplyAction(master, area.id(), op.ordinal(), pin.id(), 0, 0));
    }

    /** Muda a tensão e o limite de corrente (SET) ou liga/desliga a saída (POWER, com `volts` > 0 para ligar). */
    static void supplySet(BlockPos master, SupplyOp op, double volts, double amps) {
        CHANNEL.sendToServer(new SupplyAction(master, "", op.ordinal(), "", (float) volts, (float) amps));
    }

    /**
     * Uma ação na fonte de bancada. O servidor confere a distância, a fonte perto da mesa e, para as garras, se a
     * perninha existe e dá para alcançar.
     */
    record SupplyAction(BlockPos master, String area, int op, String pin, float volts, float amps) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(master);
            buf.writeUtf(area);
            buf.writeVarInt(op);
            buf.writeUtf(pin);
            buf.writeFloat(volts);
            buf.writeFloat(amps);
        }

        static SupplyAction decode(FriendlyByteBuf buf) {
            return new SupplyAction(buf.readBlockPos(), buf.readUtf(), buf.readVarInt(), buf.readUtf(), buf.readFloat(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            var ops = SupplyOp.values();
            if (player == null || op < 0 || op >= ops.length || !Float.isFinite(volts) || !Float.isFinite(amps)
                    || player.distanceToSqr(Vec3.atCenterOf(master)) > BoardAction.REACH * BoardAction.REACH
                    || !(player.level().getBlockEntity(master) instanceof WorkbenchBlockEntity bench)) return;
            var level = player.level();
            var state = level.getBlockState(master);
            if (!(state.getBlock() instanceof WorkbenchBlock) || !WorkbenchBlock.equipmentNear(level, master,
                    state.getValue(WorkbenchBlock.FACING)).contains(EquipmentBlock.Kind.POWER_SUPPLY)) return;
            var supply = bench.supply();
            var kind = ops[op];
            switch (kind) {
                case SET -> bench.setSupply(supply.set(volts, amps));
                case POWER -> {
                    bench.setSupply(supply.power(volts > 0));
                    level.playSound(null, master, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, .4f, volts > 0 ? 1.4f : 1.1f);
                }
                default -> {
                    var area = Assembly.area(this.area);
                    var ref = Assembly.pinRef(pin);
                    if (area == null || ref == null) return;
                    var installed = bench.installed().getOrDefault(area.id(), Set.of());
                    if (kind == SupplyOp.UNCLIP) {
                        bench.setSupply(supply.unclip(ref.id()));
                    } else {
                        if (!WireAction.usable(area, installed, bench.pads(area), ref)) return;
                        bench.setSupply(supply.clip(area.id(), ref.id(), kind == SupplyOp.CLIP_RED));
                    }
                    level.playSound(null, master, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, .5f, 1.8f);
                }
            }
        }
    }

    /** O jogador terminou de mexer na solda de uma perninha (soldou, ressoldou ou sugou): manda o resultado. */
    static void solderAction(BlockPos master, Assembly.Area area, Assembly.PinRef ref, Soldering.Quality quality, double amount) {
        CHANNEL.sendToServer(new SolderAction(master, area.id(), ref.id(), quality.ordinal(), (float) amount));
    }

    /**
     * Resultado de uma solda. A física da solda roda no jogo do jogador (precisa responder a cada quadro); o servidor
     * confere o que dá para conferir: distância, componente encaixado e acessível, estação de solda perto da mesa,
     * estanho no inventário para pôr solda e sugador para tirar.
     */
    record SolderAction(BlockPos master, String area, String pin, int quality, float amount) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(master);
            buf.writeUtf(area);
            buf.writeUtf(pin);
            buf.writeVarInt(quality);
            buf.writeFloat(amount);
        }

        static SolderAction decode(FriendlyByteBuf buf) {
            return new SolderAction(buf.readBlockPos(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            var area = Assembly.area(this.area);
            var ref = Assembly.pinRef(pin);
            var qualities = Soldering.Quality.values();
            if (player == null || area == null || ref == null || quality < 0 || quality >= qualities.length
                    || !Float.isFinite(amount) || amount < 0 || amount > 5
                    || player.distanceToSqr(Vec3.atCenterOf(master)) > BoardAction.REACH * BoardAction.REACH
                    || !(player.level().getBlockEntity(master) instanceof WorkbenchBlockEntity bench)) return;
            var level = player.level();
            var installed = bench.installed().getOrDefault(area.id(), Set.of());
            if (!Assembly.present(bench.pads(area), ref.pad()) || !Assembly.hostAccess(area, installed, ref.pad().host()).ok()) return;
            var state = level.getBlockState(master);
            if (!(state.getBlock() instanceof WorkbenchBlock) || !WorkbenchBlock.equipmentNear(level, master,
                    state.getValue(WorkbenchBlock.FACING)).contains(EquipmentBlock.Kind.SOLDERING_STATION)) return;
            var old = bench.joints(area).get(ref.id());
            float before = old == null ? 0 : old.amount();
            var result = qualities[quality];
            if (!player.getAbilities().instabuild) {
                if (amount > before + 1e-3 && !has(player, "solder_wire")) return;
                if (amount < before - 1e-3 && !has(player, "desolder_pump")) return;
            }
            bench.setJoint(area, ref, amount <= .01f ? Soldering.Quality.NONE : result, amount);
        }

        static boolean has(ServerPlayer player, String item) {
            var id = TonyDeFerro.ID + ":" + item;
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (WorkbenchBlock.itemId(inventory.getItem(i)).equals(id)) return true;
            }
            return false;
        }

        /** Gasta um deste item do inventário; false se não tiver. */
        static boolean take(ServerPlayer player, String item) {
            var id = TonyDeFerro.ID + ":" + item;
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (WorkbenchBlock.itemId(inventory.getItem(i)).equals(id)) {
                    inventory.removeItem(i, 1);
                    return true;
                }
            }
            return false;
        }
    }

    /** O jogador quer encaixar (place=true) ou tirar um componente da placa de um membro. */
    static void boardAction(BlockPos master, Assembly.Area area, Assembly.Pad pad, boolean place) {
        CHANNEL.sendToServer(new BoardAction(master, area.id(), pad.id(), place));
    }

    /** Manda o jogo do jogador abrir a visão de perto de um membro da mesa. */
    static void openCloseUp(ServerPlayer player, BlockPos master, Assembly.Area area) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenCloseUp(master, area.id()));
    }

    record BoardAction(BlockPos master, String area, String pad, boolean place) {
        /** Distância máxima (em blocos) do jogador até a mesa para mexer na placa. */
        private static final double REACH = 8;

        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(master);
            buf.writeUtf(area);
            buf.writeUtf(pad);
            buf.writeBoolean(place);
        }

        static BoardAction decode(FriendlyByteBuf buf) {
            return new BoardAction(buf.readBlockPos(), buf.readUtf(), buf.readUtf(), buf.readBoolean());
        }

        /** Confere tudo de novo no servidor: o jogo do jogador só manda o pedido. */
        void handle(Supplier<NetworkEvent.Context> context) {
            var player = context.get().getSender();
            var area = Assembly.area(this.area);
            var pad = Assembly.pad(this.pad);
            if (player == null || area == null || pad == null
                    || player.distanceToSqr(Vec3.atCenterOf(master)) > REACH * REACH
                    || !(player.level().getBlockEntity(master) instanceof WorkbenchBlockEntity bench)) return;
            var installed = bench.installed().getOrDefault(area.id(), Set.of());
            var pads = bench.pads(area);
            var level = player.level();
            if (place) {
                if (!Assembly.canPlacePad(area, installed, pads, pad).ok()) return;
                if (!player.getAbilities().instabuild) {
                    var inventory = player.getInventory();
                    int slot = -1;
                    for (int i = 0; i < inventory.getContainerSize(); i++) {
                        if (WorkbenchBlock.itemId(inventory.getItem(i)).equals(pad.item())) {
                            slot = i;
                            break;
                        }
                    }
                    if (slot < 0) return;
                    inventory.removeItem(slot, 1);
                }
                bench.installPad(area, pad);
                level.playSound(null, master, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .5f, 1.9f);
            } else {
                if (!Assembly.canRemovePad(area, installed, pads, bench.joints(area).keySet(), bench.wiredPins(area), pad).ok()) return;
                boolean burnt = bench.broken(area).contains(pad.id());
                bench.removePad(area, pad);
                if (!burnt && !player.getAbilities().instabuild) {
                    var stack = WorkbenchBlockEntity.stack(pad.item());
                    if (!player.getInventory().add(stack)) player.drop(stack, false);
                }
                level.playSound(null, master, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, .5f, 1.7f);
            }
        }
    }

    record OpenCloseUp(BlockPos master, String area) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(master);
            buf.writeUtf(area);
        }

        static OpenCloseUp decode(FriendlyByteBuf buf) {
            return new OpenCloseUp(buf.readBlockPos(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            var area = Assembly.area(this.area);
            if (area != null) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CloseUp.open(master, area));
        }
    }
}
