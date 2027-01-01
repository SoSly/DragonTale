package org.sosly.dragontale.entity.ai.control;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonHitbox;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.sosly.dragontale.entity.animation.DragonStance;
import org.sosly.dragontale.entity.animation.pose.Backwing;

public final class FlightControl {
    private static final int MAX_HOVER = 3 * Backwing.CYCLE_TICKS;
    private static final int STUN_TICKS = 60;
    private static final double ARRIVAL_SIZE = 16;
    private static final double RECOVERY_LIFT = 0.16;
    private static final float PIVOT_DEGREES = 5;
    private static final double BACKWING_SPEED = 0.2;
    private static final double GLIDE_LOOK_AHEAD = 48;
    static final double CONTACT_TOLERANCE = 0.1;

    private enum RouteState { CLEAR, SEARCHING, BRAKING, BACKWINGING, BLOCKED }

    private final BaseDragon dragon;
    private final FlightPlanner planner = new FlightPlanner();
    private FlightGoal goal;
    private FlightGoal course;
    private FlightGoal approach;
    private Vec3 glideTarget;
    private RouteState route = RouteState.CLEAR;
    private int hovering;
    private int stunned;
    private boolean recovering;
    private boolean pullingUp;
    private int pivotTicks;
    private float initialYaw;

    public FlightControl(BaseDragon dragon) {
        this.dragon = dragon;
    }

    /** Reaching a goal uses a cube around her body, taller than the parent hitbox. */
    public AABB arrivalBox() {
        Vec3 center = dragon.getParts()[DragonHitbox.BODY.ordinal()].relativeBounds().getCenter();
        return AABB.ofSize(dragon.position().add(center), ARRIVAL_SIZE, ARRIVAL_SIZE, ARRIVAL_SIZE);
    }

    public boolean atGoal() {
        return goal != null && goal.arrival() == Arrival.FLY_TO && goal.touches(arrivalBox());
    }

    public FlightPlanner planner() {
        return planner;
    }

    public FlightGoal goal() {
        return goal;
    }

    public void follow(FlightGoal request) {
        if (isStunned()) {
            return;
        }
        planner.cancel();
        clearAvoidance();
        goal = request;
        pivotTicks = 0;
        hovering = 0;
        pullingUp = false;
    }

    public void cancel(FlightGoal request) {
        if (goal == request) {
            pivotTicks = 0;
            goal = null;
            planner.cancel();
            clearAvoidance();
        }
    }

    public Vec3 pathTarget() {
        if (isStunned() || recovering || hovering > 0 && goal == null && route != RouteState.BLOCKED) {
            return null;
        }
        if (glideTarget != null) {
            return glideTarget;
        }
        if (goal == null) {
            if (dragon.onGround() || dragon.isFrozen() || dragon.commandedPose().isPresent()) {
                return null;
            }
            Vec3 motion = dragon.getDeltaMovement();
            Vec3 heading = motion.lengthSqr() > 0 ? motion.normalize() : FlightStep.forward(dragon.getYRot());
            return dragon.position().add(heading.scale(GLIDE_LOOK_AHEAD));
        }
        return goal.destination();
    }

    public void approach(Vec3 point) {
        if (approach == null || !approach.destination().equals(point)) {
            approach = new FlightGoal(point, Arrival.FLY_TO, goal.speed(), CONTACT_TOLERANCE, Clearance.COMMAND);
        }
        dragon.getBrain().eraseMemory(Obstacles.DETOUR);
        route = RouteState.CLEAR;
    }

    public void avoid(Vec3 target, Vec3 waypoint) {
        approach = null;
        if (goal == null) {
            glideTarget = target;
        }
        route = RouteState.CLEAR;
        dragon.getBrain().setMemory(Obstacles.DETOUR, waypoint);
    }

