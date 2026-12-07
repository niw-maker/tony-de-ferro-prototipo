package br.tonydeferro;

import static br.tonydeferro.WorkbenchRenderer.FULL_BRIGHT;
import static br.tonydeferro.WorkbenchRenderer.WHITE;
import static br.tonydeferro.WorkbenchRenderer.box;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;

/**
 * Desenha a parte elétrica de um membro: as garras jacaré da fonte de bancada, as pontas do multímetro (só na visão
 * de perto de quem mede), o brilho da bobina (fraco em espera, tremido sem o estabilizador) e as ondas que saem da lente
 * quando a bobina estabilizada empurra o ar. O circuito é resolvido uma vez por tick e guardado aqui.
 */
final class ElectricRenderer {
    private static final int CLIP_RED = 0xC81E1E, CLIP_BLACK = 0x1C1C20, STEEL = 0xB8BEC6, GLOW = 0x7FE8FF, CORE = 0xE8FCFF;

    private ElectricRenderer() {}

    private record Key(BlockPos pos, String area) {}

    private record Cached(long time, Circuit.Result result) {}

    /** Uma faísca (coordenadas da mesa): voa, cai e se apaga em poucos ticks. */
    private static final class Spark {
        double x, y, z, dx, dy, dz;
        int age;
        final int life;

