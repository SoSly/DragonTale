package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Leg;

public final class Sit extends PoseAnimation {
    private static final float PITCH = 0.83F;
    private static final float HEIGHT = 47 + 4 * Mth.cos(PITCH) - 22 * Mth.sin(PITCH);
    private static final Leg FRONT = new Leg(PITCH, 0, 0);
    private static final Leg HIND = foldedHindLeg();

    @Override
    public DragonFrame sample(float ticks) {
        float rise = 0.65F * breath(ticks);
        var neck = Spine.neck(i -> 0.06F + 0.14F * i - 0.02F * rise, PITCH + 0.1F);
        Spine.Angle curl = i -> Spine.curl(i) + 0.19F * Math.max(0, i - 8) * flick(ticks, i);
        var tail = Spine.tail(i -> tailPitch(i, curl.at(i)), curl);
        return new DragonFrame(HEIGHT, PITCH, rise, blink(ticks), FOLDED, FRONT, HIND, neck, tail);
    }

    private static Leg foldedHindLeg() {
        var planted = PlantedLeg.hind(HEIGHT - 18 * Mth.sin(PITCH), 4);
        return new Leg(planted.upper() + PITCH, planted.knee(), planted.ankle());
    }

    private static float tailPitch(int segment, float sway) {
        // Cancel the torso's tilt as the tail rounds the hip and lies along the ground.
        float drop = switch (segment) {
            case 0 -> 0.38F;
            case 1 -> 0.2F;
            default -> 0;
        };
        float vertical = Mth.cos(PITCH);
        float forward = Mth.sin(PITCH) * Mth.cos(sway);
        return (float) (Math.asin(drop / Math.hypot(vertical, forward)) - Math.atan2(forward, vertical));
    }
}
