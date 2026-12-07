package br.tonydeferro;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Visão de perto de um membro da mesa: a câmera sai dos olhos do jogador e voa até o membro, gira em volta dele
 * arrastando o mouse, aproxima com a roda e destaca a peça embaixo do cursor. Clicar numa peça leva a câmera
 * ainda mais perto dela. Embaixo fica a bandeja de componentes: escolhido um, ele flutua no cursor e encaixa
 * nas ilhas da placa de controle ou na ponta da bateria. À esquerda ficam as ferramentas: o ferro esquenta a perninha
 * com o botão esquerdo segurado, e o espaço alimenta o estanho (ou aciona o sugador); o rolo estende um fio de um
 * copinho a outro, e o alicate, o desencapador, o tubo termo-retrátil e o soprador trabalham nas pontas do fio.
 * O multímetro (M) encosta as pontas em duas perninhas e mede; as garras da fonte de bancada (F) prendem nelas.
 * Esc volta um passo (da ferramenta, da peça para o membro, do membro para os olhos).
 * A câmera é uma entidade invisível (Marker) que só existe no jogo do jogador.
 */
public final class CloseUp extends Screen {
    /** Duração do voo da câmera, em ticks (20 por segundo). */
    private static final int FLIGHT_TICKS = 14;
    private static final double MIN_DISTANCE = .22, MAX_DISTANCE = 2.6, LIMB_DISTANCE = 1.25, PART_DISTANCE = .45;
    /** Longe disso (em blocos) da mesa, a visão fecha sozinha. */
    private static final double RANGE = 8;
    /** Arrastar mais que isso (pixels) é girar a câmera, não clicar. */
    private static final double CLICK_SLOP = 4;
    private static final int TRAY_SLOT = 22, MESSAGE_TICKS = 70, PANEL_W = 168;
    /** Barra de ferramentas na esquerda: as de solda, a esponja, as de fio e as de medir. */
    private static final int TOOLBAR_X = 8, TOOLBAR_SLOT = 22, TOOLBAR_SIZE = 13, SPONGE = 3, MULTIMETER = 10, CLIPS = 11, CABLE = 12;
    /** Painéis da direita: estação de solda, fonte de bancada e multímetro, um embaixo do outro. */
    private static final int STATION_Y = 30, STATION_H = 60, SUPPLY_H = 72, CONSOLE_H = 56, METER_H = 72, PANEL_GAP = 6;
    private static final Locale BR = Locale.forLanguageTag("pt-BR");

    /** Ferramentas da barra da esquerda. A esponja (atalho 4) não é ferramenta: é um botão que limpa a ponta na hora. */
    enum Tool {
        /** Ferro de solda: o espaço alimenta o estanho. */
        SOLDER("solder_wire"),
        /** Ferro de solda com o sugador: o espaço suga o estanho derretido. */
        PUMP("desolder_pump"),
        /** Fluxo: clicar numa perninha passa fluxo nela. */
        FLUX("solder_flux"),
        /** Rolos de fio vermelho e preto: clicar no copinho de saída e depois no de chegada. */
        WIRE_RED("copper_wire"),
        WIRE_BLACK("copper_wire"),
        /** Alicate de corte: corta o fio do rolo, apara a ponta ou tira o fio. */
        CUTTER("wire_cutter"),
        /** Desencapador: segurando o botão esquerdo na ponta, puxa a capa. */
        STRIPPER("wire_stripper"),
        /** Tubo termo-retrátil: enfia no fio (antes de soldar) e passa por cima da solda (depois). */
        TUBE("heat_shrink_tube"),
        /** Soprador térmico (o equipamento perto da mesa): segurando o botão esquerdo no tubo, encolhe. */
        HEAT_GUN(null),
        /** Multímetro: o primeiro clique encosta a ponta vermelha, o segundo a preta. */
        MULTIMETER("multimeter"),
        /** Garras da fonte de bancada (o equipamento perto da mesa): prendem nas perninhas e copinhos. */
        CLIPS(null),
        /** Cabo do painel de testes (o equipamento perto da mesa): entra no conector de controle da placa. */
        CABLE(null);

        /** O item que precisa estar no inventário; null = equipamento perto da mesa. */
        final String item;

        Tool(String item) {
            this.item = item == null ? null : TonyDeFerro.ID + ":" + item;
        }

        boolean solder() {
            return this == SOLDER || this == PUMP || this == FLUX;
        }

        boolean wire() {
            return this == WIRE_RED || this == WIRE_BLACK;
        }

        /** Ferramentas que mexem no próprio fio (e não nos copinhos). */
        boolean onWire() {
            return this == CUTTER || this == STRIPPER || this == TUBE || this == HEAT_GUN;
        }

        /** Ferramentas de medir e de ligar (encostam em qualquer perninha ou copinho). */
        boolean electric() {
            return this == MULTIMETER || this == CLIPS || this == CABLE;
        }
    }

