package org.sosly.dragontale.entity.animation.pose;

import net.minecraft.util.Mth;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonFrame.Leg;
import org.sosly.dragontale.entity.animation.DragonFrame.Wing;

/** Shared by all dragons. Sample from elapsed ticks without retaining per-dragon state. */
public abstract class PoseAnimation {
    static final Wing FOLDED = new Wing(-Mth.HALF_PI, -1.39F, -0.24F, 2.94F, 0.32F);
    static final Leg TUCKED_FRONT = new Leg(1.48F, -2.77F, 1.49F);
    static final Leg TUCKED_HIND = new Leg(1.15F, 0.59F, 0.77F);

    public abstract DragonFrame sample(float ticks);

    static boolean blink(float ticks) {
        return ticks % 107 >= 103;
    }

    static float breath(float ticks) {
        return Mth.sin(ticks * 0.095F);
    }

    static float flightHeight(float beat) {
        return 40 + 2.4F * Mth.cos(beat - 0.65F);
    }

    static float flick(float ticks, int segment) {
        return Mth.sin(Mth.TWO_PI * Mth.clamp((ticks % 159 - 95 - segment) / 52, 0, 1));
    }

    static float sway(float ticks, int segment) {
        return 0.024F * segment * Mth.sin(ticks * 0.085F - segment * 0.21F);
    }

    static float trail(float ticks, int segment) {
        return 0.008F * segment * Mth.sin(ticks * 0.12F - segment * 0.31F);
    }
}
