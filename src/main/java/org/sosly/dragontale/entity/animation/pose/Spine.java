package org.sosly.dragontale.entity.animation.pose;

import java.util.List;
import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Joint;
import org.sosly.dragontale.entity.animation.DragonFrame.Neck;

final class Spine {
    private static final float[] CURL = {0.35F, 0.92F, 1.44F, 1.97F, 2.38F, 2.76F, 3.01F, 3.2F, 3.38F, 3.65F, 3.91F, 4.45F};
    static final Neck ALERT = neck(i -> -0.32F - 0.51F * Mth.sin(i * 0.74F), 0.12F);

    private Spine() {}

    @FunctionalInterface
    interface Angle {
        float at(int segment);
    }

    static Neck neck(Angle slope, float nod) {
        return neck(slope, i -> 0, nod, 0);
    }

    static Neck neck(Angle slope, Angle turn, float nod, float yaw) {
        Joint[] neck = new Joint[DragonFrame.NECK_SEGMENTS];
        neck[0] = new Joint(0, 20, -11, slope.at(0), turn.at(0));
        for (int i = 1; i < neck.length; i++) {
            neck[i] = next(neck[i - 1], slope.at(i), turn.at(i));
        }
        return new Neck(List.of(neck), next(neck[neck.length - 1], nod, yaw));
    }

    static List<Joint> tail(Angle slope, Angle sway) {
        Joint[] tail = new Joint[DragonFrame.TAIL_SEGMENTS];
        tail[0] = new Joint(0, 10, 59, slope.at(0), Mth.PI + sway.at(0));
        for (int i = 1; i < tail.length; i++) {
            tail[i] = next(tail[i - 1], slope.at(i), Mth.PI + sway.at(i));
        }
        return List.of(tail);
    }

    static float curl(int segment) {
        return -CURL[segment];
    }

    static float hanging(int segment) {
        return Math.min(0.55F, (11 - segment) * 0.11F);
    }

    private static Joint next(Joint joint, float pitch, float yaw) {
        float reach = 10 * Mth.cos(joint.pitch());
        return new Joint(joint.x() - reach * Mth.sin(joint.yaw()), joint.y() + 10 * Mth.sin(joint.pitch()),
            joint.z() - reach * Mth.cos(joint.yaw()), pitch, yaw);
    }
}
