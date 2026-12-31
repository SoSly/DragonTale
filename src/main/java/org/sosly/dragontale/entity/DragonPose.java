package org.sosly.dragontale.entity;

/**
 * A pose definition shared by all targets. Apply and release only the animation
 * inputs this pose controls, keeping per-dragon state on the dragon.
 */
public interface DragonPose {
    void apply(BaseDragon dragon);

    void release(BaseDragon dragon);
}
