package org.sosly.dragontale.entity;

import java.util.Locale;

public enum DragonStance implements DragonPose {
    STAND, SLEEP, HOVER, GLIDE, FLY, PERCH, BACKWING, SIT;

    private static final DragonStance[] STANCES = values();

    public String commandName() {
        return name().toLowerCase(Locale.ROOT);
    }

    static DragonStance byId(int id) {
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
