package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Leg;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;

public final class Perch extends PoseAnimation {
    private static final float HEIGHT = 48;
    private static final Leg FRONT = PlantedLeg.front(HEIGHT, -4);
    private static final Leg HIND = PlantedLeg.hind(HEIGHT, 5);

    @Override
    public DragonFrame sample(float ticks) {
        float beat = Mth.TWO_PI * ticks / 10;
        var wing = new Wing(0.12F - 0.2F * Mth.cos(beat), -0.25F,
            -0.44F - 0.65F * Mth.sin(beat), 0.36F + 0.49F * Mth.sin(beat + 2), 1);
        var tail = Spine.tail(Spine::hanging, i -> sway(ticks, i));
        return new DragonFrame(HEIGHT, 0, 0, false, wing, FRONT, HIND, Spine.ALERT, tail);
    }
}
