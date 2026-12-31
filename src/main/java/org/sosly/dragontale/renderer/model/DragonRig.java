package org.sosly.dragontale.renderer.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.sosly.dragontale.entity.DragonFrame;

public final class DragonRig {
    // The 30x6 strip at (0, 208) wraps around the front and sides of the head.
    private final ModelPart.Cube eyelids = new ModelPart.Cube(0, 201, -8, -6, -10, 16, 6, 7,
        0.04F, 0, 0.05F, false, 256, 256, EnumSet.of(Direction.WEST, Direction.NORTH, Direction.EAST));
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart spine;
    private final Side left;
    private final Side right;

    public DragonRig(ModelPart root) {
        body = root.getChild("body");
        head = root.getChild("head");
        spine = root.getChild("neck");
        left = new Side(root, "left", 1);
        right = new Side(root, "right", -1);
    }

    public void render(DragonFrame frame, PoseStack pose, VertexConsumer vertices, int light, int overlay) {
        body.y = body.getInitialPose().y - frame.chestRise();
        body.yScale = 1 + frame.chestRise() / 24;
        body.render(pose, vertices, light, overlay);
        for (int i = 0; i < DragonFrame.NECK_SEGMENTS; i++) {
            place(spine, frame.neck(i));
            spine.render(pose, vertices, light, overlay);
        }
        for (int i = 0; i < DragonFrame.TAIL_SEGMENTS; i++) {
            place(spine, frame.tail(i));
            spine.render(pose, vertices, light, overlay);
        }
        place(head, frame.head());
        head.render(pose, vertices, light, overlay);
        if (frame.eyesClosed()) {
            pose.pushPose();
            head.translateAndRotate(pose);
            eyelids.compile(pose.last(), vertices, light, overlay, -1);
            pose.popPose();
        }
        var wing = frame.wing();
        var front = frame.leg(true);
        var hind = frame.leg(false);
        left.apply(wing, front, hind);
        right.apply(wing, front, hind);
        left.render(pose, vertices, light, overlay);
        right.render(pose, vertices, light, overlay);
    }

    private static void place(ModelPart part, DragonFrame.Joint joint) {
        part.setPos(joint.x(), joint.y(), joint.z());
        part.setRotation(joint.pitch(), joint.yaw(), 0);
    }

    private static final class Side {
        private final int mirror;
        private final ModelPart wing;
        private final ModelPart tip;
        private final Leg front;
        private final Leg hind;

        Side(ModelPart root, String side, int mirror) {
            this.mirror = mirror;
            wing = root.getChild(side + "_wing");
            tip = wing.getChild(side + "_wing_tip");
            front = new Leg(root, side + "_front");
            hind = new Leg(root, side + "_hind");
        }

        void apply(DragonFrame.Wing angles, DragonFrame.Leg forelegs, DragonFrame.Leg hindlegs) {
            wing.setRotation(angles.pitch(), angles.sweep() * mirror, angles.roll() * mirror);
            wing.zScale = angles.depth();
            tip.zRot = angles.tip() * mirror;
            front.apply(forelegs);
            hind.apply(hindlegs);
        }

        void render(PoseStack pose, VertexConsumer vertices, int light, int overlay) {
            wing.render(pose, vertices, light, overlay);
            front.upper.render(pose, vertices, light, overlay);
            hind.upper.render(pose, vertices, light, overlay);
        }
    }

    private static final class Leg {
        private final ModelPart upper;
        private final ModelPart lower;
        private final ModelPart foot;

        Leg(ModelPart root, String name) {
            upper = root.getChild(name + "_leg");
            lower = upper.getChild(name + "_leg_tip");
            foot = lower.getChild(name + "_foot");
        }

        void apply(DragonFrame.Leg angles) {
            upper.xRot = angles.upper();
            lower.xRot = angles.knee();
            foot.xRot = angles.ankle();
        }
    }
}
