package br.tonydeferro;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Desenha as peças montadas (cubos coloridos provisórios) e o holograma de onde vai a peça que o jogador segura. */
final class WorkbenchRenderer implements BlockEntityRenderer<WorkbenchBlockEntity> {
    static final ResourceLocation WHITE = TonyDeFerro.id("textures/misc/white.png");
    static final int FULL_BRIGHT = 0xF000F0;
    /** Cor da bobina queimada (cobre torrado), do chip e do capacitor queimados e da mancha de queimado na placa. */
    static final int BURNT_COIL = 0x2E1E16, BURNT_CHIP = 0x3A2A22, BURNT_CAP = 0x4A3A30, SCORCH = 0x2A2016, LEAK = 0x8A6A3A;
    /** Contorno branco de uma caixa (coordenadas da mesa, pixels), para o holograma chamar atenção. */
    private static void outline(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer lines, Assembly.Box b, float alpha) {
        var edges = new AABB(b.minX() / 16, b.minY() / 16, b.minZ() / 16, b.maxX() / 16, b.maxY() / 16, b.maxZ() / 16).inflate(.004);
        LevelRenderer.renderLineBox(pose, lines, edges, 1, 1, 1, alpha);
    }

    /** Até onde o jogador vê o holograma (em blocos, a partir do canto principal da mesa). */
    private static final double HOLOGRAM_RANGE = 10;

