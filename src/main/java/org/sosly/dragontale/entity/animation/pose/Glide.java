package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Neck;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;

public final class Glide extends PoseAnimation {
    private static final float PITCH = -0.045F;
    private static final Neck NECK = Spine.neck(i -> -0.08F, PITCH);

    @Override
    public DragonFrame sample(float ticks) {
        var tail = Spine.tail(i -> 0.035F * Mth.sin(ticks * 0.09F - i * 0.3F), i -> trail(ticks, i));
        return new DragonFrame(40, PITCH, 0, false, wing(ticks), TUCKED_FRONT, TUCKED_HIND, NECK, tail);
    }

    static Wing wing(float ticks) {
        return new Wing(0.05F, -0.12F, -0.08F, 0.08F + 0.065F * Mth.sin(ticks * 0.12F), 1);
    }
}
