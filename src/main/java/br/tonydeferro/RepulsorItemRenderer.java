package br.tonydeferro;


import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Desenha o repulsor pronto como item: as peças montadas, do mesmo jeito que estavam na mesa, encolhidas para caber. */
final class RepulsorItemRenderer extends BlockEntityWithoutLevelRenderer {
    RepulsorItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {
        super(dispatcher, models);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(.5, .5, .5);
        draw(stack, pose, buffers, light, 1);
        pose.popPose();
    }

    /** O membro montado (com componentes e fios) centrado na origem, com o maior lado medindo `size` blocos. */
    static void draw(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, double size) {
        var area = RepulsorItem.area(stack);
        var limb = RepulsorItem.limb(stack, Circuit.STANDBY);
        var b = LimbModel.bounds(area, limb);
        if (b == null) return;
        float scale = (float) (size * 16 / Math.max(b.maxX() - b.minX(), Math.max(b.maxY() - b.minY(), b.maxZ() - b.minZ())));
        pose.pushPose();
        pose.scale(scale, scale, scale);
        pose.translate(-(b.minX() + b.maxX()) / 32, -(b.minY() + b.maxY()) / 32, -(b.minZ() + b.maxZ()) / 32);
        LimbModel.draw(pose, buffers, light, area, limb);
        pose.popPose();
    }
}
