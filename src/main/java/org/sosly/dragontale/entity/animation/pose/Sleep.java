package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;

public final class Sleep extends PoseAnimation {
    private static final float[] NECK_TURN = {0.28F, 0.94F, 1.56F, 2.18F, 2.76F};
    private static final float[] TAIL_DROP = {0.32F, 0.27F, 0.21F, 0.13F, 0.07F};
    private static final float[] TAIL_LIFT = {1, 3, 4, 3};

    @Override
    public DragonFrame sample(float ticks) {
        float height = 17 + 1.45F * Mth.sin(ticks * 0.052F);
        float slope = (float) Math.asin((height - 12) / 50);
        var neck = Spine.neck(i -> slope, i -> NECK_TURN[i], 0, 3.48F);
        var tail = Spine.tail(i -> tailPitch(i, height), Spine::curl);
        return new DragonFrame(height, 0, 0, true, FOLDED,
            PlantedLeg.front(height, -6), PlantedLeg.hind(height, 4), neck, tail);
    }

    private static float tailPitch(int segment, float height) {
        if (segment < TAIL_DROP.length) {
            return (float) Math.asin((height + 1) * TAIL_DROP[segment] / 10);
        }
        if (segment >= 7 && segment < 11) {
            return (float) -Math.asin(TAIL_LIFT[segment - 7] / 10);
        }
        return 0;
    }
}
