package org.sosly.dragontale.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.animation.DragonAnimation;
import org.sosly.dragontale.entity.animation.DragonFrame;

public enum DragonHitbox {
    HEAD(1, 1), NECK(3, 3), BODY(5, 3), LEFT_WING(4, 2), RIGHT_WING(4, 2),
    TAIL_BASE(2, 2), TAIL_MIDDLE(2, 2), TAIL_TIP(2, 2);

    private final EntityDimensions dimensions;

    DragonHitbox(float width, float height) {
        dimensions = EntityDimensions.scalable(width, height);
    }

    public EntityDimensions dimensions() {
        return dimensions;
    }

    public float damage(float amount) {
        return this == HEAD ? amount : amount / 4 + Math.min(amount, 1);
    }

    Vec3 offset(DragonAnimation animation) {
        float yaw = animation.bodyYaw(1) * Mth.DEG_TO_RAD;
        DragonFrame frame = animation.frame(1);
        if (frame != null) {
            return offset(frame, yaw, animation.bank(1));
        }
        float pitch = animation.pitch(1) * Mth.DEG_TO_RAD;
        return switch (this) {
            case BODY -> new Vec3(0, 0, -0.5).yRot(-yaw);
            case LEFT_WING, RIGHT_WING -> new Vec3(this == LEFT_WING ? 4.5 : -4.5, 2, 0).yRot(-yaw);
            case HEAD, NECK -> {
                double reach = this == HEAD ? 6.5 : 5.5;
                double height = animation.headHeight() + reach * Mth.sin(pitch);
                yield new Vec3(0, height, -reach * Mth.cos(pitch)).yRot(-yaw);
            }
            case TAIL_BASE -> tail(animation, pitch, yaw, 0);
            case TAIL_MIDDLE -> tail(animation, pitch, yaw, 1);
            case TAIL_TIP -> tail(animation, pitch, yaw, 2);
        };
    }

    private Vec3 offset(DragonFrame frame, float yaw, float bank) {
        double pivot = frame.height() / 16;
        Vec3 offset = posedOffset(frame).subtract(0, pivot, 0).zRot(-bank).add(0, pivot, 0);
        return offset.yRot(-yaw).subtract(0, dimensions.height() / 2, 0);
    }

    private Vec3 posedOffset(DragonFrame frame) {
        return switch (this) {
            case BODY -> frame.worldOffset(0, 16, 24);
            case LEFT_WING, RIGHT_WING -> {
                var wing = frame.wing();
                float reach = 52 * Mth.cos(wing.sweep());
                float span = 12 + reach * Mth.cos(wing.roll());
                yield frame.worldOffset(this == LEFT_WING ? -span : span, 5 + reach * Mth.sin(wing.roll()), 2 - 52 * Mth.sin(wing.sweep()));
            }
            case HEAD -> center(frame, frame.head());
            case NECK -> center(frame, frame.neck(3));
            case TAIL_BASE -> center(frame, frame.tail(3));
            case TAIL_MIDDLE -> center(frame, frame.tail(6));
            case TAIL_TIP -> center(frame, frame.tail(10));
        };
    }

    private static Vec3 center(DragonFrame frame, DragonFrame.Joint joint) {
        return frame.worldOffset(joint.x(), joint.y(), joint.z());
    }

    private static Vec3 tail(DragonAnimation animation, float pitch, float yaw, int segment) {
        int age = 12 + 2 * segment;
        float bend = animation.yaw(age, 1) - animation.yaw(5, 1);
        double reach = 2 * (segment + 1);
        double height = animation.height(age, 1) - animation.height(5, 1) + 1.5 - (reach + 1.5) * Mth.sin(pitch);
        return new Vec3(0, height, 1.5 * Mth.cos(pitch)).yRot(-yaw)
            .add(new Vec3(0, 0, reach * Mth.cos(pitch)).yRot(-yaw - bend * Mth.DEG_TO_RAD));
    }
}