    public void clearAvoidance() {
        planner.releaseResult();
        approach = null;
        glideTarget = null;
        route = RouteState.CLEAR;
        dragon.getBrain().eraseMemory(Obstacles.OBSTRUCTION);
        dragon.getBrain().eraseMemory(Obstacles.DETOUR);
    }

    /** Close enough, or already flown by. Circling back for a missed waypoint costs more than moving on. */
    public boolean passed(Vec3 waypoint) {
        Vec3 offset = waypoint.subtract(dragon.position());
        double distance = offset.length();
        return distance < 1 || distance < 2 * FlightStep.MIN_RADIUS && offset.dot(dragon.getDeltaMovement()) < 0;
    }

    /** The block she is stopped inside, or would swing into by turning toward her course. */
    public Optional<BlockPos> stuckOn() {
        if (goal == null || dragon.getDeltaMovement().lengthSqr() != 0) {
            return Optional.empty();
        }
        FlightPath path = new FlightPath(dragon);
        var touching = path.overlap(dragon.position());
        if (touching.isPresent()) {
            return touching;
        }
        course = currentCourse();
        float yaw = dragon.getYRot();
        return needsPivot(yaw) ? path.turnThreat(turnToGoal(yaw)) : Optional.empty();
    }

    /** Ease over to a nearby point without turning. */
    public void backwing(Vec3 target, Vec3 point) {
        avoid(target, point);
        pivotTicks = 0;
        route = RouteState.BACKWINGING;
    }

    public boolean isBackwinging() {
        return route == RouteState.BACKWINGING;
    }

    public boolean awaitingRoute() {
        return route != RouteState.CLEAR;
    }

    public boolean routeBlocked(FlightGoal request) {
        return route == RouteState.BLOCKED && goal == request;
    }

    public void continueDuringSearch() {
        resetCourse(RouteState.SEARCHING);
    }

    public void brakeWhilePlanning() {
        resetCourse(RouteState.BRAKING);
    }

    public void reportBlockedRoute() {
        resetCourse(RouteState.BLOCKED);
    }

    private void resetCourse(RouteState state) {
        route = state;
        approach = null;
        pivotTicks = 0;
        dragon.getBrain().eraseMemory(Obstacles.DETOUR);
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
        return goal != null || hovering > 0 || route != RouteState.CLEAR || recovering || !dragon.onGround();
    }

    public void tick() {
        planner.advance(dragon.level().getGameTime());
        AABB from = arrivalBox();
        course = currentCourse();
        move(nextStep());
        if (goal == null || !arrived(from)) {
            return;
        }
        if (goal.arrival() == Arrival.FLY_TO) {
            hover();
        }
        cancel(goal);
    }

