package org.sosly.dragontale.entity.ai.control;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.animation.DragonStance;
import org.sosly.dragontale.entity.animation.pose.Backwing;

public final class FlightControl {
    private static final int MAX_HOVER = 3 * Backwing.CYCLE_TICKS;
    private static final int STUN_TICKS = 60;
    private static final double RECOVERY_LIFT = 0.16;
    private final BaseDragon dragon;
    private FlightGoal goal;
    private int hovering;
    private int stunned;
    private boolean recovering;
    private boolean pullingUp;
    private boolean blocked;

    public FlightControl(BaseDragon dragon) {
        this.dragon = dragon;
    }

    public FlightGoal goal() {
        return goal;
    }

    public void follow(FlightGoal request) {
        if (isStunned()) {
            return;
        }
        goal = request;
        hovering = 0;
        pullingUp = false;
    }

    public void cancel(FlightGoal request) {
        if (goal == request) {
            goal = null;
        }
    }

    /** Called by obstacle avoidance on each tick without a navigable detour. */
    public void reportBlockedRoute() {
        blocked = true;
    }

    public boolean isStunned() {
        return stunned > 0;
    }

    public boolean isRecovering() {
        return recovering;
    }

    public void tickStun() {
        if (stunned > 0 && --stunned == 0) {
            recovering = !dragon.onGround();
            dragon.setFlightPose(recovering ? DragonStance.FLY : DragonStance.STAND, 0);
        }
    }

    public boolean isFlying() {
        return goal != null || hovering > 0 || blocked || recovering || !dragon.onGround();
    }

    public void tick() {
        Vec3 from = dragon.position();
        FlightStep step = nextStep();
        move(step);
        if (blocked && step.stance() == DragonStance.BACKWING && step.velocity().lengthSqr() == 0) {
            hover();
        }
        blocked = false;
        if (goal == null || !goal.reached(from, dragon.position(), step.velocity())) {
            return;
        }
        if (goal.arrival() == Arrival.FLY_TO) {
            hover();
        }
        goal = null;
    }

    private void hover() {
        hovering = MAX_HOVER - 1;
        dragon.setFlightPose(DragonStance.HOVER, 0);
    }

    private void move(FlightStep step) {
        dragon.setYRot(step.yaw());
        dragon.setDeltaMovement(step.velocity());
        if (!recovering) {
            dragon.resetFallDistance();
        }
        dragon.move(MoverType.SELF, step.velocity());
        dragon.setFlightPose(step.stance(), step.bank());
        if (dragon.verticalCollision) {
            dragon.setDeltaMovement(dragon.getDeltaMovement().multiply(1, 0, 1));
        }
        if (dragon.onGround() && recovering) {
            recovering = false;
            dragon.setFlightPose(DragonStance.STAND, 0);
        }
        if (dragon.horizontalCollision) {
            impact(step.velocity());
        }
    }

    private FlightStep nextStep() {
        Vec3 velocity = dragon.getDeltaMovement();
        float yaw = dragon.getYRot();
        if (recovering) {
            recovering = velocity.y < -RECOVERY_LIFT;
            Vec3 lift = new Vec3(velocity.x, Math.min(0, velocity.y + RECOVERY_LIFT), velocity.z);
            return new FlightStep(lift, yaw, 0, DragonStance.FLY);
        }
        if (blocked && velocity.lengthSqr() > 0) {
            return FlightStep.brake(velocity, yaw);
        }
        if (hovering > 0 && (blocked || goal == null)) {
            hovering--;
            return new FlightStep(Vec3.ZERO, yaw, 0, DragonStance.HOVER);
        }
        hovering = 0;
        return followCourse(velocity, yaw);
    }

    private FlightStep followCourse(Vec3 velocity, float yaw) {
        FlightClearance space = FlightClearance.sample(dragon, goal);
        pullingUp = dragon.getY() < space.floor() + (pullingUp ? 5 : 1);
        FlightStep step = goal == null
            ? FlightStep.glide(velocity, yaw, dragon.cruisingSpeed(), dragon.getY(), space, pullingUp)
            : FlightStep.steer(dragon.position(), velocity, yaw, goal, space);
        if (FlightClearance.obstructed(dragon, step.brakingPath())) {
            blocked = true;
            return FlightStep.brake(velocity, yaw);
        }
        return step;
    }

    private void impact(Vec3 incoming) {
        float damage = kineticDamage(incoming, dragon.getDeltaMovement());
        if (damage <= 0 || !dragon.hurt(dragon.damageSources().flyIntoWall(), damage)) {
            return;
        }
        dragon.getBrain().stopAll((ServerLevel) dragon.level(), dragon);
        dragon.getNavigation().stop();
        dragon.clearCommandedPose();
        goal = null;
        hovering = 0;
        recovering = false;
        stunned = STUN_TICKS;
        dragon.setFlightPose(dragon.onGround() ? DragonStance.STAND : DragonStance.GLIDE, 0);
        dragon.resetFallDistance();
    }

    static float kineticDamage(Vec3 incoming, Vec3 remaining) {
        double lost = incoming.horizontalDistance() - remaining.horizontalDistance();
        return (float) Math.max(0, lost * 10 - 3);
    }

    public void save(CompoundTag tag) {
        tag.putInt("StunTicks", stunned);
        tag.putInt("HoverTicks", hovering);
        tag.putBoolean("ArrestingFall", recovering);
    }

    public void load(CompoundTag tag) {
        goal = null;
        blocked = false;
        pullingUp = false;
        stunned = Mth.clamp(tag.getInt("StunTicks"), 0, STUN_TICKS);
        hovering = Mth.clamp(tag.getInt("HoverTicks"), 0, MAX_HOVER);
        recovering = tag.getBoolean("ArrestingFall");
    }
}
