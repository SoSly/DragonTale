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
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonAnimation;
import org.sosly.dragontale.renderer.model.DragonModel;
import org.sosly.dragontale.renderer.model.DragonRig;

public final class DragonRenderer extends EntityRenderer<BaseDragon> {
    private static final ResourceLocation EYELIDS = ResourceLocation.fromNamespaceAndPath(
        DragonTale.MOD_ID, "textures/entity/dragon/eyelids.png");
    private final DragonModel model;
    private final DragonRig rig;

    public DragonRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new DragonModel(context.bakeLayer(ModelLayers.ENDER_DRAGON));
        rig = new DragonRig(context.bakeLayer(ModelLayers.ENDER_DRAGON));
    }

    @Override
    public ResourceLocation getTextureLocation(BaseDragon dragon) {
        return dragon.getSkin();
    }

    @Override
    public void render(BaseDragon dragon, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        DragonAnimation animation = dragon.animation();
        float tick = dragon.isDeadOrDying() || dragon.isHoldingPose() ? 1 : partialTick;
        var frame = animation.frame(tick);
        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(dragon)));
        int overlay = OverlayTexture.pack(0, OverlayTexture.v(dragon.hurtTime > 0));
        pose.pushPose();
        if (frame == null) {
            pose.mulPose(Axis.YP.rotationDegrees(-animation.yaw(7, tick)));
            pose.mulPose(Axis.XP.rotationDegrees(animation.pitch(tick)));
            pose.translate(0, 1.501F, 1);
            pose.scale(-1, -1, 1);
            model.prepare(animation, tick);
            model.renderToBuffer(pose, vertices, light, overlay);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(-animation.yaw(0, tick)));
            pose.translate(0, frame.height() / 16, -0.5F);
            pose.mulPose(Axis.XP.rotation(frame.pitch()));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1, -1.5F);
            rig.render(frame, pose, vertices, light, overlay);
            if (frame.eyesClosed()) {
                rig.renderEyelids(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(EYELIDS)), light, overlay);
            }
        }
        pose.popPose();
        super.render(dragon, yaw, partialTick, pose, buffers, light);
    }
}
