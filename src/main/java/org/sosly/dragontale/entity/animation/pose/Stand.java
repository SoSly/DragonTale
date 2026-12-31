package org.sosly.dragontale.entity.animation.pose;

import org.sosly.dragontale.entity.animation.DragonFrame;

public final class Stand extends PoseAnimation {
    @Override
    public DragonFrame sample(float ticks) {
        float height = 47 + 0.55F * breath(ticks);
        var tail = Spine.tail(Spine::hanging, i -> 0.035F * i * flick(ticks, i));
        return new DragonFrame(height, 0, 0, blink(ticks), FOLDED,
            PlantedLeg.front(height, -4), PlantedLeg.hind(height, 5), Spine.ALERT, tail);
    }
}
