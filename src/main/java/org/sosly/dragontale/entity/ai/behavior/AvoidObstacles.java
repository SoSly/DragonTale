package org.sosly.dragontale.entity.ai.behavior;

import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.sosly.dragontale.entity.ai.control.FlightRoute;
import org.sosly.dragontale.entity.ai.control.LocalAvoidance;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;

public final class AvoidObstacles extends DragonBehavior<Unit> {
    private static final int RETRY_TICKS = 20;
    private static final double EXIT_TOLERANCE = 0.1;
    private FlightGoal owner;
    private static final int ESCAPE_TICKS = 100;
    private Vec3 temporary;
    private Vec3 exit;
    private long exitDeadline;
    private long nextEscape;
    private boolean escaped;
    private long retryAt;
    private long lastUpdate = Long.MIN_VALUE;

    public AvoidObstacles() {
        super(Map.of(Obstacles.OBSTRUCTION, MemoryStatus.VALUE_PRESENT), Integer.MAX_VALUE);
    }

    @Override
    protected void start(ServerLevel level, BaseDragon dragon, long time, Optional<Unit> input) {
        if (input.isPresent()) {
            Obstacles.detect(dragon);
            update(dragon, time);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, BaseDragon dragon, long time) {
        return dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION) && dragon.flight().pathTarget() != null;
    }

    @Override
    protected void stop(ServerLevel level, BaseDragon dragon, long time) {
        reset();
        dragon.flight().clearAvoidance();
    }

    private void reset() {
        temporary = null;
        exit = null;
        nextEscape = 0;
        escaped = false;
        owner = null;
        retryAt = 0;
        lastUpdate = Long.MIN_VALUE;
    }

