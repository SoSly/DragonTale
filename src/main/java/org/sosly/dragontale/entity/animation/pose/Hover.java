package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Leg;
import org.sosly.dragontale.entity.animation.DragonFrame.Neck;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;

public final class Hover extends PoseAnimation {
    private static final float PITCH = 0.23F;
    private static final Neck NECK = Spine.neck(i -> 0.08F, PITCH);
    private static final Leg FRONT = new Leg(0.48F, -0.51F, 0.65F);
    private static final Leg HIND = new Leg(-0.17F, 0.83F, 0.37F);

    @Override
    public DragonFrame sample(float ticks) {
        float beat = Mth.TWO_PI * ticks / 10;
        float recovery = Mth.cos(beat);
        var wing = new Wing(0.25F - 0.35F * recovery, -0.12F - 0.22F * recovery,
            -0.22F - 0.94F * Mth.sin(beat), 0.3F + 0.65F * recovery, 1);
        var tail = Spine.tail(i -> 0.26F + 0.22F * Mth.sin(i * 0.3F), i -> sway(ticks, i));
        return new DragonFrame(flightHeight(beat), PITCH, 0, false, wing, FRONT, HIND, NECK, tail);
    }
}