    @Override
    public void render(WorkbenchBlockEntity bench, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = bench.getLevel();
        if (level == null) return;
        int turns = WorkbenchBlock.turns(bench.getBlockState().getValue(WorkbenchBlock.FACING));
        int partLight = LevelRenderer.getLightColor(level, bench.getBlockPos().above());
        float time = level.getGameTime() + partialTick;
        var solid = buffers.getBuffer(RenderType.entitySolid(WHITE));
        for (var area : Assembly.AREAS) {
            for (var slot : area.project().slots()) {
                if (!bench.has(area, slot)) continue;
                // A lente do repulsor brilha sozinha, pulsando de leve.
                float shine = slot.glow() ? .85f + .15f * (float) Math.sin(time * .2f) : 1;
                for (var look : slot.look()) {
                    int color = bench.broken(area).contains(slot.id()) ? BURNT_COIL : slot.color();
                    box(pose, solid, area.place(look).rotate(turns), color, shine, 1, slot.glow() ? FULL_BRIGHT : partLight);
                }
                if (slot.id().equals(Assembly.BATTERY_SLOT) && bench.broken(area).contains(slot.id())) {
                    // Bateria estufada: a tampa incha no meio.
                    var b = area.place(slot.box());
                    box(pose, solid, new Assembly.Box(b.minX() + .6, b.maxY(), b.minZ() + .5, b.maxX() - .6, b.maxY() + .45, b.maxZ() - .5)
                            .rotate(turns), BURNT_COIL, 1, 1, partLight);
                    box(pose, solid, new Assembly.Box(b.minX() + 1.4, b.maxY() + .45, b.minZ() + 1.1, b.maxX() - 1.4, b.maxY() + .7,
                            b.maxZ() - 1.1).rotate(turns), BURNT_COIL, 1, 1, partLight);
                }
            }
        }
        // Placa e bateria: as marcas fixas (trilhas, terminais), os encaixes livres e os componentes já encaixados.
        var closeUp = CloseUp.active;
        for (var area : Assembly.AREAS) {
            var pads = bench.pads(area);
            for (var host : Assembly.HOSTS) {
                if (!bench.has(area, area.project().slot(host))) continue;
                for (var mark : Assembly.marks(host)) {
                    box(pose, solid, Assembly.onHost(area, host, mark.box()).rotate(turns), mark.color(), 1, 1, partLight);
                }
            }
            for (var pad : Assembly.PADS) {
                if (!bench.has(area, area.project().slot(pad.host()))) continue;
                if (Assembly.present(pads, pad)) {
                    boolean burnt = bench.broken(area).contains(pad.id());
                    int color = !burnt ? pad.color() : pad.id().equals("chip") ? BURNT_CHIP : BURNT_CAP;
                    for (var look : pad.look()) box(pose, solid, Assembly.onHost(area, pad.host(), look).rotate(turns), color, 1, 1, partLight);
                    if (burnt) {
                        // Mancha de queimado na placa em volta, e o capacitor estufado vazando por cima.
                        var b = pad.box();
                        box(pose, solid, Assembly.onHost(area, pad.host(), new Assembly.Box(b.minX() - .35, 0, b.minZ() - .35,
                                b.maxX() + .35, .04, b.maxZ() + .35)).rotate(turns), SCORCH, 1, 1, partLight);
                        if (!pad.id().equals("chip")) {
                            box(pose, solid, Assembly.onHost(area, pad.host(), new Assembly.Box(b.minX() + .1, b.maxY(), b.minZ() + .1,
                                    b.maxX() - .1, b.maxY() + .18, b.maxZ() - .1)).rotate(turns), LEAK, 1, 1, partLight);
                        }
                    }
                } else if (pad.host().equals(Assembly.BOARD_SLOT) && pad.needs() == null) {
                    var b = pad.box();
                    var mark = new Assembly.Box(b.minX(), 0, b.minZ(), b.maxX(), .03, b.maxZ());
                    box(pose, solid, Assembly.onHost(area, pad.host(), mark).rotate(turns), Assembly.PAD_GOLD, 1, 1, partLight);
                }
            }
            // Com um componente escolhido na visão de perto, os encaixes livres que o aceitam ganham holograma.
            if (closeUp != null && closeUp.selected != null && closeUp.area == area && closeUp.master.equals(bench.getBlockPos())) {
                float pulse = .5f + .5f * (float) Math.sin(time * .15f);
                var glow = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
                for (var pad : Assembly.PADS) {
                    if (pads.contains(pad.id()) || !closeUp.selected.equals(pad.item())) continue;
                    if (!bench.has(area, area.project().slot(pad.host()))) continue;
                    if (pad.needs() != null && !pads.contains(pad.needs())) continue;
                    float alpha = pad == closeUp.hoveredPad ? .55f : .18f + .14f * pulse;
                    for (var look : pad.look()) {
                        box(pose, glow, Assembly.onHost(area, pad.host(), look).rotate(turns), 0x50C8FF, 1, alpha, FULL_BRIGHT);
                    }
                }
            }
            // Com o cabo do painel (C) na mão: o holograma de onde ele encaixa. Com o conector de controle na placa, um
            // plugue fantasma na boca dele; sem o conector, o lugar dele na placa (é preciso montar antes).
            if (closeUp != null && closeUp.tool == CloseUp.Tool.CABLE && closeUp.area == area && closeUp.master.equals(bench.getBlockPos())
                    && bench.has(area, area.project().slot(Assembly.BOARD_SLOT)) && !area.id().equals(bench.control().area())) {
                float pulse = .5f + .5f * (float) Math.sin(time * .15f);
                var glow = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
                var lines = buffers.getBuffer(RenderType.lines());
                if (pads.contains("connector_3")) {
                    var plug = Assembly.onHost(area, Assembly.BOARD_SLOT, ElectricRenderer.CONSOLE_PLUG).rotate(turns);
                    box(pose, glow, plug, 0x50C8FF, 1, .45f + .35f * pulse, FULL_BRIGHT);
                    outline(pose, lines, plug, .6f + .4f * pulse);
                } else {
                    var connector = Assembly.pad("connector_3");
                    var place = Assembly.onHost(area, connector.host(), connector.box()).rotate(turns);
                    for (var look : connector.look()) {
                        box(pose, glow, Assembly.onHost(area, connector.host(), look).rotate(turns), 0xFFB040, 1, .35f + .3f * pulse, FULL_BRIGHT);
                    }
                    outline(pose, lines, place, .6f + .4f * pulse);
                }
            }
        }
        // Perninhas, soldas e ferramentas de solda.
        for (var area : Assembly.AREAS) {
            SolderRenderer.render(bench, area, pose, buffers, turns, partLight, time);
            WireRenderer.render(bench, area, pose, buffers, turns, partLight, time);
            ElectricRenderer.render(bench, area, pose, buffers, turns, partLight, time);
        }
        // Brilhos e fumaça por último, com as peças sólidas já na tela: eles não gravam profundidade, e uma peça
        // desenhada depois pintaria por cima deles.
        if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(RenderType.entitySolid(WHITE));
        for (var area : Assembly.AREAS) ElectricRenderer.renderGlow(bench, area, pose, buffers, turns, time);
        if (closeUp != null && closeUp.master.equals(bench.getBlockPos())) SolderRenderer.smoke(closeUp, pose, buffers, turns);
        // Na visão de perto, a peça (ou o componente) embaixo do mouse ganha um contorno branco.
        if (closeUp != null && closeUp.hoveredPad != null && closeUp.master.equals(bench.getBlockPos())) {
            var lines = buffers.getBuffer(RenderType.lines());
            var b = Assembly.onHost(closeUp.area, closeUp.hoveredPad.host(), closeUp.hoveredPad.box()).rotate(turns);
            var edges = new AABB(b.minX() / 16, b.minY() / 16, b.minZ() / 16, b.maxX() / 16, b.maxY() / 16, b.maxZ() / 16).inflate(.003);
            LevelRenderer.renderLineBox(pose, lines, edges, 1, 1, 1, .9f);
        }
        if (closeUp != null && closeUp.hovered != null && closeUp.master.equals(bench.getBlockPos())) {
            var lines = buffers.getBuffer(RenderType.lines());
            for (var look : closeUp.hovered.look()) {
                var b = closeUp.area.place(look).rotate(turns);
                var edges = new AABB(b.minX() / 16, b.minY() / 16, b.minZ() / 16, b.maxX() / 16, b.maxY() / 16, b.maxZ() / 16).inflate(.004);
                LevelRenderer.renderLineBox(pose, lines, edges, 1, 1, 1, .9f);
            }
        }
        var player = Minecraft.getInstance().player;
        if (player == null || player.distanceToSqr(Vec3.atCenterOf(bench.getBlockPos())) > HOLOGRAM_RANGE * HOLOGRAM_RANGE) return;
        var holograms = Assembly.holograms(bench.installed(), WorkbenchBlock.itemId(player.getMainHandItem()));
        if (holograms.isEmpty()) return;
        // Pulsa devagar, como uma projeção.
        float pulse = .5f + .5f * (float) Math.sin(time * .15f);
        var glow = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        var lines = buffers.getBuffer(RenderType.lines());
        for (var spot : holograms) {
            for (var look : spot.slot().look()) {
                box(pose, glow, spot.area().place(look).rotate(turns), 0x50C8FF, 1, .18f + .14f * pulse, FULL_BRIGHT);
            }
            var b = spot.box().rotate(turns);
            var edges = new AABB(b.minX() / 16, b.minY() / 16, b.minZ() / 16, b.maxX() / 16, b.maxY() / 16, b.maxZ() / 16).inflate(.002);
            LevelRenderer.renderLineBox(pose, lines, edges, .55f, .9f, 1, .6f + .4f * pulse);
        }
    }

