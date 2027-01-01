package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Neck;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;

public final class Fly extends PoseAnimation {
    private static final int CYCLE_TICKS = 13;
    private static final Neck NECK = Spine.neck(i -> -0.08F, 0);

    @Override
    public DragonFrame sample(float ticks) {
        float beat = Mth.TWO_PI * ticks / CYCLE_TICKS;
        var tail = Spine.tail(i -> 0.12F * Mth.sin(beat - i * 0.48F), i -> trail(ticks, i));
        return new DragonFrame(flightHeight(beat), 0, 0, false, wing(beat), TUCKED_FRONT, TUCKED_HIND, NECK, tail);
    }

    static Wing wing(float beat) {
        return wing(beat, 0);
    }

    static Wing wing(float beat, float climb) {
        float amplitude = 0.82F + 0.24F * climb;
        return new Wing(0.12F - 0.2F * Mth.cos(beat), -0.25F,
            -0.13F - amplitude * Mth.sin(beat), 0.36F + 0.73F * Mth.sin(beat + 2), 1);
    }
}
