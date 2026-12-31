package org.sosly.dragontale.entity.animation;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** One sample of the dragon rig, in model pixels and radians. The torso pivot is (0, 16, 24). */
public record DragonFrame(float height, float pitch, float chestRise, boolean eyesClosed,
                          Wing wing, Leg frontLeg, Leg hindLeg, Neck neck, List<Joint> tail) {
    public static final int NECK_SEGMENTS = 5;
    public static final int TAIL_SEGMENTS = 12;

    public DragonFrame {
        tail = List.copyOf(tail);
    }

    public record Wing(float pitch, float sweep, float roll, float tip, float depth) {}

    public record Leg(float upper, float knee, float ankle) {}

    public record Joint(float x, float y, float z, float pitch, float yaw) {}

    public record Neck(List<Joint> segments, Joint head) {
        public Neck {
            segments = List.copyOf(segments);
        }
    }

    public Joint head() {
        return neck.head();
    }

    public Joint neck(int index) {
        return neck.segments().get(index);
    }

    public Joint tail(int index) {
        return tail.get(index);
    }

    public Vec3 worldOffset(float x, float y, float z) {
        return new Vec3(-x, 16 - y, z - 24).xRot(-pitch).add(0, height, -8).scale(1.0 / 16);
    }
}