    /** Um cubo de cor única, com as faces viradas para fora (as normais dão o sombreado). */
    static void box(PoseStack pose, VertexConsumer out, Assembly.Box b, int rgb, float shade, float alpha, int light) {
        float x1 = (float) b.minX() / 16, y1 = (float) b.minY() / 16, z1 = (float) b.minZ() / 16;
        float x2 = (float) b.maxX() / 16, y2 = (float) b.maxY() / 16, z2 = (float) b.maxZ() / 16;
        float r = (rgb >> 16 & 255) / 255f * shade, g = (rgb >> 8 & 255) / 255f * shade, bl = (rgb & 255) / 255f * shade;
        var q = new Quad(pose, out, r, g, bl, alpha, light);
        q.face(0, 1, 0, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
        q.face(0, -1, 0, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
        q.face(0, 0, -1, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1);
        q.face(0, 0, 1, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
        q.face(-1, 0, 0, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
        q.face(1, 0, 0, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2);
    }

    private record Quad(PoseStack pose, VertexConsumer out, float r, float g, float b, float a, int light) {
        void face(float nx, float ny, float nz, float... corners) {
            var matrix = pose.last().pose();
            var normal = pose.last().normal();
            for (int i = 0; i < 12; i += 3) {
                out.vertex(matrix, corners[i], corners[i + 1], corners[i + 2]).color(r, g, b, a).uv(0, 0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, nx, ny, nz).endVertex();
            }
        }
    }
}
