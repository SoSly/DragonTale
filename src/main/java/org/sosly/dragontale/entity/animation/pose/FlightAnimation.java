package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonAnimation;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;
import org.sosly.dragontale.entity.animation.DragonStance;

/** Per-dragon motion layered over the same rig as the commandable poses. */
public final class FlightAnimation {
    private static final int LEVEL_INTERVAL = 60;
    private static final int STROKE = LEVEL_INTERVAL / 4;
    private static final int BLEND_TICKS = 5;
    private static final float LEVEL = 0.001F;
    private static final float DIVE = 45 * Mth.DEG_TO_RAD;
    private static final Wing TUCK = new Wing(-0.28F, -0.85F, -0.18F, 1.25F, 0.82F);
    private DragonStance previousStance;
    private DragonFrame transition;
    private int blending;
    private float effort;
    private float beat;

    public DragonFrame sample(DragonAnimation history, DragonFrame previous, DragonStance stance, long elapsed, long time) {
        DragonStance pose = stance == DragonStance.GLIDE ? DragonStance.FLY : stance;
        if (previousStance != pose) {
            transition = previous;
            blending = 0;
            previousStance = pose;
        }
        DragonFrame target = pose == DragonStance.FLY ? travel(history, time) : pose.sample(Math.max(1, elapsed));
        if (transition == null) {
            return target;
        }
        blending++;
        if (blending >= BLEND_TICKS) {
            transition = null;
            return target;
        }
        float t = (float) blending / BLEND_TICKS;
        return transition.lerp(target, t * t * (3 - 2 * t));
    }

    private DragonFrame travel(DragonAnimation history, long time) {
        float angle = history.slope(0);
        float climb = Math.max(0, Mth.sin(angle));
        updateStroke(angle, climb, time);
        float ticks = Math.floorMod(time, 12000);
        float pitch = bodyPitch(history, 3);
        float tuck = Mth.clamp((-angle - DIVE) / (Mth.HALF_PI - DIVE), 0, 1);
        Wing wing = Glide.wing(ticks).lerp(Fly.wing(beat, climb), effort).lerp(TUCK, tuck);
        float height = Mth.lerp(effort, 40, PoseAnimation.flightHeight(beat));
        float lead = bend(history, 0);
        float nod = Mth.clamp(pitch - angle, -0.4F, 0.4F);
        var neck = Spine.neck(i -> -0.08F + nod * (i + 1) / DragonFrame.NECK_SEGMENTS,
            i -> lead * (i + 1) / DragonFrame.NECK_SEGMENTS, nod, lead);
        var tail = Spine.tail(i -> tailPitch(history, pitch, i),
            i -> bend(history, 4 + i) + PoseAnimation.trail(ticks, i));
        return new DragonFrame(height, pitch, 0, false, wing, PoseAnimation.TUCKED_FRONT, PoseAnimation.TUCKED_HIND, neck, tail);
    }

    private void updateStroke(float angle, float climb, long time) {
        int cycle = Math.floorMod(time, LEVEL_INTERVAL);
        boolean stroke = angle > LEVEL || angle >= -LEVEL && cycle < STROKE;
        if (stroke && effort == 0) {
            beat = Mth.TWO_PI * (cycle % STROKE) / STROKE;
        } else if (stroke) {
            beat = (beat + Mth.TWO_PI * (1 + 0.5F * climb) / STROKE) % Mth.TWO_PI;
        }
        effort = Mth.approach(effort, stroke ? 1 : 0, 0.25F);
    }

    private static float bodyPitch(DragonAnimation history, int age) {
        return Mth.clamp(history.slope(age), -1.25F, 1.05F);
    }

    private float tailPitch(DragonAnimation history, float pitch, int i) {
        float trail = Mth.clamp(bodyPitch(history, 4 + i) - pitch, -0.6F, 0.6F);
        return trail + effort * 0.12F * Mth.sin(beat - i * 0.48F);
    }

    private static float bend(DragonAnimation history, int age) {
        float degrees = Mth.wrapDegrees(history.yaw(age, 1) - history.bodyYaw(1));
        return Mth.clamp(degrees, -60, 60) * Mth.DEG_TO_RAD;
    }
}
