package org.sosly.dragontale.entity.animation;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One sample of the dragon rig, in model pixels and radians. The torso pivot is (0, 16, 24). */
public record DragonFrame(float height, float pitch, float chestRise, boolean eyesClosed,
                          Wing wing, Leg frontLeg, Leg hindLeg, Neck neck, List<Joint> tail) {
    public static final int NECK_SEGMENTS = 5;
    public static final int TAIL_SEGMENTS = 12;

    public DragonFrame {
        tail = List.copyOf(tail);
    }

    public record Wing(float pitch, float sweep, float roll, float tip, float depth) {
        public Wing lerp(Wing to, float t) {
            return new Wing(Mth.lerp(t, pitch, to.pitch), Mth.lerp(t, sweep, to.sweep), Mth.lerp(t, roll, to.roll),
                Mth.lerp(t, tip, to.tip), Mth.lerp(t, depth, to.depth));
        }
    }

    public record Leg(float upper, float knee, float ankle) {
        private Leg lerp(Leg to, float t) {
            return new Leg(Mth.lerp(t, upper, to.upper), Mth.lerp(t, knee, to.knee), Mth.lerp(t, ankle, to.ankle));
        }
    }

    public record Joint(float x, float y, float z, float pitch, float yaw) {
        private Joint lerp(Joint to, float t) {
            return new Joint(Mth.lerp(t, x, to.x), Mth.lerp(t, y, to.y), Mth.lerp(t, z, to.z),
                Mth.lerp(t, pitch, to.pitch), Mth.lerp(t, yaw, to.yaw));
        }
    }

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

    public DragonFrame lerp(DragonFrame to, float t) {
        if (t <= 0) {
            return this;
        }
        if (t >= 1) {
            return to;
        }
        Neck blended = new Neck(lerp(neck.segments, to.neck.segments, t), head().lerp(to.head(), t));
        return new DragonFrame(Mth.lerp(t, height, to.height), Mth.lerp(t, pitch, to.pitch),
            Mth.lerp(t, chestRise, to.chestRise), t < 0.5F ? eyesClosed : to.eyesClosed,
            wing.lerp(to.wing, t), frontLeg.lerp(to.frontLeg, t), hindLeg.lerp(to.hindLeg, t), blended, lerp(tail, to.tail, t));
    }

    private static List<Joint> lerp(List<Joint> from, List<Joint> to, float t) {
        List<Joint> joints = new ArrayList<>(from.size());
        for (int i = 0; i < from.size(); i++) {
            joints.add(from.get(i).lerp(to.get(i), t));
        }
        return joints;
    }

    public Vec3 worldOffset(float x, float y, float z) {
        return new Vec3(-x, 16 - y, z - 24).xRot(-pitch).add(0, height, -8).scale(1.0 / 16);
    }
}