    /** O que cada botão da barra faz, na ordem dos atalhos (1 a 9, 0, M e F); null é a esponja. */
    private static final Tool[] TOOLBAR = {Tool.SOLDER, Tool.PUMP, Tool.FLUX, null, Tool.WIRE_RED, Tool.WIRE_BLACK, Tool.CUTTER,
            Tool.STRIPPER, Tool.TUBE, Tool.HEAT_GUN, Tool.MULTIMETER, Tool.CLIPS, Tool.CABLE};
    private static final String[] TOOLBAR_ICONS = {"solder_wire", "desolder_pump", "solder_flux", "soldering_station", "copper_wire",
            "copper_wire", "wire_cutter", "wire_stripper", "heat_shrink_tube", "heat_gun_station", "multimeter", "bench_power_supply",
            "test_console"};
    private static final String[] TOOLBAR_KEYS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "M", "F", "C"};

    /** O que o multímetro mede: tensão, resistência ou continuidade (apita). */
    enum Meter { VOLTS, OHMS, CONTINUITY }

    /** A visão aberta agora, lida pelo desenho da mesa e pelos eventos (só existe uma por vez). */
    static CloseUp active;
    /** Altura dos olhos do jogador quando a visão abriu (a câmera usa a mesma). */
    private static float eye = 1.62f;
    /** O ferro da estação de cada mesa, que continua quente por um tempo depois de fechar a visão, e quando ela fechou. */
    private static final Map<BlockPos, Soldering.Iron> IRONS = new HashMap<>();
    private static final Map<BlockPos, Long> IRON_TIME = new HashMap<>();

    final BlockPos master;
    final Assembly.Area area;
    private final int turns;
    private final Marker camera;
    private final Vec3 limbCenter, startPos;
    private final float startYaw, startPitch;
    /** Giro, inclinação, distância e ponto mirado: o alvo (mouse) e o valor atual, que desliza até ele a cada tick. */
    private double yawGoal, pitchGoal = 52, distanceGoal = LIMB_DISTANCE;
    private double yaw, pitch = 52, distance = LIMB_DISTANCE, yawOld, pitchOld = 52, distanceOld = LIMB_DISTANCE;
    private Vec3 focusGoal, focus, focusOld;
    /** Etapa intermediária da suavização (ponto mirado e distância): começa devagar, acelera e freia. */
    private Vec3 focusMid;
    private double distanceMid = LIMB_DISTANCE;
    private float flight, flightOld;
    private boolean returning, started, hideGuiBefore, dragged;
    private double pressX, pressY;
    /** A peça em que a câmera chegou perto (clicando nela), ou null quando olha o membro inteiro. */
    private Assembly.Slot focused;
    /** Componentes da bandeja (um de cada tipo usado na placa). */
    private final List<String> tray = new ArrayList<>();
    /** O componente escolhido na bandeja, que flutua no cursor; null sem nada escolhido. */
    String selected;
    /** A ferramenta de solda escolhida, ou null. */
    Tool tool;
    /** O que está embaixo do mouse: uma peça do membro, uma ilha da placa, ou uma perninha (com ferramenta). */
    Assembly.Slot hovered;
    Assembly.Pad hoveredPad;
    Assembly.PinRef hoveredPin;
    /** A perninha em que o ferro está encostado (botão esquerdo segurado), ou null. */
    Assembly.PinRef heating;
    /** O espaço está apertado (alimentando o estanho). */
    boolean feeding;
    /** O estado de cada perninha deste membro que já foi mexida (calor, estanho, fluxo). */
    private final Map<String, Soldering.Joint> sims = new HashMap<>();
    final Soldering.Iron iron;
    private boolean station, heatGun, supplyNear, consoleNear;
    /** Onde estão as pontas vermelha e preta do multímetro (null = no ar), e o que ele mede. */
    Assembly.PinRef probeRed, probeBlack;
    Meter meter = Meter.VOLTS;
    private int beep;
    /** As peças queimadas que este jogo já viu (para avisar quando uma nova queima). */
    private Set<String> brokenSeen;
    private boolean shortWarned, strainWarned;
    /** Copinho de onde sai o fio que está sendo estendido (primeiro clique com o rolo), ou null. */
    Assembly.PinRef wireStart;
    /** O fio embaixo do mouse (com alicate, desencapador, tubo ou soprador), a ponta (0 ou 1; -1 = meio; 2 = rolo) e o ponto mirado. */
    Wiring.Wire hoveredWire;
    int hoveredEnd = -1;
    double[] hoveredPoint;
    /** A ponta em que o desencapador ou o soprador está agindo (botão esquerdo segurado), com qual deles, e como ela está ao vivo. */
    Wiring.Wire working;
    int workingEnd;
    private Tool workingTool;
    Wiring.End live;
    private Component message;
    private int messageTicks, coldIronWarned;

    private CloseUp(Minecraft mc, BlockPos master, Assembly.Area area, int turns) {
        super(Component.translatable("area.tonydeferro." + area.id()));
        this.master = master;
        this.area = area;
        this.turns = turns;
        var player = mc.player;
        limbCenter = toWorld(Assembly.center(area));
        focus = focusOld = focusGoal = focusMid = limbCenter;
        startPos = player.getEyePosition();
        startYaw = player.getYRot();
        startPitch = player.getXRot();
        // A câmera chega pelo lado de onde o jogador está olhando.
        yaw = yawOld = yawGoal = Math.toDegrees(Math.atan2(-(limbCenter.x - startPos.x), limbCenter.z - startPos.z));
        eye = player.getEyeHeight();
        camera = new Marker(EntityType.MARKER, mc.level) {
            // O jogo suaviza a altura dos olhos ao trocar de câmera: com a mesma altura do jogador, não há solavanco.
            @Override
            protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
                return CloseUp.eye;
            }
        };
        for (var pad : Assembly.PADS) if (!pad.builtIn() && !tray.contains(pad.item())) tray.add(pad.item());
        // O ferro esfriou enquanto a visão estava fechada (a estação só aquece com alguém trabalhando na mesa).
        iron = IRONS.computeIfAbsent(master.immutable(), pos -> new Soldering.Iron());
        long now = mc.level.getGameTime();
        long away = Math.max(0, now - IRON_TIME.getOrDefault(master, now));
        iron.temp = Soldering.ROOM + (iron.temp - Soldering.ROOM) * Math.pow(.995, away);
    }

    /** Um ponto em coordenadas da mesa (pixels, x/y/z) no mundo. */
    private Vec3 toWorld(double[] p) {
        var flat = Assembly.rotate(p[0], p[2], turns);
        return new Vec3(master.getX() + flat[0] / 16, master.getY() + p[1] / 16, master.getZ() + flat[1] / 16);
    }

    static void open(BlockPos master, Assembly.Area area) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || active != null) return;
        var state = mc.level.getBlockState(master);
        if (!(state.getBlock() instanceof WorkbenchBlock)) return;
        mc.setScreen(new CloseUp(mc, master, area, WorkbenchBlock.turns(state.getValue(WorkbenchBlock.FACING))));
    }

    @Override
    protected void init() {
        if (started) return;
        started = true;
        active = this;
        hideGuiBefore = minecraft.options.hideGui;
        minecraft.options.hideGui = true;
        place(0);
        minecraft.setCameraEntity(camera);
    }

    @Override
    public void removed() {
        if (heating != null) finish();
        if (working != null) finishWork();
        active = null;
        if (minecraft.level != null) IRON_TIME.put(master.immutable(), minecraft.level.getGameTime());
        minecraft.options.hideGui = hideGuiBefore;
        minecraft.setCameraEntity(minecraft.player);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        // Esc volta um passo: soltar o ferro, largar o componente ou a ferramenta, sair da peça, e só então voltar aos olhos.
        if (heating != null) {
            finish();
        } else if (working != null) {
            finishWork();
        } else if (wireStart != null) {
            wireStart = null;
        } else if (selected != null) {
            selected = null;
        } else if (tool != null) {
            tool = null;
        } else if (focused != null) {
            focused = null;
            focusGoal = limbCenter;
            distanceGoal = LIMB_DISTANCE;
        } else {
            returning = true;
        }
    }

    @Override
    public void tick() {
        flightOld = flight;
        flight = Mth.clamp(flight + (returning ? -1f : 1f) / FLIGHT_TICKS, 0, 1);
        yawOld = yaw;
        pitchOld = pitch;
        distanceOld = distance;
        focusOld = focus;
        yaw += (yawGoal - yaw) * .5;
        pitch += (pitchGoal - pitch) * .5;
        // Dupla suavização: o meio persegue o alvo e o valor persegue o meio, então o movimento não arranca de uma vez.
        distanceMid += (distanceGoal - distanceMid) * .4;
        distance += (distanceMid - distance) * .4;
        focusMid = focusMid.lerp(focusGoal, .3);
        focus = focus.lerp(focusMid, .3);
        if (messageTicks > 0) messageTicks--;
        if (coldIronWarned > 0) coldIronWarned--;
        var player = minecraft.player;
        boolean gone = player == null || !(minecraft.level.getBlockState(master).getBlock() instanceof WorkbenchBlock)
                || player.distanceToSqr(Vec3.atCenterOf(master)) > RANGE * RANGE;
        if (gone || (returning && flight <= 0)) {
            minecraft.setScreen(null);
            return;
        }
        tickSolder();
        tickWires();
        tickPuffs();
        tickMeter();
        tickBurns();
    }

    /** Peça esquentando solta fumaça escura; peça que acabou de queimar dá um estouro de fumaça e o aviso. */
    private void tickBurns() {
        var bench = bench();
        if (bench == null) return;
        var limb = bench.limb(area);
        var random = minecraft.level.random;
        ElectricRenderer.heat(bench, area).heats().forEach((part, heat) -> {
            if (heat < Overload.HOT || random.nextInt(heat > .7 ? 1 : 3) != 0) return;
            var p = above(Overload.where(area, limb, part), limb.installed());
            if (p == null) return;
            var puff = new Puff(p[0] + (random.nextDouble() - .5) * .5, p[1] + .2, p[2] + (random.nextDouble() - .5) * .5,
                    (random.nextDouble() - .5) * .03, (random.nextDouble() - .5) * .03, 30 + random.nextInt(20), true);
            puff.size = part.equals("coil") ? 2.5 : 1.6;
            puffs.add(puff);
        });
        var broken = bench.broken(area);
        if (brokenSeen == null) brokenSeen = new java.util.HashSet<>(broken);
        for (var part : broken) {
            if (!brokenSeen.add(part)) continue;
            String kind = part.equals("coil") || part.equals("chip") || part.equals(Assembly.BATTERY_SLOT) ? part
                    : part.startsWith("wire:") ? "wire" : "cap";
            say("message.tonydeferro.burn." + kind, ChatFormatting.RED);
            var p = above(Overload.where(area, limb, part), limb.installed());
            for (int i = 0; p != null && i < 14; i++) {
                var puff = new Puff(p[0], p[1] + .2, p[2], (random.nextDouble() - .5) * .12, .04 + random.nextDouble() * .05,
                        (random.nextDouble() - .5) * .12, 40 + random.nextInt(30), true, false);
                puff.size = part.equals("coil") ? 4 : 2.5;
                puffs.add(puff);
            }
        }
        brokenSeen.retainAll(broken);
        // Curto pelo cobre exposto: avisa uma vez (a pista de onde procurar).
        var result = ElectricRenderer.result(bench, area);
        boolean shorted = false;
        for (var bare : Circuit.shorts(limb)) {
            if (Math.abs(result.between(bare.node(), bare.touches())) / Circuit.BARE_R > 2) shorted = true;
        }
        if (shorted && !shortWarned) say("message.tonydeferro.short", ChatFormatting.RED);
        shortWarned = shorted;
        boolean straining = ElectricRenderer.strain(bench, area) > .15;
        if (straining && !strainWarned) say("message.tonydeferro.clamps", ChatFormatting.GOLD);
        strainWarned = straining;
    }

    /**
     * O ponto logo acima da peça mais alta neste lugar: a fumaça de uma peça escondida (a bobina embaixo do
     * estabilizador e da lente) sai por cima de tudo, onde dá para ver.
     */
    private double[] above(double[] p, java.util.Collection<String> installed) {
        if (p == null) return null;
        double top = p[1];
        for (var slot : area.project().slots()) {
            if (!installed.contains(slot.id())) continue;
            var b = area.place(slot.box());
            if (p[0] >= b.minX() && p[0] <= b.maxX() && p[2] >= b.minZ() && p[2] <= b.maxZ()) top = Math.max(top, b.maxY());
        }
        return new double[] {p[0], top, p[2]};
    }

    /** Na continuidade, o multímetro apita enquanto as pontas estão ligadas por quase nada de resistência. */
    private void tickMeter() {
        var bench = bench();
        if (tool != Tool.MULTIMETER || meter != Meter.CONTINUITY || probeRed == null || probeBlack == null || bench == null) {
            beep = 0;
            return;
        }
        double r = Circuit.resistance(bench.limb(area), probeRed.id(), probeBlack.id(), minecraft.level.getGameTime());
        if (r >= Circuit.BEEP) {
            beep = 0;
        } else if (beep++ % 4 == 0) {
            minecraft.player.playSound(SoundEvents.NOTE_BLOCK_BIT.get(), .25f, 2f);
        }
    }

    /** Um tick da solda: o ferro aquece, a perninha encostada esquenta (e recebe estanho), as outras esfriam. */
    private void tickSolder() {
        var state = minecraft.level.getBlockState(master);
        var near = WorkbenchBlock.equipmentNear(minecraft.level, master, state.getValue(WorkbenchBlock.FACING));
        station = near.contains(EquipmentBlock.Kind.SOLDERING_STATION);
        heatGun = near.contains(EquipmentBlock.Kind.HEAT_GUN);
        supplyNear = near.contains(EquipmentBlock.Kind.POWER_SUPPLY);
        consoleNear = near.contains(EquipmentBlock.Kind.TEST_CONSOLE);
        if (station) iron.tick();
        else iron.temp += (Soldering.ROOM - iron.temp) * .01;
        if (heating != null && (!station || !accessible(heating))) finish();
        for (var entry : sims.entrySet()) {
            var joint = entry.getValue();
            if (heating == null || !entry.getKey().equals(heating.id())) {
                joint.cool();
                continue;
            }
            boolean feed = feeding && tool == Tool.SOLDER;
            if (feed && !creative() && count(Tool.SOLDER.item) == 0) {
                say("message.tonydeferro.solder.no_wire", ChatFormatting.GOLD);
                feed = false;
            }
            if (!joint.heat(iron, feed) && coldIronWarned == 0) {
                say("message.tonydeferro.solder.cold_iron", ChatFormatting.GOLD);
                coldIronWarned = 40;
            }
            smoke(heating, joint);
        }
    }

    /**
     * Um fiapo de fumaça (coordenadas da mesa, em pixels). As partículas do Minecraft são do tamanho de blocos e, com a
     * câmera tão perto, tapariam a tela; esta fumaça é desenhada na escala da placa.
     */
    static final class Puff {
        double x, y, z, dx, dy, dz;
        int age;
        final int life;
        /** Tamanho em relação ao fiapo de solda (a fumaça de uma bobina queimando é bem maior). */
        double size = 1;
        /** Fumaça escura (queimando) e ar quente do soprador (desce do bocal e se espalha). */
        final boolean dark, hot;

        Puff(double x, double y, double z, double dx, double dz, int life, boolean dark) {
            this(x, y, z, dx, .05, dz, life, dark, false);
        }

        Puff(double x, double y, double z, double dx, double dy, double dz, int life, boolean dark, boolean hot) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.life = life;
            this.dark = dark;
            this.hot = hot;
        }
    }

    /** A fumaça no ar agora (lida pelo desenho da mesa). */
    final List<Puff> puffs = new ArrayList<>();

    private void tickPuffs() {
        puffs.removeIf(puff -> ++puff.age >= puff.life);
        for (var puff : puffs) {
            puff.y += puff.dy;
            puff.x += puff.dx;
            puff.z += puff.dz;
            if (puff.hot) {
                // O sopro freia ao bater no tubo e se abre para os lados.
                puff.dy *= .8;
                puff.dx *= 1.08;
                puff.dz *= 1.08;
            }
        }
    }

    /** Fumaça do fluxo queimando, e muito mais (e escura) quando a placa começa a queimar. */
    private void smoke(Assembly.PinRef ref, Soldering.Joint joint) {
        var p = Assembly.pinCenter(area, ref);
        var random = minecraft.level.random;
        boolean fluxSmoke = joint.flux > 0 && joint.temp > 150 && random.nextInt(2) == 0;
        boolean burning = joint.burn > .4 && random.nextInt(joint.burn > .8 ? 1 : 3) == 0;
        // A capa de um fio sem desencapar derrete no copinho: fumaça escura de plástico.
        boolean plastic = joint.contact == 0 && joint.temp > 180 && random.nextInt(2) == 0;
        if (fluxSmoke || burning || plastic) {
            puffs.add(new Puff(p[0] + (random.nextDouble() - .5) * .2, p[1] + .3, p[2] + (random.nextDouble() - .5) * .2,
                    (random.nextDouble() - .5) * .02, (random.nextDouble() - .5) * .02, 30 + random.nextInt(20), burning || plastic));
        }
    }

    /** Um tick do desencapador ou do soprador na ponta segurada. */
    private void tickWires() {
        if (working == null) return;
        var ref = Assembly.pinRef(working.pin(workingEnd));
        if (ref == null || !accessible(ref) || workingTool == Tool.HEAT_GUN && !heatGun) {
            finishWork();
            return;
        }
        if (workingTool == Tool.STRIPPER) {
            if (live.strip() < Wiring.STRIP_LIMIT) {
                live = new Wiring.End((float) Math.min(Wiring.STRIP_LIMIT, live.strip() + Wiring.STRIP_RATE), live.tube(), live.shrink(),
                        live.burn());
                if (minecraft.level.getGameTime() % 6 == 0) minecraft.player.playSound(SoundEvents.WOOL_HIT, .08f, 1.9f);
            }
            return;
        }
        live = Wiring.blow(live);
        var random = minecraft.level.random;
        var p = tubePoint(working, workingEnd, live);
        // Ar quente saindo do bocal até o tubo; passado do ponto, o tubo solta fumaça escura.
        for (int i = 0; i < 2; i++) {
            puffs.add(new Puff(p[0] + (random.nextDouble() - .5) * .1, p[1] + .45, p[2] + (random.nextDouble() - .5) * .1,
                    (random.nextDouble() - .5) * .03, -.06, (random.nextDouble() - .5) * .03, 8 + random.nextInt(6), false, true));
        }
        if (live.burn() > .3 && random.nextInt(live.burn() > .8 ? 1 : 3) == 0) {
            puffs.add(new Puff(p[0], p[1] + .2, p[2], (random.nextDouble() - .5) * .02, (random.nextDouble() - .5) * .02,
                    30 + random.nextInt(20), true));
        }
        if (minecraft.level.getGameTime() % 20 == 0) minecraft.player.playSound(SoundEvents.FIRE_AMBIENT, .06f, 1.6f);
    }

    /** Onde fica o tubo de uma ponta (no meio dele), em coordenadas da mesa. */
    private double[] tubePoint(Wiring.Wire wire, int end, Wiring.End value) {
        var path = WireRenderer.path(area, installed(), wire);
        double s = value.tube() == Wiring.Tube.OVER ? Wiring.TUBE_LENGTH * .4 : .9 + Wiring.TUBE_LENGTH / 2;
        return path.at(end == 0 ? s : path.length() - s);
    }

    /** O ponto da ponta onde o desencapador agarra. */
    private double[] endPoint(Wiring.Wire wire, int end) {
        var path = WireRenderer.path(area, installed(), wire);
        return path.at(end == 0 ? .35 : path.length() - .35);
    }

    private Set<String> installed() {
        var bench = bench();
        return bench == null ? Set.of() : bench.installed().getOrDefault(area.id(), Set.of());
    }

    /** O fio com uma ponta neste copinho, ou null. */
    private Wiring.Wire wireAt(Assembly.PinRef ref) {
        var bench = bench();
        return bench == null ? null : Wiring.at(bench.wires(area), ref.id());
    }

    private boolean soldered(Wiring.Wire wire, int end) {
        var bench = bench();
        return bench != null && bench.joints(area).containsKey(wire.pin(end));
    }

    /** Começa a desencapar ou a encolher o tubo da ponta embaixo do mouse. */
    private void startWork() {
        var wire = hoveredWire;
        int end = hoveredEnd;
        if (tool == Tool.STRIPPER) {
            var check = Wiring.strip(wire, end, wire.end(end).strip(), soldered(wire, end));
            if (!check.ok()) {
                refuse(check.problem());
                return;
            }
        } else {
            if (!heatGun) {
                say("message.tonydeferro.wire.no_heat_gun", ChatFormatting.GOLD);
                return;
            }
            if (wire.end(end).tube() == Wiring.Tube.NONE) {
                say("message.tonydeferro.wire.problem.no_tube", ChatFormatting.GOLD);
                return;
            }
        }
        working = wire;
        workingEnd = end;
        workingTool = tool;
        live = wire.end(end);
    }

    /** Soltou o desencapador ou o soprador: manda o resultado e diz como ficou. */
    private void finishWork() {
        var wire = working;
        int end = workingEnd;
        var value = live;
        working = null;
        var old = wire.end(end);
        if (workingTool == Tool.STRIPPER) {
            if (value.strip() <= old.strip() + 1e-3) return;
            Network.wireAction(master, area, Network.WireOp.STRIP, wire, end, value.strip(), 0);
            var state = Wiring.stripState(value);
            say("message.tonydeferro.wire.strip." + state.name().toLowerCase(),
                    state == Wiring.StripState.GOOD ? ChatFormatting.GREEN : ChatFormatting.GOLD, String.format("%.1f", value.strip()));
            return;
        }
        if (value.shrink() <= old.shrink() + 1e-3 && value.burn() <= old.burn() + 1e-3) return;
        Network.wireAction(master, area, Network.WireOp.SHRINK, wire, end, value.shrink(), value.burn());
        if (value.burnt()) {
            say("message.tonydeferro.wire.shrink.burnt", ChatFormatting.RED);
        } else if (!value.shrunk()) {
            say("message.tonydeferro.wire.shrink.loose", ChatFormatting.GOLD);
        } else if (value.tube() == Wiring.Tube.PARKED) {
            say("message.tonydeferro.wire.shrink.parked", ChatFormatting.GOLD);
        } else {
            say("message.tonydeferro.wire.shrink.good", ChatFormatting.GREEN);
        }
        minecraft.player.playSound(SoundEvents.FIRE_EXTINGUISH, .1f, 1.9f);
    }

    /** Rolo de fio: o primeiro clique escolhe o copinho de saída, o segundo estende o fio até o de chegada. */
    private void wireClick(WorkbenchBlockEntity bench) {
        var pin = hoveredPin;
        var wires = bench.wires(area);
        if (!pin.pad().terminal()) {
            refuse(Wiring.Problem.NOT_TERMINAL);
            return;
        }
        if (Wiring.at(wires, pin.id()) != null) {
            refuse(Wiring.Problem.TAKEN);
            return;
        }
        if (wireStart == null || wireStart.id().equals(pin.id())) {
            wireStart = wireStart == null ? pin : null;
            if (wireStart != null) say("message.tonydeferro.wire.started", ChatFormatting.AQUA);
            return;
        }
        boolean red = tool == Tool.WIRE_RED;
        var step = Wiring.lay(wires, wireStart, pin, red);
        if (!step.ok()) {
            refuse(step.problem());
            return;
        }
        if (!creative() && count(Tool.WIRE_RED.item) == 0) {
            missing(Tool.WIRE_RED.item);
            return;
        }
        Network.layWire(master, area, wireStart, pin, red);
        wireStart = null;
        say("message.tonydeferro.wire.laid", ChatFormatting.AQUA);
    }

    /** Alicate: no fio ainda preso ao rolo, corta; na ponta, apara; no meio, tira o fio. */
    private void cut() {
        var wire = hoveredWire;
        Wiring.Step step;
        Network.WireOp op;
        if (!wire.cut()) {
            step = Wiring.cutReel(wire);
            op = Network.WireOp.CUT;
        } else if (hoveredEnd == 0 || hoveredEnd == 1) {
            step = Wiring.trim(wire, hoveredEnd, soldered(wire, hoveredEnd));
            op = Network.WireOp.TRIM;
        } else {
            step = Wiring.remove(wire, soldered(wire, 0), soldered(wire, 1));
            op = Network.WireOp.REMOVE;
        }
        if (!step.ok()) {
            refuse(step.problem());
            return;
        }
        Network.wireAction(master, area, op, wire, Mth.clamp(hoveredEnd, 0, 1), 0, 0);
        say("message.tonydeferro.wire." + op.name().toLowerCase(), ChatFormatting.AQUA);
    }

    /** Tubo termo-retrátil: enfia no fio (antes de soldar) ou passa por cima da solda (depois). */
    private void tube() {
        var wire = hoveredWire;
        int end = hoveredEnd;
        var before = wire.end(end).tube();
        var step = Wiring.tube(wire, end, soldered(wire, end));
        if (!step.ok()) {
            refuse(step.problem());
            return;
        }
        if (before == Wiring.Tube.NONE && !creative() && count(Tool.TUBE.item) == 0) {
            missing(Tool.TUBE.item);
            return;
        }
        Network.wireAction(master, area, Network.WireOp.TUBE, wire, end, 0, 0);
        say(before == Wiring.Tube.NONE ? "message.tonydeferro.wire.tube_parked" : "message.tonydeferro.wire.tube_over", ChatFormatting.AQUA);
    }

    private void refuse(Wiring.Problem problem) {
        say("message.tonydeferro.wire.problem." + problem.name().toLowerCase(), ChatFormatting.GOLD);
    }

    private void missing(String item) {
        message = Component.translatable("message.tonydeferro.solder.missing", WorkbenchBlockEntity.stack(item).getHoverName())
                .withStyle(ChatFormatting.GOLD);
        messageTicks = MESSAGE_TICKS;
    }

    /** O estado de uma perninha nesta visão, ou null se ainda não foi mexida. */
    Soldering.Joint sim(Assembly.PinRef ref) {
        return sims.get(ref.id());
    }

    /** O estado de uma perninha, criado a partir da solda salva na mesa (se houver). */
    private Soldering.Joint simOrCreate(Assembly.PinRef ref) {
        return sims.computeIfAbsent(ref.id(), id -> {
            var bench = bench();
            var saved = bench == null ? null : bench.joints(area).get(id);
            return saved == null ? new Soldering.Joint() : Soldering.Joint.restore(saved.quality(), saved.amount());
        });
    }

    /** O componente da perninha continua encaixado e sem nada por cima? */
    private boolean accessible(Assembly.PinRef ref) {
        var bench = bench();
        if (bench == null || !Assembly.present(bench.pads(area), ref.pad())) return false;
        return Assembly.hostAccess(area, bench.installed().getOrDefault(area.id(), Set.of()), ref.pad().host()).ok();
    }

    /** Solta o ferro da perninha: calcula como ficou a solda, avisa o jogador e manda para o servidor. */
    private void finish() {
        var ref = heating;
        heating = null;
        var bench = bench();
        var joint = sims.get(ref.id());
        if (bench == null || joint == null) return;
        var saved = bench.joints(area).get(ref.id());
        double before = saved == null ? 0 : saved.amount();
        var oldQuality = saved == null ? Soldering.Quality.NONE : saved.quality();
        var quality = joint.quality(Assembly.bridgeTarget(bench.pads(area), ref) != null);
        if (Math.abs(joint.amount - before) < 1e-3 && quality == oldQuality) return;
        Network.solderAction(master, area, ref, quality, joint.amount);
        var key = "message.tonydeferro.solder." + quality.name().toLowerCase();
        // Solda fria num fio: a culpa foi da capa (não desencapou) ou de pouco cobre.
        if (quality == Soldering.Quality.COLD && joint.contact == 0) key = "message.tonydeferro.wire.insulated";
        else if (quality == Soldering.Quality.COLD && joint.contact < 1) key = "message.tonydeferro.wire.short_copper";
        say(key, color(quality));
        minecraft.player.playSound(quality == Soldering.Quality.BURNT ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.LAVA_EXTINGUISH, .15f, 1.8f);
    }

    static ChatFormatting color(Soldering.Quality quality) {
        return switch (quality) {
            case GOOD -> ChatFormatting.GREEN;
            case NONE -> ChatFormatting.AQUA;
            case BURNT, BRIDGE -> ChatFormatting.RED;
            default -> ChatFormatting.GOLD;
        };
    }

    private void say(String key, ChatFormatting color, Object... args) {
        message = Component.translatable(key, args).withStyle(color);
        messageTicks = MESSAGE_TICKS;
    }

    /** Põe a câmera no lugar deste quadro: no meio do voo, ou em órbita em volta do ponto mirado. */
    void place(float partialTick) {
        float f = Mth.lerp(partialTick, flightOld, flight);
        float s = f * f * (3 - 2 * f);
        double nowYaw = Mth.lerp(partialTick, yawOld, yaw), nowPitch = Mth.lerp(partialTick, pitchOld, pitch);
        double yawRad = Math.toRadians(nowYaw), pitchRad = Math.toRadians(nowPitch);
        var look = new Vec3(-Math.sin(yawRad) * Math.cos(pitchRad), -Math.sin(pitchRad), Math.cos(yawRad) * Math.cos(pitchRad));
        var orbit = focusOld.lerp(focus, partialTick).subtract(look.scale(Mth.lerp(partialTick, distanceOld, distance)));
        // A entidade fica abaixo do ponto de vista, na altura dos olhos.
        var pos = startPos.lerp(orbit, s).subtract(0, eye, 0);
        float camYaw = startYaw + Mth.wrapDegrees((float) nowYaw - startYaw) * s;
        float camPitch = Mth.lerp(s, startPitch, (float) nowPitch);
        camera.setPos(pos);
        camera.xo = pos.x;
        camera.yo = pos.y;
        camera.zo = pos.z;
        camera.setYRot(camYaw);
        camera.setXRot(camPitch);
        camera.yRotO = camYaw;
        camera.xRotO = camPitch;
    }

    private boolean ready() {
        return flight >= 1 && !returning;
    }

    private WorkbenchBlockEntity bench() {
        return minecraft.level.getBlockEntity(master) instanceof WorkbenchBlockEntity bench ? bench : null;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        pressX = x;
        pressY = y;
        dragged = false;
        // Ferro na mão e mouse numa perninha: o botão esquerdo encosta o ferro, enquanto estiver apertado.
        if (button == 0 && ready() && hoveredPin != null && (tool == Tool.SOLDER || tool == Tool.PUMP)) {
            var wire = wireAt(hoveredPin);
            int end = wire == null ? 0 : Wiring.endAt(wire, hoveredPin.id());
            if (!station) {
                say("message.tonydeferro.solder.no_station", ChatFormatting.GOLD);
            } else if (wire != null && wire.onReel(end)) {
                refuse(Wiring.Problem.ON_REEL);
            } else {
                heating = hoveredPin;
                // O que está no copinho decide se o estanho molha: perninha, ou a ponta do fio (desencapada ou não).
                simOrCreate(heating).contact = wire == null ? 1 : Wiring.contact(wire.end(end));
            }
        }
        // Desencapador ou soprador numa ponta: age enquanto o botão esquerdo estiver apertado.
        if (button == 0 && ready() && hoveredWire != null && (hoveredEnd == 0 || hoveredEnd == 1)
                && (tool == Tool.STRIPPER || tool == Tool.HEAT_GUN)) {
            startWork();
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (heating != null || working != null) return true;
        if (Math.abs(x - pressX) + Math.abs(y - pressY) > CLICK_SLOP) dragged = true;
        if (ready() && dragged) {
            yawGoal += dx * .5;
            pitchGoal = Mth.clamp(pitchGoal + dy * .5, 5, 89);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (heating != null) {
            if (button == 0) finish();
            return true;
        }
        if (working != null) {
            if (button == 0) finishWork();
            return true;
        }
        if (!dragged && ready()) click(x, y, button);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            if (!feeding && heating != null && tool == Tool.PUMP) pump();
            feeding = true;
            return true;
        }
        if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) {
            toolbar(key == GLFW.GLFW_KEY_0 ? 9 : key - GLFW.GLFW_KEY_1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_M || key == GLFW.GLFW_KEY_F || key == GLFW.GLFW_KEY_C) {
            toolbar(key == GLFW.GLFW_KEY_M ? MULTIMETER : key == GLFW.GLFW_KEY_F ? CLIPS : CABLE);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) feeding = false;
        return super.keyReleased(key, scan, modifiers);
    }

    /** Sugador: puxa o estanho da perninha se ele estiver derretido. */
    private void pump() {
        var joint = sims.get(heating.id());
        if (joint == null || joint.amount <= 0) return;
        if (!creative() && count(Tool.PUMP.item) == 0) {
            say("message.tonydeferro.solder.no_pump", ChatFormatting.GOLD);
            return;
        }
        if (!joint.suck()) {
            say("message.tonydeferro.solder.not_molten", ChatFormatting.GOLD);
            return;
        }
        minecraft.player.playSound(SoundEvents.PISTON_CONTRACT, .25f, 2f);
    }

    /** Um botão da barra de ferramentas (pelo clique ou pelo atalho 1 a 9 e 0). */
    private void toolbar(int index) {
        if (heating != null || working != null) return;
        if (index == SPONGE) {
            if (!station) {
                say("message.tonydeferro.solder.no_station", ChatFormatting.GOLD);
                return;
            }
            iron.clean();
            say("message.tonydeferro.solder.cleaned", ChatFormatting.AQUA);
            minecraft.player.playSound(SoundEvents.FIRE_EXTINGUISH, .12f, 2f);
            return;
        }
        var chosen = TOOLBAR[index];
        wireStart = null;
        if (chosen == tool) {
            tool = null;
            return;
        }
        if (chosen.item != null && !creative() && count(chosen.item) == 0) {
            missing(chosen.item);
            return;
        }
        if ((chosen == Tool.SOLDER || chosen == Tool.PUMP) && !station) say("message.tonydeferro.solder.no_station", ChatFormatting.GOLD);
        if (chosen == Tool.HEAT_GUN && !heatGun) say("message.tonydeferro.wire.no_heat_gun", ChatFormatting.GOLD);
        if (chosen == Tool.CLIPS && !supplyNear) say("message.tonydeferro.supply.missing", ChatFormatting.GOLD);
        if (chosen == Tool.CABLE && !consoleNear) say("message.tonydeferro.console.missing", ChatFormatting.GOLD);
        tool = chosen;
        selected = null;
    }

    /** Um clique (sem arrastar): ferramentas, painel, bandeja, fluxo, encaixar ou tirar componente, ou chegar perto de uma peça. */
    private void click(double x, double y, int button) {
        int toolbarSlot = toolbarAt(x, y);
        if (button == 0 && toolbarSlot >= 0) {
            toolbar(toolbarSlot);
            return;
        }
        int panel = panelButton(x, y);
        if (button == 0 && panel != 0) {
            iron.adjust(panel * 10);
            return;
        }
        int supplyButton = supplyButton(x, y);
        if (button == 0 && supplyButton >= 0) {
            supplyPress(supplyButton);
            return;
        }
        int consoleButton = consoleButton(x, y);
        if (button == 0 && consoleButton >= 0) {
            consolePress(consoleButton);
            return;
        }
        int meterButton = meterButton(x, y);
        if (button == 0 && meterButton >= 0) {
            meter = Meter.values()[meterButton];
            return;
        }
        int traySlot = trayAt(x, y);
        if (button == 0 && traySlot >= 0) {
            var item = tray.get(traySlot);
            selected = item.equals(selected) || count(item) == 0 && !creative() ? null : item;
            if (selected != null) tool = null;
            return;
        }
        var bench = bench();
        if (bench == null) return;
        var installed = bench.installed().getOrDefault(area.id(), Set.of());
        var pads = bench.pads(area);
        if (tool != null) {
            if (button == 1) {
                if (wireStart != null) {
                    wireStart = null;
                } else if (tool == Tool.CABLE && area.id().equals(bench.control().area())) {
                    Network.control(master, area, Network.ControlOp.UNPLUG, 0);
                    say("message.tonydeferro.console.unplugged", ChatFormatting.AQUA);
                } else if (tool == Tool.CLIPS && hoveredPin != null && clipped(bench, hoveredPin)) {
                    Network.supplyClip(master, area, Network.SupplyOp.UNCLIP, hoveredPin);
                } else if (tool == Tool.MULTIMETER && probeRed != null) {
                    probeRed = null;
                    probeBlack = null;
                } else {
                    tool = null;
                }
            } else if (tool == Tool.MULTIMETER && hoveredPin != null) {
                probe(hoveredPin);
            } else if (tool == Tool.CLIPS && hoveredPin != null) {
                clip(bench, hoveredPin);
            } else if (tool == Tool.CABLE && hoveredPin != null) {
                plugCable(hoveredPin);
            } else if (tool == Tool.FLUX && hoveredPin != null) {
                simOrCreate(hoveredPin).flux = 1;
                say("message.tonydeferro.solder.fluxed", ChatFormatting.AQUA);
                minecraft.player.playSound(SoundEvents.HONEY_BLOCK_PLACE, .3f, 1.6f);
            } else if (tool.wire() && hoveredPin != null) {
                wireClick(bench);
            } else if (tool == Tool.CUTTER && hoveredWire != null) {
                cut();
            } else if (tool == Tool.TUBE && hoveredWire != null && (hoveredEnd == 0 || hoveredEnd == 1)) {
                tube();
            }
        } else if (button == 1 && selected != null) {
            selected = null;
        } else if (button == 0 && selected != null && hoveredPad != null) {
            var check = Assembly.canPlacePad(area, installed, pads, hoveredPad);
            if (check.ok()) Network.boardAction(master, area, hoveredPad, true);
            else refuse(check);
            if (count(selected) <= 1 && !creative()) selected = null;
        } else if (button == 0 && selected != null) {
            // Nenhum encaixe à vista: diz por quê (falta a peça ou há algo por cima); se está livre, é só mirar.
            var check = Assembly.accessFor(area, installed, pads, selected);
            if (!check.ok()) refuse(check);
        } else if (button == 1 && hoveredPad != null) {
            var check = Assembly.canRemovePad(area, installed, pads, bench.joints(area).keySet(), bench.wiredPins(area), hoveredPad);
            if (check.ok()) {
                Network.boardAction(master, area, hoveredPad, false);
                for (int i = 0; i < hoveredPad.pins().size(); i++) sims.remove(new Assembly.PinRef(hoveredPad, i).id());
            } else {
                refuse(check);
            }
        } else if (button == 0 && hovered != null) {
            focused = hovered;
            var b = area.place(hovered.box());
            focusGoal = toWorld(new double[] {(b.minX() + b.maxX()) / 2, b.maxY(), (b.minZ() + b.maxZ()) / 2});
            distanceGoal = PART_DISTANCE;
        }
    }

    /** Encosta uma ponta do multímetro: a vermelha primeiro, depois a preta; com as duas encostadas, recomeça. */
    private void probe(Assembly.PinRef pin) {
        if (probeRed == null || probeBlack != null) {
            probeRed = pin;
            probeBlack = null;
            say("message.tonydeferro.meter.red", ChatFormatting.AQUA, pinLabel(pin));
        } else if (!pin.id().equals(probeRed.id())) {
            probeBlack = pin;
            say("message.tonydeferro.meter.black", ChatFormatting.AQUA, pinLabel(pin));
        }
        minecraft.player.playSound(SoundEvents.CHAIN_STEP, .25f, 2f);
    }

    /** Prende a próxima garra livre da fonte (a vermelha, depois a preta) nesta perninha. */
    private void clip(WorkbenchBlockEntity bench, Assembly.PinRef pin) {
        if (!supplyNear) {
            say("message.tonydeferro.supply.missing", ChatFormatting.GOLD);
            return;
        }
        var supply = bench.supply();
        boolean here = area.id().equals(supply.area());
        if (clipped(bench, pin)) {
            say("message.tonydeferro.supply.already", ChatFormatting.GOLD);
        } else if (!here || supply.red() == null) {
            Network.supplyClip(master, area, Network.SupplyOp.CLIP_RED, pin);
            say("message.tonydeferro.supply.clipped_red", ChatFormatting.AQUA, pinLabel(pin));
        } else if (supply.black() == null) {
            Network.supplyClip(master, area, Network.SupplyOp.CLIP_BLACK, pin);
            say("message.tonydeferro.supply.clipped_black", ChatFormatting.AQUA, pinLabel(pin));
        } else {
            say("message.tonydeferro.supply.both", ChatFormatting.GOLD);
        }
    }

    /** Liga o cabo do painel de testes: só entra no conector de controle da placa. */
    private void plugCable(Assembly.PinRef pin) {
        if (!consoleNear) {
            say("message.tonydeferro.console.missing", ChatFormatting.GOLD);
        } else if (!pin.pad().id().equals("connector_3")) {
            say("message.tonydeferro.console.needs_connector", ChatFormatting.GOLD);
        } else {
            Network.control(master, area, Network.ControlOp.PLUG, 0);
            say("message.tonydeferro.console.plugged", ChatFormatting.AQUA, title);
        }
    }

    /** Uma das garras da fonte está nesta perninha deste membro. */
    private boolean clipped(WorkbenchBlockEntity bench, Assembly.PinRef pin) {
        var supply = bench.supply();
        return area.id().equals(supply.area()) && (pin.id().equals(supply.red()) || pin.id().equals(supply.black()));
    }

    /** O nome de uma perninha para as mensagens: o componente e, nos copinhos de fio, a polaridade. */
    static Component pinLabel(Assembly.PinRef pin) {
        var suffix = pin.pad().terminal() ? (pin.index() == 0 ? " +" : " −") : " · " + (pin.index() + 1);
        return padName(pin.pad()).copy().append(suffix);
    }

    /** Botões da fonte: tensão −/+, corrente −/+ e liga/desliga. */
    private void supplyPress(int button) {
        var bench = bench();
        if (bench == null) return;
        var supply = bench.supply();
        if (button == 4) {
            Network.supplySet(master, Network.SupplyOp.POWER, supply.on() ? 0 : 1, 0);
            return;
        }
        double big = hasShiftDown() ? 10 : 1;
        double volts = supply.volts() + (button == 0 ? -.5 : button == 1 ? .5 : 0) * big;
        double amps = supply.amps() + (button == 2 ? -.1 : button == 3 ? .1 : 0) * big;
        Network.supplySet(master, Network.SupplyOp.SET, volts, amps);
        minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.get(), .15f, 1.8f);
    }

    private void refuse(Assembly.Check check) {
        var other = check.other() == null ? Component.empty() : WorkbenchBlockEntity.stack(check.other()).getHoverName();
        if (check.problem() == Assembly.Problem.NEEDS_HOST) other = WorkbenchBlockEntity.stack(check.slot()).getHoverName();
        var key = switch (check.problem()) {
            case NEEDS_HOST -> "message.tonydeferro.board.needs_host";
            case COVERED -> "message.tonydeferro.board.covered";
            case SOLDERED -> "message.tonydeferro.board.soldered";
            case WIRED -> "message.tonydeferro.board.wired";
            case PLUGGED -> "message.tonydeferro.board.plugged";
            case NEEDS_PAD -> "message.tonydeferro.board.needs_connector";
            default -> "message.tonydeferro.board.busy";
        };
        message = Component.translatable(key, other).withStyle(ChatFormatting.GOLD);
        messageTicks = MESSAGE_TICKS;
    }

    private boolean creative() {
        return minecraft.player != null && minecraft.player.getAbilities().instabuild;
    }

    /** Quantos deste item o jogador tem no inventário. */
    private int count(String item) {
        int total = 0;
        var inventory = minecraft.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (WorkbenchBlock.itemId(stack).equals(item)) total += stack.getCount();
        }
        return total;
    }

    private int trayX(int i) {
        return width / 2 - tray.size() * TRAY_SLOT / 2 + i * TRAY_SLOT;
    }

    private int trayY() {
        return height - 52;
    }

    private int trayAt(double x, double y) {
        for (int i = 0; i < tray.size(); i++) {
            if (x >= trayX(i) && x < trayX(i) + TRAY_SLOT - 2 && y >= trayY() && y < trayY() + TRAY_SLOT - 2) return i;
        }
        return -1;
    }

    private int toolbarY(int i) {
        return height / 2 - TOOLBAR_SIZE * TOOLBAR_SLOT / 2 + i * TOOLBAR_SLOT;
    }

    private int toolbarAt(double x, double y) {
        for (int i = 0; i < TOOLBAR_SIZE; i++) {
            if (x >= TOOLBAR_X && x < TOOLBAR_X + TOOLBAR_SLOT - 2 && y >= toolbarY(i) && y < toolbarY(i) + TOOLBAR_SLOT - 2) return i;
        }
        return -1;
    }

    private int panelX() {
        return width - PANEL_W - 8;
    }

    private int supplyY() {
        return STATION_Y + STATION_H + PANEL_GAP;
    }

    private int consoleY() {
        return supplyNear ? supplyY() + SUPPLY_H + PANEL_GAP : supplyY();
    }

    /** Onde os painéis da direita terminam (o medidor da solda ou do fio fica logo embaixo). */
    private int panelsBottom() {
        return consoleNear ? consoleY() + CONSOLE_H + PANEL_GAP : consoleY();
    }

    /** O multímetro fica no canto de cima à esquerda, ao lado da barra: à direita já não cabe com todos os painéis. */
    private int meterX() {
        return TOOLBAR_X + TOOLBAR_SLOT + 6;
    }

    private int meterY() {
        return STATION_Y;
    }

    /** Botões do painel de testes (0/1 potência −/+, 2 disparar), ou -1. */
    private int consoleButton(double x, double y) {
        if (!consoleNear) return -1;
        int px = panelX(), py = consoleY();
        if (y >= py + 14 && y < py + 26) {
            if (x >= px + 4 && x < px + 16) return 0;
            if (x >= px + PANEL_W - 16 && x < px + PANEL_W - 4) return 1;
        }
        if (y >= py + 29 && y < py + 42 && x >= px + 4 && x < px + PANEL_W - 4) return 2;
        return -1;
    }

    /** Botões do painel de testes: potência de 10 em 10% (Shift: 50%) e o disparo. */
    private void consolePress(int button) {
        var bench = bench();
        if (bench == null) return;
        var control = bench.control();
        double throttle = control.throttle();
        if (button == 2) {
            if (control.area() == null) {
                say("message.tonydeferro.console.no_cable", ChatFormatting.GOLD);
                return;
            }
            Network.control(master, area, control.firing() ? Network.ControlOp.STOP : Network.ControlOp.FIRE, 0);
            return;
        }
        double step = (hasShiftDown() ? .5 : .1) * (button == 0 ? -1 : 1);
        Network.control(master, area, Network.ControlOp.THROTTLE, Math.round((throttle + step) * 10) / 10.0);
        minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.get(), .15f, 1.8f);
    }

    /** Onde fica o medidor da solda ou do fio (embaixo dos painéis). */
    private int gaugeY() {
        return panelsBottom() + 2;
    }

    /** Botões da fonte (0/1 tensão −/+, 2/3 corrente −/+, 4 liga/desliga), ou -1. */
    private int supplyButton(double x, double y) {
        if (!supplyNear) return -1;
        int px = panelX(), py = supplyY();
        for (int row = 0; row < 2; row++) {
            int top = py + 14 + row * 14;
            if (y < top || y >= top + 12) continue;
            if (x >= px + 4 && x < px + 16) return row * 2;
            if (x >= px + PANEL_W - 16 && x < px + PANEL_W - 4) return row * 2 + 1;
        }
        if (y >= py + 43 && y < py + 56 && x >= px + 4 && x < px + PANEL_W - 4) return 4;
        return -1;
    }

    /** Botões de modo do multímetro (na ordem de {@link Meter}), ou -1. */
    private int meterButton(double x, double y) {
        if (tool != Tool.MULTIMETER) return -1;
        int px = meterX(), py = meterY();
        if (y < py + 14 || y >= py + 27) return -1;
        for (int i = 0; i < 3; i++) {
            int left = px + 4 + i * 54;
            if (x >= left && x < left + 52) return i;
        }
        return -1;
    }

    /** O painel da estação fica no canto de cima à direita; devolve -1/+1 nos botões de temperatura, 0 fora deles. */
    private int panelButton(double x, double y) {
        int px = panelX(), py = 30;
        if (!station || y < py + 14 || y >= py + 26) return 0;
        if (x >= px + 4 && x < px + 16) return -1;
        if (x >= px + PANEL_W - 16 && x < px + PANEL_W - 4) return 1;
        return 0;
    }

    private boolean overPanel(double x, double y) {
        int bottom = consoleNear ? consoleY() + CONSOLE_H : supplyNear ? supplyY() + SUPPLY_H : STATION_Y + STATION_H;
        if (tool == Tool.MULTIMETER && x >= meterX() && x < meterX() + PANEL_W && y >= meterY() && y < meterY() + METER_H) return true;
        return x >= panelX() && x < panelX() + PANEL_W && y >= STATION_Y && y < bottom;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        if (overPanel(x, y)) {
            var bench = bench();
            int row = (int) Math.floor((y - supplyY() - 14) / 14);
            if (supplyNear && bench != null && y >= supplyY() && y < supplyY() + SUPPLY_H && (row == 0 || row == 1)) {
                // Roda em cima da tensão ou da corrente da fonte: ajusta de meio em meio volt ou de 0,1 A.
                var supply = bench.supply();
                double step = (delta > 0 ? 1 : -1) * (hasShiftDown() ? 10 : 1);
                Network.supplySet(master, Network.SupplyOp.SET, supply.volts() + (row == 0 ? step * .5 : 0),
                        supply.amps() + (row == 1 ? step * .1 : 0));
            } else if (y < STATION_Y + STATION_H) {
                iron.adjust(delta > 0 ? 10 : -10);
            }
            return true;
        }
        distanceGoal = Mth.clamp(distanceGoal - delta * (focused != null ? .06 : .15), MIN_DISTANCE, MAX_DISTANCE);
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        pick(mouseX, mouseY);
        graphics.drawCenteredString(font, focused != null
                ? title.copy().append(" › ").append(WorkbenchBlockEntity.stack(focused).getHoverName()) : title, width / 2, 12, 0xFFFFFF);
        String hint = tool == null ? selected != null ? "hint_item" : "hint"
                : tool.wire() ? wireStart != null ? "hint_wire_end" : "hint_wire" : "hint_" + tool.name().toLowerCase();
        graphics.drawCenteredString(font, Component.translatable("screen.tonydeferro.closeup." + hint), width / 2, height - 20, 0xB8C4CC);
        renderTray(graphics, mouseX, mouseY);
        renderToolbar(graphics, mouseX, mouseY);
        renderStation(graphics);
        if (supplyNear) renderSupply(graphics);
        if (consoleNear) renderConsole(graphics);
        if (tool == Tool.MULTIMETER) renderMeter(graphics);
        renderCoil(graphics);
        if (messageTicks > 0) graphics.drawCenteredString(font, message, width / 2, trayY() - 14, 0xFFFFFF);
        if (heating != null) {
            renderJointGauge(graphics, mouseX, mouseY, sims.get(heating.id()));
        } else if (working != null) {
            renderWorkGauge(graphics);
        } else if (selected != null) {
            // O componente escolhido flutua junto do cursor.
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.renderItem(WorkbenchBlockEntity.stack(selected), mouseX + 6, mouseY + 6);
            graphics.pose().popPose();
        } else if (hoveredPin != null) {
            renderPinTooltip(graphics, mouseX, mouseY);
        } else if (hoveredWire != null) {
            renderWireTooltip(graphics, mouseX, mouseY);
        } else if (hoveredPad != null) {
            var lines = new ArrayList<Component>(List.of(WorkbenchBlockEntity.stack(hoveredPad.item()).getHoverName(),
                    Component.translatable("screen.tonydeferro.closeup.remove").withStyle(ChatFormatting.GRAY)));
            if (bench() != null && bench().broken(area).contains(hoveredPad.id())) {
                lines.add(1, Component.translatable("screen.tonydeferro.burnt").withStyle(ChatFormatting.RED));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (hovered != null) {
            var lines = new ArrayList<Component>(List.of(WorkbenchBlockEntity.stack(hovered).getHoverName()));
            if (bench() != null && bench().broken(area).contains(hovered.id())) {
                lines.add(Component.translatable("screen.tonydeferro.burnt_part").withStyle(ChatFormatting.RED));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** O nome do componente da perninha e como está a solda dela. */
    private void renderPinTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        var bench = bench();
        var saved = bench == null ? null : bench.joints(area).get(hoveredPin.id());
        var quality = saved == null ? Soldering.Quality.NONE : saved.quality();
        var lines = new ArrayList<Component>();
        lines.add(padName(hoveredPin.pad()));
        if (hoveredPin.pad().terminal()) {
            // Copinho de fio: a polaridade e o fio que está nele.
            lines.add(Component.translatable("screen.tonydeferro.wire.pole." + hoveredPin.index())
                    .withStyle(hoveredPin.index() == 0 ? ChatFormatting.RED : ChatFormatting.GRAY));
            var wire = wireAt(hoveredPin);
            if (wire != null) {
                lines.add(Component.translatable(wire.red() ? "screen.tonydeferro.wire.red" : "screen.tonydeferro.wire.black")
                        .withStyle(ChatFormatting.WHITE));
            }
        }
        lines.add(Component.translatable("screen.tonydeferro.solder.state." + quality.name().toLowerCase()).withStyle(color(quality)));
        if (bench != null && bench.broken(area).contains(hoveredPin.pad().id())) {
            lines.add(Component.translatable("screen.tonydeferro.burnt").withStyle(ChatFormatting.RED));
        }
        var joint = sims.get(hoveredPin.id());
        if (joint != null && joint.flux > 0) lines.add(Component.translatable("screen.tonydeferro.solder.has_flux").withStyle(ChatFormatting.GRAY));
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    /** O nome de um encaixe (os terminais da bobina não são um item). */
    static Component padName(Assembly.Pad pad) {
        return pad.builtIn() ? Component.translatable("screen.tonydeferro.wire.coil_tabs") : WorkbenchBlockEntity.stack(pad.item()).getHoverName();
    }

    /** O fio embaixo do mouse: a cor e, na ponta, como ela está (cobre, tubo e solda). */
    private void renderWireTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        var wire = hoveredWire;
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(wire.red() ? "screen.tonydeferro.wire.red" : "screen.tonydeferro.wire.black"));
        var owner = bench();
        if (owner != null && owner.broken(area).contains(Overload.wire(wire))) {
            lines.add(Component.translatable("screen.tonydeferro.wire.melted").withStyle(ChatFormatting.RED));
        }
        if (hoveredEnd == 0 || hoveredEnd == 1) {
            var end = wire.end(hoveredEnd);
            if (wire.onReel(hoveredEnd)) {
                lines.add(Component.translatable("screen.tonydeferro.wire.on_reel").withStyle(ChatFormatting.GOLD));
            } else {
                var strip = Wiring.stripState(end);
                lines.add(Component.translatable("screen.tonydeferro.wire.strip." + strip.name().toLowerCase(), String.format("%.1f", end.strip()))
                        .withStyle(strip == Wiring.StripState.GOOD ? ChatFormatting.GREEN : strip == Wiring.StripState.NONE
                                ? ChatFormatting.GRAY : ChatFormatting.GOLD));
                String tube;
                ChatFormatting color;
                if (end.tube() == Wiring.Tube.NONE) {
                    tube = "none";
                    color = ChatFormatting.GRAY;
                } else if (end.burnt()) {
                    tube = "burnt";
                    color = ChatFormatting.RED;
                } else if (end.tube() == Wiring.Tube.PARKED) {
                    tube = end.shrink() > .05 ? "stuck" : "parked";
                    color = end.shrink() > .05 ? ChatFormatting.RED : ChatFormatting.GRAY;
                } else {
                    tube = end.shrunk() ? "done" : "loose";
                    color = end.shrunk() ? ChatFormatting.GREEN : ChatFormatting.GOLD;
                }
                lines.add(Component.translatable("screen.tonydeferro.wire.tube." + tube).withStyle(color));
                var bench = bench();
                var saved = bench == null ? null : bench.joints(area).get(wire.pin(hoveredEnd));
                var quality = saved == null ? Soldering.Quality.NONE : saved.quality();
                lines.add(Component.translatable("screen.tonydeferro.solder.state." + quality.name().toLowerCase()).withStyle(color(quality)));
            }
        } else {
            lines.add(Component.translatable(wire.cut() ? "screen.tonydeferro.wire.middle" : "screen.tonydeferro.wire.on_reel")
                    .withStyle(ChatFormatting.GRAY));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    /** Enquanto desencapa ou encolhe o tubo: quanto cobre já apareceu (com a faixa boa), ou quanto o tubo encolheu e queimou. */
    private void renderWorkGauge(GuiGraphics graphics) {
        int x = panelX() + 4, y = gaugeY(), w = PANEL_W - 16;
        graphics.fill(x - 4, y - 4, x + PANEL_W - 4, y + 28, 0xC0101418);
        if (workingTool == Tool.STRIPPER) {
            var state = Wiring.stripState(live);
            graphics.drawString(font, Component.translatable("screen.tonydeferro.wire.stripped", String.format("%.1f", live.strip())), x, y, 0xFFFFFF);
            bar(graphics, x, y + 10, w, live.strip() / 10, state == Wiring.StripState.GOOD ? 0xFF40D060
                    : state == Wiring.StripState.LONG ? 0xFFE04030 : 0xFFF0A030);
            int good1 = x + (int) (w * Wiring.STRIP_MIN / 10), good2 = x + (int) (w * Wiring.STRIP_MAX / 10);
            graphics.fill(good1, y + 16, good2, y + 17, 0xFF40D060);
            return;
        }
        graphics.drawString(font, Component.translatable("screen.tonydeferro.wire.shrinking", (int) (live.shrink() * 100)), x, y, 0xFFFFFF);
        bar(graphics, x, y + 10, w, live.shrink(), live.shrunk() ? 0xFF40D060 : 0xFFF0A030);
        int mark = x + (int) (w * Wiring.SHRUNK);
        graphics.fill(mark, y + 9, mark + 1, y + 16, 0xFFFFFFFF);
        if (live.burn() > 0) {
            graphics.drawString(font, Component.translatable("screen.tonydeferro.wire.burning"), x, y + 18, 0xFF8060);
            bar(graphics, x + 60, y + 19, w - 60, live.burn(), 0xFFE03020);
        }
    }

    /** Enquanto o ferro está encostado: temperatura da perninha (com a marca da fusão) e quanto estanho tem. */
    private void renderJointGauge(GuiGraphics graphics, int mouseX, int mouseY, Soldering.Joint joint) {
        if (joint == null) return;
        // Fica fixo embaixo do painel da estação, para não cobrir a perninha nem o painel.
        int x = panelX() + 4, y = gaugeY();
        graphics.fill(x - 4, y - 4, x + PANEL_W - 4, y + 39, 0xC0101418);
        graphics.drawString(font, Component.translatable("screen.tonydeferro.solder.joint_temp", (int) joint.temp), x, y, 0xFFFFFF);
        bar(graphics, x, y + 10, (PANEL_W - 16), joint.temp / Soldering.MAX_SETPOINT, heatColor(joint.temp));
        int melt = x + (int) ((PANEL_W - 16) * Soldering.MELT / Soldering.MAX_SETPOINT);
        graphics.fill(melt, y + 9, melt + 1, y + 16, 0xFFFFFFFF);
        graphics.drawString(font, Component.translatable("screen.tonydeferro.solder.amount"), x, y + 18, 0xFFFFFF);
        bar(graphics, x, y + 28, (PANEL_W - 16), joint.amount / 2.5, 0xFFC8CDD2);
        // Faixa verde embaixo: a quantidade boa de estanho.
        int good1 = x + (int) ((PANEL_W - 16) * Soldering.LITTLE / 2.5), good2 = x + (int) ((PANEL_W - 16) * Soldering.EXCESS / 2.5);
        graphics.fill(good1, y + 34, good2, y + 35, 0xFF40D060);
    }

    private static void bar(GuiGraphics graphics, int x, int y, int w, double fraction, int color) {
        graphics.fill(x, y, x + w, y + 5, 0xFF2A2E34);
        graphics.fill(x, y, x + (int) (w * Mth.clamp(fraction, 0, 1)), y + 5, color);
    }

    /** Cor do calor: azul abaixo da fusão, laranja na faixa boa, vermelho quando passa do ponto. */
    static int heatColor(double temp) {
        if (temp < Soldering.MELT) return 0xFF4A90D0;
        if (temp < 380) return 0xFFF0A030;
        return 0xFFE03020;
    }

    /** Painel da estação de solda: temperatura do ferro (atual → escolhida) e o estado da ponta. */
    private void renderStation(GuiGraphics graphics) {
        int x = panelX(), y = 30;
        graphics.fill(x, y, x + PANEL_W, y + 60, 0xC0101418);
        graphics.drawString(font, Component.translatable("block.tonydeferro.soldering_station"), x + 4, y + 3, station ? 0xFFFFFF : 0xFF7070);
        if (!station) {
            graphics.drawWordWrap(font, Component.translatable("screen.tonydeferro.solder.no_station_short"), x + 4, y + 16, PANEL_W - 8, 0xFF9090);
            return;
        }
        graphics.fill(x + 4, y + 14, x + 16, y + 26, 0xFF3A3F47);
        graphics.drawCenteredString(font, "-", x + 10, y + 16, 0xFFFFFF);
        graphics.fill(x + PANEL_W - 16, y + 14, x + PANEL_W - 4, y + 26, 0xFF3A3F47);
        graphics.drawCenteredString(font, "+", x + PANEL_W - 10, y + 16, 0xFFFFFF);
        graphics.drawCenteredString(font, (int) iron.temp + " °C → " + (int) iron.setpoint + " °C", x + PANEL_W / 2, y + 16,
                heatColor(iron.temp) & 0xFFFFFF);
        bar(graphics, x + 4, y + 30, PANEL_W - 8, iron.temp / Soldering.MAX_SETPOINT, heatColor(iron.temp));
        String tip = iron.dirt < .2 ? "clean" : iron.dirt < .5 ? "dirty" : iron.dirt < .8 ? "very_dirty" : "oxidized";
        graphics.drawString(font, Component.translatable("screen.tonydeferro.solder.tip." + tip),
                x + 4, y + 39, iron.dirt < .2 ? 0xA0E0A0 : iron.dirt < .5 ? 0xE0D080 : 0xE08060);
        bar(graphics, x + 4, y + 50, PANEL_W - 8, iron.dirt, 0xFF7A5A30);
    }

    /** Número com vírgula, como no Brasil. */
    static String num(double value, int decimals) {
        return String.format(BR, "%." + decimals + "f", value);
    }

    /** Painel da fonte de bancada: tensão e limite escolhidos, o botão da saída e o que ela está entregando. */
    private void renderSupply(GuiGraphics graphics) {
        var bench = bench();
        if (bench == null) return;
        var supply = bench.supply();
        int x = panelX(), y = supplyY();
        graphics.fill(x, y, x + PANEL_W, y + SUPPLY_H, 0xC0101418);
        graphics.drawString(font, Component.translatable("block.tonydeferro.bench_power_supply"), x + 4, y + 3, 0xFFFFFF);
        var state = Component.translatable(supply.on() ? "screen.tonydeferro.supply.on" : "screen.tonydeferro.supply.off");
        graphics.drawString(font, state, x + PANEL_W - 4 - font.width(state), y + 3, supply.on() ? 0x60E070 : 0x8A9098);
        String[] values = {num(supply.volts(), 1) + " V", num(supply.amps(), 1) + " A"};
        for (int row = 0; row < 2; row++) {
            int top = y + 14 + row * 14;
            graphics.fill(x + 4, top, x + 16, top + 12, 0xFF3A3F47);
            graphics.drawCenteredString(font, "-", x + 10, top + 2, 0xFFFFFF);
            graphics.fill(x + PANEL_W - 16, top, x + PANEL_W - 4, top + 12, 0xFF3A3F47);
            graphics.drawCenteredString(font, "+", x + PANEL_W - 10, top + 2, 0xFFFFFF);
            var label = Component.translatable(row == 0 ? "screen.tonydeferro.supply.volts" : "screen.tonydeferro.supply.amps", values[row]);
            graphics.drawCenteredString(font, label, x + PANEL_W / 2, top + 2, 0xF0D060);
        }
        graphics.fill(x + 4, y + 43, x + PANEL_W - 4, y + 56, supply.on() ? 0xFF7A2A20 : 0xFF2A5A30);
        graphics.drawCenteredString(font, Component.translatable(supply.on() ? "screen.tonydeferro.supply.turn_off"
                : "screen.tonydeferro.supply.turn_on"), x + PANEL_W / 2, y + 46, 0xFFFFFF);
        Component line;
        int color = 0x9CB4C8;
        if (!supply.clipped(area.id())) {
            line = Component.translatable(area.id().equals(supply.area()) || supply.area() == null
                    ? "screen.tonydeferro.supply.no_clips" : "screen.tonydeferro.supply.elsewhere");
        } else if (!supply.on()) {
            line = Component.translatable("screen.tonydeferro.supply.ready");
        } else {
            var result = ElectricRenderer.result(bench, area);
            line = Component.translatable(result.limited() ? "screen.tonydeferro.supply.cc" : "screen.tonydeferro.supply.cv",
                    num(result.supplyVolts(), 1), num(result.supplyAmps(), 2));
            color = result.limited() ? 0xFF7060 : 0x90F0A0;
        }
        graphics.drawString(font, line, x + 4, y + 60, color);
    }

    /**
     * Painel de testes: a bateria do membro em que o cabo está, a potência, o botão de disparo e onde o cabo está
     * ligado (o painel só comanda essa placa).
     */
    private void renderConsole(GuiGraphics graphics) {
        var bench = bench();
        if (bench == null) return;
        var control = bench.control();
        int x = panelX(), y = consoleY();
        graphics.fill(x, y, x + PANEL_W, y + CONSOLE_H, 0xC0101418);
        graphics.drawString(font, Component.translatable("block.tonydeferro.test_console"), x + 4, y + 3, 0xFFFFFF);
        var target = control.area() == null ? area : Assembly.area(control.area());
        var installed = bench.installed().getOrDefault(target.id(), Set.of());
        Component battery;
        int color;
        if (!installed.contains(Assembly.BATTERY_SLOT)) {
            battery = Component.translatable("screen.tonydeferro.console.no_battery");
            color = 0x8A9098;
        } else if (bench.broken(target).contains(Assembly.BATTERY_SLOT)) {
            battery = Component.translatable("screen.tonydeferro.console.battery_dead");
            color = 0xFF6050;
        } else {
            double charge = bench.charge(target);
            battery = Component.translatable("screen.tonydeferro.console.battery", (int) Math.ceil(charge * 100));
            color = charge > .5 ? 0x60E070 : charge > .15 ? 0xF0C040 : 0xFF6050;
        }
        graphics.drawString(font, battery, x + PANEL_W - 4 - font.width(battery), y + 3, color);
        graphics.fill(x + 4, y + 14, x + 16, y + 26, 0xFF3A3F47);
        graphics.drawCenteredString(font, "-", x + 10, y + 16, 0xFFFFFF);
        graphics.fill(x + PANEL_W - 16, y + 14, x + PANEL_W - 4, y + 26, 0xFF3A3F47);
        graphics.drawCenteredString(font, "+", x + PANEL_W - 10, y + 16, 0xFFFFFF);
        int percent = (int) Math.round(control.throttle() * 100);
        graphics.drawCenteredString(font, Component.translatable(percent > 100 ? "screen.tonydeferro.console.overdrive"
                : "screen.tonydeferro.console.power", percent), x + PANEL_W / 2, y + 16, percent > 100 ? 0xFF8050 : 0xF0D060);
        boolean firing = control.firing();
        graphics.fill(x + 4, y + 29, x + PANEL_W - 4, y + 42, firing ? 0xFFE03020 : control.area() == null ? 0xFF3A2A28 : 0xFF5A1A16);
        graphics.drawCenteredString(font, Component.translatable(firing ? "screen.tonydeferro.console.stop"
                : "screen.tonydeferro.console.fire"), x + PANEL_W / 2, y + 32, control.area() == null ? 0x8A7A78 : 0xFFFFFF);
        // Onde o cabo está: o painel só comanda essa placa (e o sinal só chega com o conector bem soldado).
        Component cable;
        int cableColor;
        if (control.area() == null) {
            cable = Component.translatable("screen.tonydeferro.console.unplugged");
            cableColor = 0x8A9098;
        } else {
            var limb = bench.limb(target);
            boolean linked = Circuit.controlLinked(limb.pads(), limb.joints(), minecraft.level.getGameTime());
            cable = Component.translatable(linked ? "screen.tonydeferro.console.cable" : "screen.tonydeferro.console.no_signal",
                    Component.translatable("area.tonydeferro." + target.id()));
            cableColor = linked ? 0x9CB4C8 : 0xFF7060;
        }
        graphics.drawString(font, cable, x + 4, y + 45, cableColor);
    }

    /** Painel do multímetro: os três modos, o visor e onde está cada ponta. */
    private void renderMeter(GuiGraphics graphics) {
        int x = meterX(), y = meterY();
        graphics.fill(x, y, x + PANEL_W, y + METER_H, 0xC0101418);
        graphics.drawString(font, Component.translatable("item.tonydeferro.multimeter"), x + 4, y + 3, 0xFFFFFF);
        String[] modes = {"V", "Ω", "♪"};
        for (int i = 0; i < 3; i++) {
            int left = x + 4 + i * 54;
            boolean on = meter.ordinal() == i;
            graphics.fill(left, y + 14, left + 52, y + 27, on ? 0xFFFFA040 : 0xFF3A3F47);
            graphics.drawCenteredString(font, modes[i], left + 26, y + 17, on ? 0x101418 : 0xFFFFFF);
        }
        // Visor de cristal líquido: os números grandes, em verde.
        graphics.fill(x + 4, y + 30, x + PANEL_W - 4, y + 50, 0xFF1C2A1E);
        graphics.pose().pushPose();
        graphics.pose().translate(x + PANEL_W / 2f, y + 33, 0);
        graphics.pose().scale(1.6f, 1.6f, 1);
        graphics.drawCenteredString(font, meterReading(), 0, 0, 0x9CFF9C);
        graphics.pose().popPose();
        var none = Component.translatable("screen.tonydeferro.meter.none");
        graphics.fill(x + 4, y + 54, x + 9, y + 59, 0xFFD02020);
        graphics.drawString(font, probeRed == null ? none : pinLabel(probeRed), x + 12, y + 53, 0xD8DDE2);
        graphics.fill(x + 4, y + 64, x + 9, y + 69, 0xFF0C0C0E);
        graphics.fill(x + 5, y + 65, x + 8, y + 68, 0xFF50545A);
        graphics.drawString(font, probeBlack == null ? none : pinLabel(probeBlack), x + 12, y + 63, 0xD8DDE2);
    }

    /** O número que o visor do multímetro mostra agora. */
    private String meterReading() {
        var bench = bench();
        if (bench == null || probeRed == null || probeBlack == null) return "- - -";
        long time = minecraft.level.getGameTime();
        if (meter == Meter.VOLTS) {
            double v = ElectricRenderer.result(bench, area).between(probeRed.id(), probeBlack.id());
            // O último dígito dança um pouco, como num multímetro de verdade.
            if (Math.abs(v) > .05) v += (Circuit.noise("meter", time / 3) - .5) * .02;
            return num(v, 2) + " V";
        }
        double r = Circuit.resistance(bench.limb(area), probeRed.id(), probeBlack.id(), time);
        if (r >= Circuit.OPEN) return "OL";
        if (meter == Meter.CONTINUITY) return r < Circuit.BEEP ? "♪ " + num(r, 1) + " Ω" : "OL";
        if (r < 1000) return num(r, 1) + " Ω";
        return r < 1e6 ? num(r / 1000, 2) + " kΩ" : num(r / 1e6, 2) + " MΩ";
    }

    /** Embaixo do título: como a bobina está (só quando há tensão nela). */
    private void renderCoil(GuiGraphics graphics) {
        var bench = bench();
        if (bench == null) return;
        var installed = bench.installed().getOrDefault(area.id(), Set.of());
        var coil = Circuit.coil(bench.limb(area), ElectricRenderer.result(bench, area).coilVolts());
        if (coil.level() <= 0) return;
        String state = coil.push() ? "push" : coil.steady() ? "steady" : "unstable";
        int color = coil.push() ? 0x80F0FF : coil.steady() ? 0xA0E0A0 : 0xF0C060;
        graphics.drawCenteredString(font, Component.translatable("screen.tonydeferro.coil." + state, (int) Math.round(coil.level() * 100)),
                width / 2, 24, color);
    }

    /** A barra de ferramentas: as de solda, a esponja, as de fio e as de medir, com o atalho de cada uma. */
    private void renderToolbar(GuiGraphics graphics, int mouseX, int mouseY) {
        int under = toolbarAt(mouseX, mouseY);
        for (int i = 0; i < TOOLBAR_SIZE; i++) {
            int x = TOOLBAR_X, y = toolbarY(i);
            boolean chosen = TOOLBAR[i] != null && tool == TOOLBAR[i];
            graphics.fill(x - 1, y - 1, x + TOOLBAR_SLOT - 1, y + TOOLBAR_SLOT - 1, chosen ? 0xFFFFA040 : under == i ? 0xFFB8C4CC : 0xFF3A3F47);
            graphics.fill(x, y, x + TOOLBAR_SLOT - 2, y + TOOLBAR_SLOT - 2, 0xD01A1D22);
            graphics.renderItem(WorkbenchBlockEntity.stack(TonyDeFerro.ID + ":" + TOOLBAR_ICONS[i]), x + 2, y + 2);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            if (TOOLBAR[i] != null && TOOLBAR[i].wire()) {
                // Cor do rolo no canto: vermelho ou preto (com borda clara para aparecer no fundo escuro).
                graphics.fill(x + 1, y + 1, x + 7, y + 7, 0xFFE0E0E0);
                graphics.fill(x + 2, y + 2, x + 6, y + 6, TOOLBAR[i] == Tool.WIRE_RED ? 0xFFD02020 : 0xFF0C0C0E);
            }
            graphics.drawString(font, TOOLBAR_KEYS[i], x + TOOLBAR_SLOT - 8, y + TOOLBAR_SLOT - 11, 0xFFFFFF);
            graphics.pose().popPose();
        }
        if (under >= 0) {
            graphics.renderComponentTooltip(font, List.of(Component.translatable("screen.tonydeferro.solder.tool." + under),
                    Component.translatable("screen.tonydeferro.solder.tool_hint." + under).withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        }
    }

    /** A bandeja de componentes: um quadro para cada tipo, com quantos o jogador tem. */
    private void renderTray(GuiGraphics graphics, int mouseX, int mouseY) {
        int under = trayAt(mouseX, mouseY);
        for (int i = 0; i < tray.size(); i++) {
            int x = trayX(i), y = trayY();
            var item = tray.get(i);
            boolean chosen = item.equals(selected);
            graphics.fill(x - 1, y - 1, x + TRAY_SLOT - 1, y + TRAY_SLOT - 1, chosen ? 0xFF50C8FF : under == i ? 0xFFB8C4CC : 0xFF3A3F47);
            graphics.fill(x, y, x + TRAY_SLOT - 2, y + TRAY_SLOT - 2, 0xD01A1D22);
            var stack = WorkbenchBlockEntity.stack(item);
            stack.setCount(Math.max(1, Math.min(count(item), 99)));
            graphics.renderItem(stack, x + 2, y + 2);
            graphics.renderItemDecorations(font, stack, x + 2, y + 2, String.valueOf(count(item)));
        }
        if (under >= 0) graphics.renderTooltip(font, WorkbenchBlockEntity.stack(tray.get(under)).getHoverName(), mouseX, mouseY);
    }

    /** O que está embaixo do mouse: um raio sai da câmera pelo ponto do cursor. */
    private void pick(int mouseX, int mouseY) {
        hovered = null;
        hoveredPad = null;
        hoveredPin = heating;
        hoveredWire = working;
        hoveredEnd = working == null ? -1 : workingEnd;
        hoveredPoint = heating != null ? Wiring.cup(area, heating) : working == null ? null
                : workingTool == Tool.HEAT_GUN ? tubePoint(working, workingEnd, live) : endPoint(working, workingEnd);
        var bench = bench();
        if (heating != null || working != null || !ready() || bench == null || trayAt(mouseX, mouseY) >= 0
                || toolbarAt(mouseX, mouseY) >= 0 || overPanel(mouseX, mouseY)) return;
        var installed = bench.installed().getOrDefault(area.id(), Set.of());
        if (installed.isEmpty()) return;
        var cam = minecraft.gameRenderer.getMainCamera();
        double tan = Math.tan(Math.toRadians(minecraft.options.fov().get() / 2.0));
        double aspect = (double) minecraft.getWindow().getWidth() / minecraft.getWindow().getHeight();
        double nx = 2.0 * mouseX / width - 1, ny = 1 - 2.0 * mouseY / height;
        var look = cam.getLookVector();
        var up = cam.getUpVector();
        var left = cam.getLeftVector();
        var dir = new Vec3(look.x(), look.y(), look.z())
                .add(new Vec3(left.x(), left.y(), left.z()).scale(-nx * aspect * tan))
                .add(new Vec3(up.x(), up.y(), up.z()).scale(ny * tan));
        // Leva o raio para as coordenadas da mesa (pixels, mesa virada para o norte).
        var origin = cam.getPosition().subtract(Vec3.atLowerCornerOf(master)).scale(16);
        var ahead = origin.add(dir.scale(16));
        var o = Assembly.rotate(origin.x, origin.z, 4 - turns);
        var a = Assembly.rotate(ahead.x, ahead.z, 4 - turns);
        double dx = a[0] - o[0], dy = ahead.y - origin.y, dz = a[1] - o[1];
        if (tool != null && tool.onWire()) {
            pickWire(bench, installed, o[0], origin.y, o[1], dx, dy, dz);
            return;
        }
        if (tool != null) {
            // Com ferramenta na mão, só as perninhas acessíveis dos componentes interessam (com o rolo, só os copinhos de fio).
            hoveredPin = Assembly.pinHit(area, installed, bench.pads(area), o[0], origin.y, o[1], dx, dy, dz);
            if (hoveredPin != null && !Assembly.hostAccess(area, installed, hoveredPin.pad().host()).ok()) hoveredPin = null;
            if (hoveredPin != null && tool.wire() && !hoveredPin.pad().terminal()) hoveredPin = null;
            if (hoveredPin != null) hoveredPoint = Wiring.cup(area, hoveredPin);
            return;
        }
        hoveredPad = Assembly.padHit(area, installed, bench.pads(area), selected, o[0], origin.y, o[1], dx, dy, dz);
        if (hoveredPad == null && selected == null) hovered = Assembly.firstHit(area, installed, o[0], origin.y, o[1], dx, dy, dz);
    }

    /** O fio que o raio acerta primeiro (ou o fio que ainda desce até o rolo), e em que parte dele. */
    private void pickWire(WorkbenchBlockEntity bench, Set<String> installed, double ox, double oy, double oz, double dx, double dy, double dz) {
        double bestT = Double.MAX_VALUE;
        for (var wire : bench.wires(area)) {
            var path = WireRenderer.path(area, installed, wire);
            var hit = Wiring.hit(path, ox, oy, oz, dx, dy, dz, .25);
            if (hit != null && hit.t() < bestT) {
                bestT = hit.t();
                hoveredWire = wire;
                hoveredPoint = path.at(hit.s());
                hoveredEnd = hit.s() < Wiring.END_ZONE ? 0 : hit.s() > path.length() - Wiring.END_ZONE ? 1 : -1;
            }
            if (wire.cut()) continue;
            var tail = WireRenderer.reelPath(area, installed, wire);
            hit = Wiring.hit(tail, ox, oy, oz, dx, dy, dz, .25);
            if (hit != null && hit.t() < bestT) {
                bestT = hit.t();
                hoveredWire = wire;
                hoveredPoint = tail.at(hit.s());
                hoveredEnd = 2;
            }
        }
        // Ponta de um copinho tapado por outra peça: não dá para mexer.
        if (hoveredWire != null && (hoveredEnd == 0 || hoveredEnd == 1) && !accessible(Assembly.pinRef(hoveredWire.pin(hoveredEnd)))) {
            hoveredWire = null;
            hoveredPoint = null;
            hoveredEnd = -1;
        }
    }

    /** Enquanto a visão está aberta: a câmera anda a cada quadro, e o corpo do jogador e o contorno de bloco somem. */
    @Mod.EventBusSubscriber(modid = TonyDeFerro.ID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void frame(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.START && active != null) active.place(event.renderTickTime);
        }

        @SubscribeEvent
        public static void hidePlayer(RenderPlayerEvent.Pre event) {
            if (active != null && event.getEntity() == Minecraft.getInstance().player) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void hideHand(net.minecraftforge.client.event.RenderHandEvent event) {
            if (active != null) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void hideOutline(RenderHighlightEvent.Block event) {
            if (active != null) event.setCanceled(true);
        }
    }
}
