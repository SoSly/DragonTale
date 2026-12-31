package org.sosly.dragontale.renderer.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import org.sosly.dragontale.entity.animation.DragonAnimation;

public final class DragonModel extends EnderDragonRenderer.DragonModel {
    private final ModelPart head;
    private final ModelPart jaw;
    private DragonAnimation animation;

    public DragonModel(ModelPart root) {
        super(root);
        head = root.getChild("head");
        jaw = head.getChild("jaw");
    }

    public void prepare(DragonAnimation animation, float partialTick) {
        this.animation = animation;
        // DragonModelMixin supplies this model's animation inputs instead of a vanilla boss.
        prepareMobModel(null, 0, 0, partialTick);
    }

    public DragonAnimation animation() {
        return animation;
    }

    public void applyHeadPose() {
        head.xRot += animation.headPitch();
        jaw.xRot += animation.jawOpening();
    }
}
