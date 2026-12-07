package br.tonydeferro;

import static br.tonydeferro.WorkbenchRenderer.FULL_BRIGHT;
import static br.tonydeferro.WorkbenchRenderer.WHITE;
import static br.tonydeferro.WorkbenchRenderer.box;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Desenha o membro solto: as mesmas peças da mesa, rodopiando, com a lente acesa enquanto a bobina empurra. */
final class LooseLimbRenderer extends EntityRenderer<LooseLimb> {
    LooseLimbRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(LooseLimb limb, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        var project = limb.project();
        var parts = limb.parts();
        // O centro das peças montadas, para o rodopio girar em volta dele.
        double x1 = 1e9, y1 = 1e9, z1 = 1e9, x2 = -1e9, y2 = -1e9, z2 = -1e9;
        for (var slot : project.slots()) {
            if (!parts.contains(slot.id())) continue;
            var b = slot.box();
            x1 = Math.min(x1, b.minX());
            y1 = Math.min(y1, b.minY());
            z1 = Math.min(z1, b.minZ());
            x2 = Math.max(x2, b.maxX());
            y2 = Math.max(y2, b.maxY());
            z2 = Math.max(z2, b.maxZ());
        }
        if (x1 > x2) return;
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partialTick, limb.spinXOld, limb.spinX)));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, limb.spinZOld, limb.spinZ)));
        pose.translate(-(x1 + x2) / 32, -(y1 + y2) / 32, -(z1 + z2) / 32);
        var solid = buffers.getBuffer(RenderType.entitySolid(WHITE));
        for (var slot : project.slots()) {
            if (!parts.contains(slot.id())) continue;
            for (var look : slot.look()) box(pose, solid, look, slot.color(), 1, 1, slot.glow() ? FULL_BRIGHT : light);
        }
        if (limb.thrusting() && parts.contains("lens")) {
            var glow = buffers.getBuffer(SmokeRenderType.GLOW);
            for (var look : project.slot("lens").look()) {
                box(pose, glow, new Assembly.Box(look.minX() - .4, look.minY() - .4, look.minZ() - .4, look.maxX() + .4, look.maxY() + .4,
                        look.maxZ() + .4), 0x7FE8FF, 1, .6f, FULL_BRIGHT);
            }
        }
        pose.popPose();
        super.render(limb, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(LooseLimb limb) {
        return WHITE;
    }
}
