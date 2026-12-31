package org.sosly.dragontale.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonAnimation;
import org.sosly.dragontale.renderer.model.DragonModel;

public final class DragonRenderer extends EntityRenderer<BaseDragon> {
    private final DragonModel model;

    public DragonRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new DragonModel(context.bakeLayer(ModelLayers.ENDER_DRAGON));
    }

    @Override
    public ResourceLocation getTextureLocation(BaseDragon dragon) {
        return dragon.getSkin();
    }

    @Override
    public void render(BaseDragon dragon, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        DragonAnimation animation = dragon.animation();
        float frame = dragon.isDeadOrDying() || dragon.isHoldingPose() ? 1 : partialTick;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-animation.yaw(7, frame)));
        pose.mulPose(Axis.XP.rotationDegrees(animation.pitch(frame)));
        pose.translate(0, 1.501F, 1);
        pose.scale(-1, -1, 1);
        model.prepare(animation, frame);
        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(dragon)));
        model.renderToBuffer(pose, vertices, light, OverlayTexture.pack(0, OverlayTexture.v(dragon.hurtTime > 0)));
        pose.popPose();
        super.render(dragon, yaw, partialTick, pose, buffers, light);
    }
}
