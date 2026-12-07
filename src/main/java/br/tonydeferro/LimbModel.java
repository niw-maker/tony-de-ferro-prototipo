package br.tonydeferro;

import static br.tonydeferro.WorkbenchRenderer.FULL_BRIGHT;
import static br.tonydeferro.WorkbenchRenderer.WHITE;
import static br.tonydeferro.WorkbenchRenderer.box;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/**
 * O membro montado, desenhado como estava na mesa (coordenadas da mesa, pixels): peças, componentes encaixados e o
 * chicote. Serve para o repulsor pronto como item e para o repulsor vestido, preso no braço ou na perna: é uma versão
 * de testes, com tudo à mostra.
 */
final class LimbModel {
    private LimbModel() {}

    static void draw(PoseStack pose, MultiBufferSource buffers, int light, Assembly.Area area, Circuit.Limb limb) {
        var solid = buffers.getBuffer(RenderType.entitySolid(WHITE));
        var installed = limb.installed();
        for (var slot : area.project().slots()) {
            if (!installed.contains(slot.id())) continue;
            int color = limb.broken(slot.id()) ? WorkbenchRenderer.BURNT_COIL : slot.color();
            for (var look : slot.look()) box(pose, solid, area.place(look), color, 1, 1, slot.glow() ? FULL_BRIGHT : light);
        }
        for (var pad : Assembly.PADS) {
            if (!Assembly.present(limb.pads(), pad) || !installed.contains(pad.host())) continue;
            boolean burnt = limb.broken(pad.id());
            int color = !burnt ? pad.color() : pad.id().equals("chip") ? WorkbenchRenderer.BURNT_CHIP : WorkbenchRenderer.BURNT_CAP;
            for (var look : pad.look()) box(pose, solid, Assembly.onHost(area, pad.host(), look), color, 1, 1, light);
        }
        for (var mark : Assembly.marks(Assembly.BOARD_SLOT)) {
            if (installed.contains(Assembly.BOARD_SLOT)) box(pose, solid, Assembly.onHost(area, Assembly.BOARD_SLOT, mark.box()), mark.color(), 1, 1, light);
        }
        for (var wire : limb.wires()) {
            int color = limb.broken(Overload.wire(wire)) ? WireRenderer.MELTED : wire.red() ? WireRenderer.RED : WireRenderer.BLACK;
            WireRenderer.tube(pose, solid, WireRenderer.path(area, installed, wire).points(), WireRenderer.WIRE_RADIUS, color, light, 0, true);
        }
    }

    /** A caixa de tudo o que está montado (coordenadas da mesa), para centralizar o desenho. */
    static Assembly.Box bounds(Assembly.Area area, Circuit.Limb limb) {
        double x1 = 1e9, y1 = 1e9, z1 = 1e9, x2 = -1e9, y2 = -1e9, z2 = -1e9;
        for (var slot : area.project().slots()) {
            if (!limb.installed().contains(slot.id())) continue;
            var b = area.place(slot.box());
            x1 = Math.min(x1, b.minX());
            y1 = Math.min(y1, b.minY());
            z1 = Math.min(z1, b.minZ());
            x2 = Math.max(x2, b.maxX());
            y2 = Math.max(y2, b.maxY());
            z2 = Math.max(z2, b.maxZ());
        }
        return x1 > x2 ? null : new Assembly.Box(x1, y1, z1, x2, y2, z2);
    }
}