    /** Commanded flight runs even when freeze suspends the Brain's regular sensor and behavior starts. */
    public void beforeFlight(ServerLevel level, BaseDragon dragon) {
        long time = level.getGameTime();
        if (dragon.isFrozen()) {
            Obstacles.detect(dragon);
        }
        if (!dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION)) {
            if (getStatus() == Status.RUNNING) {
                doStop(level, dragon, time);
            }
            // A route that arrives after the way has cleared starts from somewhere she has already left.
            dragon.flight().planner().releaseResult();
            return;
        }
        if (getStatus() == Status.STOPPED && !tryStart(level, dragon, time)) {
            return;
        }
        update(dragon, time);
    }

    private void update(BaseDragon dragon, long time) {
        var flight = dragon.flight();
        if (owner != flight.goal()) {
            reset();
            owner = flight.goal();
        }
        if (lastUpdate == time || !dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION)) {
            return;
        }
        lastUpdate = time;
        FlightPath path = new FlightPath(dragon);
        if (owner != null && owner.clearance() == Clearance.CHARGE) {
            if (!flight.mustTurnFirst() && path.evasionThreat().isPresent()) {
                flight.reportBlockedRoute();
            }
            return;
        }
        if (flight.atGoal() || arrival() == Arrival.FLY_TO && path.canBrakeInto(owner)) {
            temporary = null;
            exit = null;
            flight.brakeWhilePlanning();
            return;
        }
        if (escape(dragon, time, path)) {
            return;
        }
        if (!flight.awaitingRoute() && flight.mustTurnFirst()) {
            return;
        }
        if (time < retryAt) {
            flight.reportBlockedRoute();
            return;
        }
        navigate(dragon, time, path);
    }

    private Arrival arrival() {
        return owner == null ? Arrival.FLY_THROUGH : owner.arrival();
    }

    private boolean needsEvasion(BaseDragon dragon, FlightPath path) {
        // Keep a committed detour until the original path clears, even after banking away from the threat.
        return dragon.getBrain().hasMemoryValue(Obstacles.DETOUR) || path.evasionThreat().isPresent();
    }

    /** Backwing until she is free. The route search continues from the spot she is heading for. */
    private boolean escape(BaseDragon dragon, long time, FlightPath path) {
        var flight = dragon.flight();
        Vec3 target = flight.pathTarget();
        if (target == null) {
            return false;
        }
        if (exit == null && flight.stuckOn().isPresent()) {
            findExit(dragon, time, path);
        }
        if (exit == null) {
            return false;
        }
        flight.planner().plan(dragon, path, exit, target, arrival());
        if (time >= exitDeadline || dragon.position().distanceTo(exit) <= EXIT_TOLERANCE) {
            // Come to a full stop, so she turns in the space she made instead of drifting back.
            flight.brakeWhilePlanning();
            if (dragon.getDeltaMovement().lengthSqr() == 0) {
                exit = null;
                escaped = true;
            }
            return true;
        }
        flight.backwing(target, exit);
        return true;
    }

    private void findExit(BaseDragon dragon, long time, FlightPath path) {
        if (time < nextEscape) {
            return;
        }
        nextEscape = time + RETRY_TICKS;
        exit = path.wayOut();
        exitDeadline = time + ESCAPE_TICKS;
        if (exit != null) {
            temporary = null;
        }
    }

    private void navigate(BaseDragon dragon, long time, FlightPath path) {
        var flight = dragon.flight();
        Vec3 target = flight.pathTarget();
        if (target == null) {
            return;
        }
        if (temporary != null && (flight.passed(temporary) || path.obstruction(dragon.position(), temporary).isPresent())) {
            temporary = null;
        }
        Vec3 origin = temporary == null ? dragon.position() : temporary;
        FlightRoute route = flight.planner().plan(dragon, path, origin, target, arrival());
        if (temporary != null) {
            // Finish the maneuver, even if a route arrives or another dodge starts to look better.
            flight.avoid(target, temporary);
            return;
        }
        if (route.searching()) {
            steerLocally(dragon, path, target);
            return;
        }
        if (!route.hasRoute()) {
            flight.planner().releaseResult();
            retryAt = time + RETRY_TICKS;
            flight.reportBlockedRoute();
            return;
        }
        followRoute(dragon, path, route, target);
    }

    private void steerLocally(BaseDragon dragon, FlightPath path, Vec3 target) {
        var flight = dragon.flight();
        boolean evading = needsEvasion(dragon, path);
        boolean stopped = dragon.getDeltaMovement().lengthSqr() == 0;
        if (!evading && !stopped && !flight.awaitingRoute()) {
            return;
        }
        var local = new LocalAvoidance(path, dragon.position(), target, arrival());
        Vec3 correction = local.correction(dragon.getBrain().getMemory(Obstacles.OBSTRUCTION).orElseThrow());
        if (correction != null && (evading || flight.awaitingRoute() || flight.needsDepartureHeading(correction))) {
            temporary = correction;
            escaped = false;
            flight.avoid(target, correction);
        } else if (escaped) {
            // The goal is still behind whatever she just backed away from.
            flight.brakeWhilePlanning();
        } else if (evading && local.onApproach()) {
            flight.brakeWhilePlanning();
        } else if (evading) {
            flight.continueDuringSearch();
        }
    }

    private void followRoute(BaseDragon dragon, FlightPath path, FlightRoute route, Vec3 target) {
        var flight = dragon.flight();
        boolean evading = needsEvasion(dragon, path);
        Vec3 waypoint = route.next(path, dragon.position(), dragon.getDeltaMovement());
        if (waypoint == null) {
            flight.planner().releaseResult();
            if (dragon.getDeltaMovement().lengthSqr() == 0 && !path.hasRoomToTurn()) {
                findExit(dragon, lastUpdate, path);
            }
            if (exit != null) {
                flight.backwing(target, exit);
                return;
            }
            steerLocally(dragon, path, target);
            return;
        }
        // After backing out, flying straight for the goal would lead back into the same spot.
        boolean leaving = escaped;
        escaped = false;
        if (route.finalApproach(waypoint)) {
            flight.approach(waypoint);
            return;
        }
        if (leaving || evading || flight.awaitingRoute() || flight.needsDepartureHeading(waypoint)) {
            flight.avoid(target, waypoint);
            // Check before the first degree of a turn, not after a wing is already in the wall.
            escape(dragon, lastUpdate, path);
        }
    }
}
