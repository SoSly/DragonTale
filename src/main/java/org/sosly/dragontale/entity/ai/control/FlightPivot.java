package org.sosly.dragontale.entity.ai.control;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.animation.DragonStance;
import org.sosly.dragontale.entity.animation.pose.Backwing;

final class FlightPivot {
    private static final float TURN_DEGREES = 5;
    private static final double BACKWING_SPEED = 0.2;
    private final BaseDragon dragon;
    private int ticks;
    private float initialYaw;

    FlightPivot(BaseDragon dragon) {
        this.dragon = dragon;
    }

    boolean active() {
        return ticks > 0;
    }

    void stop() {
        ticks = 0;
    }

    boolean needed(FlightGoal course, boolean direct) {
        if (course.contains(dragon.position())) {
            return false;
        }
        Vec3 offset = course.destination().subtract(dragon.position());
        if (offset.horizontalDistance() < 1.0E-4 || Math.abs(turnToward(course)) < 0.01F) {
            return false;
        }
        return !direct || departureBlocked();
    }

    boolean requiredBeforeDeparture(FlightGoal course) {
        if (course == null || active() || course.contains(dragon.position())) {
            return false;
        }
        boolean slow = FlightStep.brakingPath(dragon.getDeltaMovement()).length() < FlightPath.MIN_SENSED_STOP;
        return slow && Math.abs(turnToward(course)) > TURN_DEGREES && departureBlocked();
    }

    boolean departureBlocked() {
        return FlightClearance.obstructed(dragon, FlightStep.forward(dragon.getYRot()).scale(FlightStep.MIN_RADIUS));
    }

    float turnToward(FlightGoal course) {
        Vec3 offset = course.destination().subtract(dragon.position());
        return Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(offset.x, -offset.z)) - dragon.getYRot());
    }

    FlightStep step(FlightGoal course, boolean direct) {
        float yaw = dragon.getYRot();
        if (ticks == 0) {
            initialYaw = yaw;
        }
        float turn = turnToward(course);
        float heading = yaw + Mth.clamp(turn, -TURN_DEGREES, TURN_DEGREES);
        if (Math.abs(turn) <= TURN_DEGREES) {
            ticks = 0;
            return new FlightStep(Vec3.ZERO, heading, 0, DragonStance.BACKWING);
        }
        ticks++;
        return new FlightStep(direct ? retreat() : Vec3.ZERO, heading, 0, DragonStance.BACKWING);
    }

    private Vec3 retreat() {
        if (ticks >= Backwing.CYCLE_TICKS) {
            return Vec3.ZERO;
        }
        double speed = BACKWING_SPEED * Math.sin(Math.PI * ticks / Backwing.CYCLE_TICKS);
        Vec3 motion = FlightStep.forward(initialYaw).scale(-speed);
        return FlightClearance.obstructed(dragon, motion) ? Vec3.ZERO : motion;
    }

    void save(CompoundTag tag) {
        if (active()) {
            tag.putInt("PivotTicks", ticks);
            tag.putFloat("PivotYaw", initialYaw);
        }
    }

    void restore(CompoundTag tag) {
        ticks = tag.getInt("PivotTicks");
        initialYaw = tag.getFloat("PivotYaw");
    }
}