    private boolean arrived(AABB from) {
        Vec3 velocity = dragon.getDeltaMovement();
        if (goal.reached(from, arrivalBox(), velocity)) {
            return true;
        }
        return approach != null && velocity.lengthSqr() == 0 && approach.contains(dragon.position());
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

    public FlightGoal currentCourse() {
        if (approach != null) {
            return approach;
        }
        if (!dragon.getBrain().hasMemoryValue(Obstacles.DETOUR)) {
            return goal;
        }
        Vec3 waypoint = dragon.getBrain().getMemory(Obstacles.DETOUR).orElseThrow();
        double speed = goal == null ? dragon.cruisingSpeed() : goal.speed();
        return new FlightGoal(waypoint, Arrival.FLY_THROUGH, speed, 1, Clearance.COMMAND);
    }

    private FlightStep nextStep() {
        Vec3 velocity = dragon.getDeltaMovement();
        float yaw = dragon.getYRot();
        if (recovering) {
            recovering = velocity.y < -RECOVERY_LIFT;
            Vec3 lift = new Vec3(velocity.x, Math.min(0, velocity.y + RECOVERY_LIFT), velocity.z);
            return new FlightStep(lift, yaw, 0, DragonStance.FLY);
        }
        FlightPath path = new FlightPath(dragon);
        if (route == RouteState.BRAKING) {
            // Reassess the approach next tick as the stopping distance shrinks.
            route = RouteState.CLEAR;
            return brakeForObstacle();
        }
        if (route == RouteState.BACKWINGING) {
            FlightGoal exit = new FlightGoal(course.destination(), Arrival.FLY_TO, course.speed(), CONTACT_TOLERANCE, Clearance.COMMAND);
            FlightStep step = FlightStep.settle(dragon.position(), velocity, yaw, exit);
            // Terrain she is already inside must not stop her from leaving it.
            boolean free = path.overlap(dragon.position()).isEmpty();
            return free && FlightClearance.obstructed(dragon, step.velocity()) ? FlightStep.brake(velocity, yaw) : step;
        }
        if (route == RouteState.BLOCKED || path.mustBrake()) {
            return brakeForObstacle();
        }
        if (goal != null && goal.arrival() == Arrival.FLY_THROUGH && goal.touches(arrivalBox())) {
            return new FlightStep(velocity, yaw, 0, DragonStance.FLY);
        }
        if (brakingForArrival(velocity)) {
            return FlightStep.brake(velocity, yaw);
        }
        if (goal != null && goal.arrival() == Arrival.FLY_TO && approach == null && goal.contains(dragon.position())) {
            // A point just below the belly still needs a descent, not another circuit around a detour.
            if (path.exclusion(goal.destination()).isPresent()) {
                approach(path.approach(dragon.position(), goal.destination(), goal.tolerance()));
            } else {
                return FlightStep.steer(dragon.position(), velocity, yaw, goal, FlightClearance.sample(dragon, goal));
            }
        }
        if (route == RouteState.SEARCHING) {
            DragonStance stance = velocity.lengthSqr() == 0 ? DragonStance.HOVER : DragonStance.GLIDE;
            return new FlightStep(velocity, yaw, 0, stance);
        }
        if (approach != null && approach.destination().distanceTo(dragon.position()) <= FlightStep.MIN_RADIUS) {
            pivotTicks = 0;
            FlightStep step = FlightStep.settle(dragon.position(), velocity, yaw, approach);
            return FlightClearance.obstructed(dragon, step.velocity()) ? FlightStep.brake(velocity, yaw) : step;
        }
        if (velocity.lengthSqr() > 0 && mustTurnFirst()) {
            return FlightStep.brake(velocity, yaw);
        }
        if (course != null && (pivotTicks > 0 || velocity.lengthSqr() == 0 && needsPivot(yaw))) {
            return pivot(yaw);
        }
        if (hovering > 0 && course == null) {
            hovering--;
            return new FlightStep(Vec3.ZERO, yaw, 0, DragonStance.HOVER);
        }
        hovering = 0;
        return followCourse(velocity, yaw);
    }

    private boolean brakingForArrival(Vec3 velocity) {
        if (goal == null || goal.arrival() != Arrival.FLY_TO) {
            return false;
        }
        if (goal.touches(arrivalBox())) {
            return true;
        }
        boolean diverted = course != goal || route == RouteState.SEARCHING;
        return approach == null && diverted && FlightStep.needsArrivalBrake(dragon.position(), velocity, goal);
    }

    public boolean needsDepartureHeading(Vec3 waypoint) {
        if (dragon.getDeltaMovement().lengthSqr() != 0) {
            return false;
        }
        Vec3 forward = FlightStep.forward(dragon.getYRot());
        return forward.dot(waypoint.subtract(dragon.position())) < 0 || departureBlocked(forward);
    }

    /** Setting off would carry her into the wall she is facing before she could turn away from it. */
    public boolean mustTurnFirst() {
        course = currentCourse();
        if (course == null || pivotTicks > 0 || course.contains(dragon.position())) {
            return false;
        }
        boolean slow = FlightStep.brakingPath(dragon.getDeltaMovement()).length() < FlightPath.MIN_SENSED_STOP;
        float yaw = dragon.getYRot();
        return slow && Math.abs(turnToGoal(yaw)) > PIVOT_DEGREES && departureBlocked(FlightStep.forward(yaw));
    }

    private boolean departureBlocked(Vec3 forward) {
        return FlightClearance.obstructed(dragon, forward.scale(FlightStep.MIN_RADIUS));
    }

    private boolean needsPivot(float yaw) {
        if (course.contains(dragon.position())) {
            return false;
        }
        Vec3 offset = course.destination().subtract(dragon.position());
        if (offset.horizontalDistance() < 1.0E-4 || Math.abs(turnToGoal(yaw)) < 0.01F) {
            return false;
        }
        return course != goal || departureBlocked(FlightStep.forward(yaw));
    }

    private float turnToGoal(float yaw) {
        Vec3 offset = course.destination().subtract(dragon.position());
        return Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(offset.x, -offset.z)) - yaw);
    }

    private FlightStep pivot(float yaw) {
        if (pivotTicks == 0) {
            initialYaw = yaw;
        }
        float turn = turnToGoal(yaw);
        float heading = yaw + Mth.clamp(turn, -PIVOT_DEGREES, PIVOT_DEGREES);
        if (Math.abs(turn) <= PIVOT_DEGREES) {
            pivotTicks = 0;
            return new FlightStep(Vec3.ZERO, heading, 0, DragonStance.BACKWING);
        }
        pivotTicks++;
        return new FlightStep(backwing(), heading, 0, DragonStance.BACKWING);
    }

    private Vec3 backwing() {
        if (course != goal || pivotTicks >= Backwing.CYCLE_TICKS) {
            return Vec3.ZERO;
        }
        double speed = BACKWING_SPEED * Math.sin(Math.PI * pivotTicks / Backwing.CYCLE_TICKS);
        Vec3 retreat = FlightStep.forward(initialYaw).scale(-speed);
        return FlightClearance.obstructed(dragon, retreat) ? Vec3.ZERO : retreat;
    }

    private FlightStep followCourse(Vec3 velocity, float yaw) {
        FlightClearance space = FlightClearance.sample(dragon, course);
        pullingUp = dragon.getY() < space.floor() + (pullingUp ? 5 : 1);
        return course == null
            ? FlightStep.glide(velocity, yaw, dragon.cruisingSpeed(), dragon.getY(), space, pullingUp)
            : FlightStep.steer(dragon.position(), velocity, yaw, course, space);
    }

    private FlightStep brakeForObstacle() {
        FlightStep step = FlightStep.brake(dragon.getDeltaMovement(), dragon.getYRot());
        if (goal != null && step.velocity().lengthSqr() == 0) {
            return new FlightStep(Vec3.ZERO, step.yaw(), 0, DragonStance.HOVER);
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
        planner.cancel();
        clearAvoidance();
        pivotTicks = 0;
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
        if (pivotTicks > 0) {
            tag.putInt("PivotTicks", pivotTicks);
            tag.putFloat("PivotYaw", initialYaw);
        }
        tag.putInt("StunTicks", stunned);
        tag.putInt("HoverTicks", hovering);
        tag.putBoolean("ArrestingFall", recovering);
    }

    public void load(CompoundTag tag) {
        planner.cancel();
        goal = null;
        pivotTicks = 0;
        clearAvoidance();
        pullingUp = false;
        stunned = Mth.clamp(tag.getInt("StunTicks"), 0, STUN_TICKS);
        hovering = Mth.clamp(tag.getInt("HoverTicks"), 0, MAX_HOVER);
        recovering = tag.getBoolean("ArrestingFall");
    }

    public void restorePivot(CompoundTag tag) {
        if (goal != null) {
            pivotTicks = tag.getInt("PivotTicks");
            initialYaw = tag.getFloat("PivotYaw");
        }
    }
}
