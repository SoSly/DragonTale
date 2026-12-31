package org.sosly.dragontale.entity.animation;

import java.util.Locale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPose;
import org.sosly.dragontale.entity.animation.pose.Backwing;
import org.sosly.dragontale.entity.animation.pose.Fly;
import org.sosly.dragontale.entity.animation.pose.Glide;
import org.sosly.dragontale.entity.animation.pose.Hover;
import org.sosly.dragontale.entity.animation.pose.Perch;
import org.sosly.dragontale.entity.animation.pose.PoseAnimation;
import org.sosly.dragontale.entity.animation.pose.Sit;
import org.sosly.dragontale.entity.animation.pose.Sleep;
import org.sosly.dragontale.entity.animation.pose.Stand;

public enum DragonStance implements DragonPose {
    STAND(new Stand()),
    SLEEP(new Sleep()),
    HOVER(new Hover()),
    GLIDE(new Glide()),
    FLY(new Fly()),
    PERCH(new Perch()),
    BACKWING(new Backwing()),
    SIT(new Sit());

    private static final DragonStance[] STANCES = values();
    private final PoseAnimation animation;

    DragonStance(PoseAnimation animation) {
        this.animation = animation;
    }

    public DragonFrame sample(float ticks) {
        return animation.sample(ticks);
    }

    public String commandName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static DragonStance byId(int id) {
        return id >= 0 && id < STANCES.length ? STANCES[id] : null;
    }

    @Override
    public void apply(BaseDragon dragon) {
        dragon.setStance(this);
    }

    @Override
    public void release(BaseDragon dragon) {
        dragon.setStance(null);
    }
}
