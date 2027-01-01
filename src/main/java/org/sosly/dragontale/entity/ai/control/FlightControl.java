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
    private static final double ARRIVAL_SIZE = 16;
    private static final double GLIDE_LOOK_AHEAD = 48;
    static final double CONTACT_TOLERANCE = 0.1;

    private enum RouteState { CLEAR, SEARCHING, BRAKING, BACKWINGING, BLOCKED }

    private final BaseDragon dragon;
    private final FlightPlanner planner = new FlightPlanner();
    private final FlightPivot pivot;
    private final FlightCrash crash;
    private FlightGoal goal;
    private FlightGoal approach;
    private Vec3 glideTarget;
    private RouteState route = RouteState.CLEAR;
    private int hovering;
    private boolean pullingUp;

    public FlightControl(BaseDragon dragon) {
        this.dragon = dragon;
        pivot = new FlightPivot(dragon);
        crash = new FlightCrash(dragon);
    }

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
        pivot.stop();
        hovering = 0;
        pullingUp = false;
    }

    public void cancel(FlightGoal request) {
        if (goal == request) {
            pivot.stop();
            goal = null;
            planner.cancel();
            clearAvoidance();
        }
    }

    public Vec3 pathTarget() {
        if (isStunned() || crash.isRecovering() || hovering > 0 && goal == null && route != RouteState.BLOCKED) {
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

    public boolean passed(Vec3 waypoint) {
        Vec3 offset = waypoint.subtract(dragon.position());
        double distance = offset.length();
        return distance < 1 || distance < 2 * FlightStep.MIN_RADIUS && offset.dot(dragon.getDeltaMovement()) < 0;
    }

    public Optional<BlockPos> stuckOn() {
        if (goal == null || dragon.getDeltaMovement().lengthSqr() != 0) {
            return Optional.empty();
        }
        FlightPath path = new FlightPath(dragon);
        var touching = path.overlap(dragon.position());
        if (touching.isPresent()) {
            return touching;
        }
        FlightGoal course = currentCourse();
        return pivot.needed(course, course == goal) ? path.turnThreat(pivot.turnToward(course)) : Optional.empty();
    }

    public void backwing(Vec3 target, Vec3 point) {
        avoid(target, point);
        pivot.stop();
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
        pivot.stop();
        dragon.getBrain().eraseMemory(Obstacles.DETOUR);
    }

    public boolean isStunned() {
        return crash.isStunned();
    }

    public boolean isRecovering() {
        return crash.isRecovering();
    }

    public void tickStun() {
        crash.tickStun();
    }

    public boolean isFlying() {
        return goal != null || hovering > 0 || route != RouteState.CLEAR || crash.isRecovering() || !dragon.onGround();
    }

    public void tick() {
        planner.advance(dragon.level().getGameTime());
        AABB from = arrivalBox();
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
        if (!crash.isRecovering()) {
            dragon.resetFallDistance();
        }
        dragon.move(MoverType.SELF, step.velocity());
        dragon.setFlightPose(step.stance(), step.bank());
        if (dragon.verticalCollision) {
            dragon.setDeltaMovement(dragon.getDeltaMovement().multiply(1, 0, 1));
        }
        if (dragon.onGround()) {
            crash.land();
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

    /**
     * Chooses how the dragon moves this tick.
     *
     * <p>Each step either returns a movement or leaves the decision to the next step. The order is the
     * priority: avoiding a collision comes before arriving, and arriving comes before turning or flying on.
     *
     * @return the movement to apply this tick
     */
    private FlightStep nextStep() {
        if (crash.isRecovering()) {
            return crash.recover();
        }
        FlightPath path = new FlightPath(dragon);
        FlightGoal course = currentCourse();
        return avoidObstacle(path, course)
            .or(() -> arrive(path, course))
            .or(this::coastWhileSearching)
            .or(this::settleOntoApproach)
            .or(() -> turnOnTheSpot(course))
            .orElseGet(() -> followCourse(course));
    }

    private Optional<FlightStep> avoidObstacle(FlightPath path, FlightGoal course) {
        if (route == RouteState.BRAKING) {
            route = RouteState.CLEAR;
            return Optional.of(brakeForObstacle());
        }
        if (route == RouteState.BACKWINGING) {
            return Optional.of(backOut(path, course));
        }
        if (route == RouteState.BLOCKED || path.mustBrake()) {
            return Optional.of(brakeForObstacle());
        }
        return Optional.empty();
    }

    private FlightStep backOut(FlightPath path, FlightGoal course) {
        FlightGoal exit = new FlightGoal(course.destination(), Arrival.FLY_TO, course.speed(), CONTACT_TOLERANCE, Clearance.COMMAND);
        // When she already overlaps terrain, every movement looks obstructed, including the one that frees her.
        // Skip the obstruction check so she can leave.
        if (path.overlap(dragon.position()).isPresent()) {
            return FlightStep.settle(dragon.position(), dragon.getDeltaMovement(), dragon.getYRot(), exit);
        }
        return settle(exit);
    }

    private Optional<FlightStep> arrive(FlightPath path, FlightGoal course) {
        if (goal == null) {
            return Optional.empty();
        }
        Vec3 velocity = dragon.getDeltaMovement();
        float yaw = dragon.getYRot();
        boolean touching = goal.touches(arrivalBox());
        if (goal.arrival() == Arrival.FLY_THROUGH) {
            return touching ? Optional.of(new FlightStep(velocity, yaw, 0, DragonStance.FLY)) : Optional.empty();
        }
        if (touching || brakingPastDetour(velocity, course)) {
            return Optional.of(FlightStep.brake(velocity, yaw));
        }
        if (approach != null || !goal.contains(dragon.position())) {
            return Optional.empty();
        }
        if (path.exclusion(goal.destination()).isEmpty()) {
            return Optional.of(FlightStep.steer(dragon.position(), velocity, yaw, goal, FlightClearance.sample(dragon, goal)));
        }
        approach(path.approach(dragon.position(), goal.destination(), goal.tolerance()));
        return settleOntoApproach();
    }

    private boolean brakingPastDetour(Vec3 velocity, FlightGoal course) {
        boolean diverted = course != goal || route == RouteState.SEARCHING;
        return approach == null && diverted && FlightStep.needsArrivalBrake(dragon.position(), velocity, goal);
    }

    private Optional<FlightStep> coastWhileSearching() {
        if (route != RouteState.SEARCHING) {
            return Optional.empty();
        }
        Vec3 velocity = dragon.getDeltaMovement();
        DragonStance stance = velocity.lengthSqr() == 0 ? DragonStance.HOVER : DragonStance.GLIDE;
        return Optional.of(new FlightStep(velocity, dragon.getYRot(), 0, stance));
    }

    private Optional<FlightStep> settleOntoApproach() {
        if (approach == null || approach.destination().distanceTo(dragon.position()) > FlightStep.MIN_RADIUS) {
            return Optional.empty();
        }
        pivot.stop();
        return Optional.of(settle(approach));
    }

    private FlightStep settle(FlightGoal spot) {
        Vec3 velocity = dragon.getDeltaMovement();
        FlightStep step = FlightStep.settle(dragon.position(), velocity, dragon.getYRot(), spot);
        return FlightClearance.obstructed(dragon, step.velocity()) ? FlightStep.brake(velocity, dragon.getYRot()) : step;
    }

    private Optional<FlightStep> turnOnTheSpot(FlightGoal course) {
        if (course == null) {
            return Optional.empty();
        }
        Vec3 velocity = dragon.getDeltaMovement();
        boolean stopped = velocity.lengthSqr() == 0;
        if (!stopped && pivot.requiredBeforeDeparture(course)) {
            return Optional.of(FlightStep.brake(velocity, dragon.getYRot()));
        }
        boolean direct = course == goal;
        if (pivot.active() || stopped && pivot.needed(course, direct)) {
            return Optional.of(pivot.step(course, direct));
        }
        return Optional.empty();
    }

    public boolean needsDepartureHeading(Vec3 waypoint) {
        if (dragon.getDeltaMovement().lengthSqr() != 0) {
            return false;
        }
        Vec3 forward = FlightStep.forward(dragon.getYRot());
        return forward.dot(waypoint.subtract(dragon.position())) < 0 || pivot.departureBlocked();
    }

    public boolean mustTurnFirst() {
        return pivot.requiredBeforeDeparture(currentCourse());
    }

    private FlightStep followCourse(FlightGoal course) {
        Vec3 velocity = dragon.getDeltaMovement();
        float yaw = dragon.getYRot();
        if (hovering > 0 && course == null) {
            hovering--;
            return new FlightStep(Vec3.ZERO, yaw, 0, DragonStance.HOVER);
        }
        hovering = 0;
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
        if (!crash.impact(incoming)) {
            return;
        }
        dragon.getBrain().stopAll((ServerLevel) dragon.level(), dragon);
        dragon.getNavigation().stop();
        dragon.clearCommandedPose();
        cancel(goal);
        hovering = 0;
        crash.stun();
    }

    public void save(CompoundTag tag) {
        pivot.save(tag);
        crash.save(tag);
        tag.putInt("HoverTicks", hovering);
    }

    public void load(CompoundTag tag) {
        cancel(goal);
        pullingUp = false;
        crash.load(tag);
        hovering = Mth.clamp(tag.getInt("HoverTicks"), 0, MAX_HOVER);
    }

    public void restorePivot(CompoundTag tag) {
        if (goal != null) {
            pivot.restore(tag);
        }
    }
}