        Spark(double x, double y, double z, double dx, double dy, double dz, int life) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.life = life;
        }
    }

    private static final Map<Key, List<Spark>> SPARKS = new HashMap<>();
    /** Quanto as presilhas cederam, visto deste jogo (para as faíscas, o estalo e o aviso; quem solta é o servidor). */
    private static final Map<Key, Double> STRAIN = new HashMap<>();

    static double strain(WorkbenchBlockEntity bench, Assembly.Area area) {
        result(bench, area);
        return STRAIN.getOrDefault(new Key(bench.getBlockPos(), area.id()), 0.0);
    }
    /** As peças queimadas da última vez (para soltar o estouro de faíscas quando uma nova queima). */
    private static final Map<Key, Set<String>> BROKEN = new HashMap<>();
    private static final java.util.Random RANDOM = new java.util.Random();

    /** O calor das peças visto deste jogo (só para mostrar: quem queima de verdade é o servidor). */
    private static final Map<Key, Overload> HEAT = new HashMap<>();

    static Overload heat(WorkbenchBlockEntity bench, Assembly.Area area) {
        result(bench, area);
        return HEAT.computeIfAbsent(new Key(bench.getBlockPos(), area.id()), k -> new Overload());
    }

    private static final Map<Key, Cached> CACHE = new HashMap<>();

    /** O circuito deste membro agora (resolvido no máximo uma vez por tick). */
    static Circuit.Result result(WorkbenchBlockEntity bench, Assembly.Area area) {
        long time = bench.getLevel() == null ? 0 : bench.getLevel().getGameTime();
        var key = new Key(bench.getBlockPos(), area.id());
        var cached = CACHE.get(key);
        if (cached != null && cached.time == time) return cached.result;
        if (CACHE.size() > 64) {
            CACHE.clear();
            HEAT.clear();
        }
        var limb = bench.limb(area);
        var result = Circuit.solve(limb, bench.supply(), area.id(), time);
        CACHE.put(key, new Cached(time, result));
        var heat = HEAT.computeIfAbsent(key, k -> new Overload());
        heat.tick(limb, result);
        var shot = Firing.shot(Circuit.coil(limb, result.coilVolts()));
        double strain = shot == null || Firing.intoTable(area) ? Math.max(0, STRAIN.getOrDefault(key, 0.0) - .02)
                : Firing.strain(STRAIN.getOrDefault(key, 0.0), shot.level(), Firing.hold(limb.installed()));
        STRAIN.put(key, Math.min(strain, .99));
        sparks(bench, area, key, limb, result, heat, time);
        return result;
    }

    /**
     * Um tick das faíscas: as que existem voam e caem; nascem novas no cobre exposto em curto, na solda fria que abre
     * com tensão, nas peças quase queimando e um estouro na peça que acabou de queimar. Faísca nova estala baixinho.
     */
    private static void sparks(WorkbenchBlockEntity bench, Assembly.Area area, Key key, Circuit.Limb limb, Circuit.Result result,
                               Overload heat, long time) {
        var list = SPARKS.computeIfAbsent(key, k -> new java.util.ArrayList<>());
        list.removeIf(s -> ++s.age >= s.life);
        for (var s : list) {
            s.x += s.dx;
            s.y += s.dy;
            s.z += s.dz;
            s.dy -= .03;
            s.dx *= .92;
            s.dz *= .92;
        }
        var sources = new java.util.ArrayList<double[]>();
        for (var bare : Circuit.shorts(limb)) {
            double amps = Math.abs(result.between(bare.node(), bare.touches())) / Circuit.BARE_R;
            if (amps > 2 && RANDOM.nextInt(2) == 0) sources.add(Wiring.cup(area, Assembly.pinRef(bare.pin())));
        }
        for (var pin : Circuit.arcing(limb, result, time)) {
            if (RANDOM.nextInt(3) == 0) sources.add(Wiring.cup(area, Assembly.pinRef(pin)));
        }
        heat.heats().forEach((part, h) -> {
            var p = h > .8 && RANDOM.nextInt(4) == 0 ? Overload.where(area, limb, part) : null;
            if (p != null) sources.add(p);
        });
        // Presilhas cedendo: faíscas de metal raspando nelas.
        double strain = STRAIN.getOrDefault(key, 0.0);
        if (strain > 0) {
            for (var clamp : List.of("clamp_left", "clamp_right")) {
                if (limb.installed().contains(clamp) && RANDOM.nextDouble() < strain) {
                    var b = area.place(area.project().slot(clamp).box());
                    sources.add(new double[] {(b.minX() + b.maxX()) / 2, b.maxY(), (b.minZ() + b.maxZ()) / 2});
                }
            }
        }
        for (var p : sources) burst(list, p, 2 + RANDOM.nextInt(3));
        var seen = BROKEN.get(key);
        var broken = limb.broken();
        if (seen != null) {
            for (var part : broken) {
                var p = seen.contains(part) ? null : Overload.where(area, limb, part);
                if (p != null) burst(list, p, 14);
            }
        }
        BROKEN.put(key, new java.util.HashSet<>(broken));
        if (!sources.isEmpty() && time % 3 == 0) crackle(bench, sources.get(0));
    }

    private static void burst(List<Spark> list, double[] p, int count) {
        for (int i = 0; i < count && list.size() < 120; i++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2, speed = .12 + RANDOM.nextDouble() * .25;
            list.add(new Spark(p[0], p[1] + .1, p[2], Math.cos(angle) * speed, .1 + RANDOM.nextDouble() * .25, Math.sin(angle) * speed,
                    5 + RANDOM.nextInt(6)));
        }
    }

    /** Estalo baixinho no lugar da faísca (no mundo, girado com a mesa). */
    private static void crackle(WorkbenchBlockEntity bench, double[] p) {
        var level = bench.getLevel();
        if (level == null) return;
        var flat = Assembly.rotate(p[0], p[2], WorkbenchBlock.turns(bench.getBlockState().getValue(WorkbenchBlock.FACING)));
        var pos = bench.getBlockPos();
        level.playLocalSound(pos.getX() + flat[0] / 16, pos.getY() + p[1] / 16, pos.getZ() + flat[1] / 16, SoundEvents.CANDLE_EXTINGUISH,
                SoundSource.BLOCKS, .35f, 1.6f + RANDOM.nextFloat() * .4f, false);
    }

    static void render(WorkbenchBlockEntity bench, Assembly.Area area, PoseStack pose, MultiBufferSource buffers, int turns,
                       int light, float time) {
        var installed = bench.installed().getOrDefault(area.id(), Set.of());
        if (installed.isEmpty()) return;
        var solid = buffers.getBuffer(RenderType.entitySolid(WHITE));
        var supply = bench.supply();
        if (area.id().equals(supply.area())) {
            if (supply.red() != null) clip(pose, solid, area, supply.red(), true, light, turns);
            if (supply.black() != null) clip(pose, solid, area, supply.black(), false, light, turns);
        }
        if (area.id().equals(bench.control().area()) && bench.pads(area).contains("connector_3")) cable(pose, solid, area, light, turns);
        var closeUp = CloseUp.active != null && CloseUp.active.area == area && CloseUp.active.master.equals(bench.getBlockPos())
                ? CloseUp.active : null;
        if (closeUp != null) {
            if (closeUp.probeRed != null) probe(pose, solid, area, closeUp.probeRed, true, light, turns);
            if (closeUp.probeBlack != null) probe(pose, solid, area, closeUp.probeBlack, false, light, turns);
            if (closeUp.tool != null && closeUp.tool.electric() && closeUp.hoveredPin != null) {
                // A perninha embaixo do mouse ganha um contorno: é ali que a ponta (ou a garra) vai encostar.
                var b = Assembly.pinBox(area, closeUp.hoveredPin, .3, .6).rotate(turns);
                LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), new AABB(b.minX() / 16, b.minY() / 16,
                        b.minZ() / 16, b.maxX() / 16, b.maxY() / 16, b.maxZ() / 16).inflate(.002),
                        closeUp.tool == CloseUp.Tool.CLIPS ? 1 : .6f, .9f, 1, 1);
            }
        }
    }

    /**
     * O brilho da bobina e das peças quentes. Vem depois das peças sólidas: como não grava profundidade, se fosse
     * desenhado antes, a própria peça pintaria por cima dele.
     */
    static void renderGlow(WorkbenchBlockEntity bench, Assembly.Area area, PoseStack pose, MultiBufferSource buffers, int turns, float time) {
        var installed = bench.installed().getOrDefault(area.id(), Set.of());
        if (installed.isEmpty()) return;
        var limb = bench.limb(area);
        var coil = Circuit.coil(limb, result(bench, area).coilVolts());
        var heat = heat(bench, area);
        if (coil.level() > 0) glow(pose, buffers, area, installed, coil, turns, time, heat.heat("coil"));
        overheat(pose, buffers, area, limb, heat, turns, time);
        var sparks = SPARKS.get(new Key(bench.getBlockPos(), area.id()));
        if (sparks == null || sparks.isEmpty()) return;
        // Cada faísca é um risquinho amarelo-claro na direção em que voa, apagando no fim.
        var out = buffers.getBuffer(SmokeRenderType.GLOW);
        for (var s : sparks) {
            float a = 1 - (float) s.age / s.life;
            var trail = List.of(new double[] {s.x, s.y, s.z}, new double[] {s.x - s.dx * 1.5, s.y - s.dy * 1.5, s.z - s.dz * 1.5});
            WireRenderer.tube(pose, out, trail, .035, 0xFFE8A0, a, FULL_BRIGHT, turns, false);
        }
    }

    /** Peças passando do limite: um brilho alaranjado que vai a vermelho vivo e pisca perto de queimar. */
    private static void overheat(PoseStack pose, MultiBufferSource buffers, Assembly.Area area, Circuit.Limb limb, Overload overload,
                                 int turns, float time) {
        if (overload.cold()) return;
        var out = buffers.getBuffer(SmokeRenderType.GLOW);
        var installed = limb.installed();
        overload.heats().forEach((part, heat) -> {
            float a = (float) (Math.min(1, .25 + heat * 1.1) * (heat > .8 ? .7 + .3 * Math.sin(time * 1.7) : 1));
            int color = WireRenderer.lerp(0xFF8A30, 0xFF2010, (float) Math.min(1, heat));
            if (part.equals("coil")) {
                for (var look : area.project().slot(Assembly.COIL_SLOT).look()) {
                    box(pose, out, grow(area.place(look), .06).rotate(turns), color, 1, a, FULL_BRIGHT);
                    box(pose, out, grow(area.place(look), .3).rotate(turns), color, 1, a * .35f, FULL_BRIGHT);
                }
            } else if (part.startsWith("wire:")) {
                for (var wire : limb.wires()) {
                    if (!Overload.wire(wire).equals(part)) continue;
                    WireRenderer.tube(pose, out, WireRenderer.path(area, installed, wire).points(), WireRenderer.WIRE_RADIUS * 1.6, color, a,
                            FULL_BRIGHT, turns, false);
                }
            } else {
                var pad = Assembly.pad(part);
                if (pad != null) box(pose, out, grow(Assembly.onHost(area, pad.host(), pad.box()), .08).rotate(turns), color, 1, a, FULL_BRIGHT);
            }
        });
    }

    /**
     * Garra jacaré em pé: os dentes de aço mordem o copinho por cima, a capa colorida sobe e o cabo faz a curva para
     * fora do membro (do lado mais perto), para não passar por cima das peças.
     */
    private static void clip(PoseStack pose, VertexConsumer solid, Assembly.Area area, String pin, boolean red, int light, int turns) {
        var ref = Assembly.pinRef(pin);
        if (ref == null) return;
        var p = Wiring.cup(area, ref);
        int color = red ? CLIP_RED : CLIP_BLACK;
        // O lado sai do centro do componente (não da perninha), para as duas garras dele seguirem juntas.
        var pad = Assembly.onHost(area, ref.pad().host(), ref.pad().box());
        double side = (pad.minZ() + pad.maxZ()) / 2 < Assembly.center(area)[2] - .5 ? -1 : 1;
        // Dentes (duas mandíbulas de aço) e a mola.
        part(pose, solid, p, -.17, -.12, -.2, .17, .25, -.08, STEEL, light, turns);
        part(pose, solid, p, -.17, -.12, .08, .17, .25, .2, STEEL, light, turns);
        part(pose, solid, p, -.12, .25, -.16, .12, .5, .16, STEEL, light, turns);
        // Capa de borracha colorida, um pouco mais larga em cima (onde o dedo aperta).
        part(pose, solid, p, -.2, .5, -.22, .2, 1.35, .22, color, light, turns);
        part(pose, solid, p, -.24, 1.0, -.26, .24, 1.2, .26, color, light, turns);
        var cable = List.of(new double[] {p[0], p[1] + 1.35, p[2]}, new double[] {p[0], p[1] + 2.4, p[2] + side * .4},
                new double[] {p[0], p[1] + 3.2, p[2] + side * 2.2}, new double[] {p[0], p[1] + 3.6, p[2] + side * 6.0});
        WireRenderer.tube(pose, solid, cable, .12, color, light, turns, true);
    }

    /**
     * O cabo do painel de testes: o plugue preto encaixado na boca do conector de controle (na borda da placa) e o
     * cabo cinza saindo para fora do membro.
     */
    /** O plugue do cabo do painel, encaixado na boca do conector de controle (coordenadas da placa). */
    static final Assembly.Box CONSOLE_PLUG = new Assembly.Box(6.0, .05, 1.55, 6.7, .45, 2.45);

    private static void cable(PoseStack pose, VertexConsumer solid, Assembly.Area area, int light, int turns) {
        var plug = Assembly.onHost(area, Assembly.BOARD_SLOT, CONSOLE_PLUG);
        box(pose, solid, plug.rotate(turns), 0x26262A, 1, 1, light);
        double x = plug.maxX(), y = (plug.minY() + plug.maxY()) / 2, z = (plug.minZ() + plug.maxZ()) / 2;
        double side = z < Assembly.center(area)[2] ? -1 : 1;
        var cable = List.of(new double[] {x, y, z}, new double[] {x + .8, y + .3, z}, new double[] {x + 1.2, y + 2.5, z + side * 1.5},
                new double[] {x + 1.4, y + 6.0, z + side * 5.0});
        WireRenderer.tube(pose, solid, cable, .14, 0x5A5E66, light, turns, true);
    }

    /** Ponta do multímetro: agulha de aço encostada na perninha, cabo isolado colorido e o fio subindo. */
    private static void probe(PoseStack pose, VertexConsumer solid, Assembly.Area area, Assembly.PinRef ref, boolean red, int light, int turns) {
        var p = Wiring.cup(area, ref);
        int color = red ? CLIP_RED : CLIP_BLACK;
        double side = red ? -.5 : .5;
        WireRenderer.tube(pose, solid, List.of(new double[] {p[0], p[1] - .08, p[2]}, new double[] {p[0], p[1] + .7, p[2] + side * .15}),
                .035, STEEL, light, turns, true);
        WireRenderer.tube(pose, solid, List.of(new double[] {p[0], p[1] + .7, p[2] + side * .15},
                new double[] {p[0] - .3, p[1] + 2.6, p[2] + side * .9}), .16, color, light, turns, true);
        WireRenderer.tube(pose, solid, List.of(new double[] {p[0] - .3, p[1] + 2.6, p[2] + side * .9},
                new double[] {p[0] - .5, p[1] + 4.0, p[2] + side * 1.6}, new double[] {p[0] - .6, p[1] + 7.0, p[2] + side * 2.2}),
                .07, color, light, turns, true);
    }

    /**
     * O brilho da bobina: luz azulada somada em volta dela e da lente (aditiva, então aparece como luz, não como
     * vidro), mais forte com mais tensão. Sem o estabilizador ela treme sem ritmo; firme, pulsa de leve. Empurrando,
     * saem anéis redondos da lente na direção do disparo, crescendo e sumindo.
     */
    private static void glow(PoseStack pose, MultiBufferSource buffers, Assembly.Area area, Set<String> installed, Circuit.Coil coil,
                             int turns, float time, double coilHeat) {
        var out = buffers.getBuffer(SmokeRenderType.GLOW);
        long tick = (long) time;
        double level = Math.min(coil.level(), 1.3);
        double flicker = coil.steady() ? .9 + .1 * Math.sin(time * .5) : .2 + 1.0 * Circuit.noise(area.id() + "coil", tick);
        // Esquentando demais, o azul cede lugar ao laranja do cobre em brasa.
        float alpha = (float) (Math.min(.7, (.08 + .4 * level) * flicker) * (1 - .75 * Math.min(1, coilHeat / .6)));
        var project = area.project();
        for (var look : project.slot(Assembly.COIL_SLOT).look()) {
            box(pose, out, grow(area.place(look), .05).rotate(turns), GLOW, 1, alpha, FULL_BRIGHT);
            box(pose, out, grow(area.place(look), .25 + .15 * level).rotate(turns), GLOW, 1, alpha * .35f, FULL_BRIGHT);
        }
        var lens = project.slot("lens");
        if (lens == null || !installed.contains("lens")) return;
        for (var look : lens.look()) box(pose, out, grow(area.place(look), .04).rotate(turns), GLOW, 1, Math.min(.45f, alpha * .7f), FULL_BRIGHT);
        if (!coil.push()) return;
        // O raio: um núcleo branco e um halo azul, tremendo de leve, até o alcance do disparo.
        var shot = Firing.shot(coil);
        var beam = Firing.beam(area);
        double length = shot.reach() * 16, wobble = .9 + .1 * Math.sin(time * 1.9);
        var from = beam[0];
        var to = new double[] {from[0] + beam[1][0] * length, from[1] + beam[1][1] * length, from[2] + beam[1][2] * length};
        WireRenderer.tube(pose, out, List.of(from, to), .35 * wobble, CORE, .9f, FULL_BRIGHT, turns, false);
        WireRenderer.tube(pose, out, List.of(from, to), 1.1 * wobble * Math.min(1.6, shot.level()), GLOW, .28f, FULL_BRIGHT, turns, false);
        var face = area.place(lens.box());
        boolean up = lens.dir() == Assembly.Dir.UP;
        double cx = up ? (face.minX() + face.maxX()) / 2 : face.maxX(), cy = up ? face.maxY() : (face.minY() + face.maxY()) / 2;
        double cz = (face.minZ() + face.maxZ()) / 2;
        for (int k = 0; k < 4; k++) {
            double phase = ((time / 16.0) + k / 4.0) % 1;
            double power = Math.max(1, Math.min(coil.level(), 2.5));
            double radius = (1.0 + 2.6 * phase) * (.7 + .3 * power), gap = (.2 + 3.8 * phase) * power;
            float a = (float) Math.min(.9, .55 * Math.sin(Math.PI * phase) * Math.min(1, level) * (.8 + .2 * power));
            var ring = new java.util.ArrayList<double[]>();
            for (int i = 0; i <= 24; i++) {
                double angle = Math.PI * 2 * i / 24, u = Math.cos(angle) * radius, w = Math.sin(angle) * radius;
                ring.add(up ? new double[] {cx + u, cy + gap, cz + w} : new double[] {cx + gap, cy + u, cz + w});
            }
            WireRenderer.tube(pose, out, ring, .07, CORE, a, FULL_BRIGHT, turns, false);
        }
    }

    private static Assembly.Box grow(Assembly.Box b, double d) {
        return new Assembly.Box(b.minX() - d, b.minY() - d, b.minZ() - d, b.maxX() + d, b.maxY() + d, b.maxZ() + d);
    }

    /** Uma caixa relativa ao ponto do copinho. */
    private static void part(PoseStack pose, VertexConsumer out, double[] p, double x1, double y1, double z1, double x2, double y2, double z2,
                             int color, int light, int turns) {
        box(pose, out, new Assembly.Box(p[0] + x1, p[1] + y1, p[2] + z1, p[0] + x2, p[1] + y2, p[2] + z2).rotate(turns), color, 1, 1, light);
    }
}
