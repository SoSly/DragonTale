package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame.Leg;

final class PlantedLeg {
    private PlantedLeg() {}

    static Leg front(float height, float reach) {
        return solve(height - 8, reach, 20, -1, 23, 0, 1);
    }

    static Leg hind(float height, float reach) {
        return solve(height - 6, reach, 32, -4, 31, 4, -1);
    }

    // Solve both links to a fixed ankle, including the model's off-axis knee and ankle pivots.
    private static Leg solve(float drop, float reach, int kneeY, int kneeZ, int ankleY, int ankleZ, int bend) {
        float thigh = Mth.sqrt(kneeY * kneeY + kneeZ * kneeZ);
        float shin = Mth.sqrt(ankleY * ankleY + ankleZ * ankleZ);
        float distance = Mth.sqrt(drop * drop + reach * reach);
        float direction = (float) Math.atan2(reach, drop);
        float upper = direction + bend * angle(thigh, distance, shin) - (float) Math.atan2(kneeZ, kneeY);
        float lower = direction - bend * angle(shin, distance, thigh) - (float) Math.atan2(ankleZ, ankleY);
        return new Leg(upper, lower - upper, -lower);
    }

    private static float angle(float a, float b, float c) {
        return (float) Math.acos(Mth.clamp((a * a + b * b - c * c) / (2 * a * b), -1, 1));
    }
}
