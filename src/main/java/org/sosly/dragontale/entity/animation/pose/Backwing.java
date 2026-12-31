package org.sosly.dragontale.entity.animation.pose;

import java.util.List;
import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Joint;
import org.sosly.dragontale.entity.animation.DragonFrame.Leg;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;

public final class Backwing extends PoseAnimation {
    public static final int CYCLE_TICKS = 16;
    private static final Leg FRONT = new Leg(1.1F, -1.28F, 0.34F);
    private static final Leg HIND = new Leg(-0.22F, 0.83F, -0.44F);
    private static final List<Joint> TAIL = Spine.tail(i -> 0.57F - 0.025F * i, i -> 0);

    @Override
    public DragonFrame sample(float ticks) {
        float beat = Mth.TWO_PI * ticks / CYCLE_TICKS;
        float recovery = Mth.cos(beat);
        float pitch = 0.83F + 0.06F * recovery;
        var wing = new Wing(0.55F - 0.3F * recovery, 0.3F - 0.66F * recovery,
            -0.4F - 0.65F * Mth.sin(beat), 0.45F + 0.55F * recovery, 1);
        var neck = Spine.neck(i -> 0.18F + 0.12F * i, pitch);
        return new DragonFrame(flightHeight(beat), pitch, 0, false, wing, FRONT, HIND, neck, TAIL);
    }
}
