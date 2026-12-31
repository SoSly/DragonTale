package org.sosly.dragontale.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.Vec3;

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
        float yaw = animation.yaw(0, 1) * Mth.DEG_TO_RAD;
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

    private static Vec3 tail(DragonAnimation animation, float pitch, float yaw, int segment) {
        int age = 12 + 2 * segment;
        float bend = animation.yaw(age, 1) - animation.yaw(5, 1);
        double reach = 2 * (segment + 1);
        double height = animation.height(age, 1) - animation.height(5, 1) + 1.5 - (reach + 1.5) * Mth.sin(pitch);
        return new Vec3(0, height, 1.5 * Mth.cos(pitch)).yRot(-yaw)
            .add(new Vec3(0, 0, reach * Mth.cos(pitch)).yRot(-yaw - bend * Mth.DEG_TO_RAD));
    }
}
