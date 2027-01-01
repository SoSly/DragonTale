package org.sosly.dragontale.entity.ai.behavior;

import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightEscape;
import org.sosly.dragontale.entity.ai.control.FlightGoal;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.sosly.dragontale.entity.ai.control.FlightRoute;
import org.sosly.dragontale.entity.ai.control.LocalAvoidance;
import org.sosly.dragontale.entity.ai.control.LocalDetour;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;

public final class AvoidObstacles extends DragonBehavior<Unit> {
    private static final int RETRY_TICKS = 20;
    private final FlightEscape escape = new FlightEscape();
    private final LocalDetour detour = new LocalDetour();
    private FlightGoal owner;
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
        escape.reset();
        detour.clear();
        owner = null;
        retryAt = 0;
        lastUpdate = Long.MIN_VALUE;
    }

    /**
     * Updates obstacle avoidance immediately before the flight controls move the dragon.
     *
     * <p>Freezing a dragon stops her Brain from running sensors or starting behaviors, but she can still be
     * commanded to fly. This runs both directly so that commanded flights avoid obstacles too.
     *
     * @param level the level she is flying in
     * @param dragon the dragon about to move
     */
    public void beforeFlight(ServerLevel level, BaseDragon dragon) {
        long time = level.getGameTime();
        if (dragon.isFrozen()) {
            Obstacles.detect(dragon);
        }
        if (!dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION)) {
            if (getStatus() == Status.RUNNING) {
                doStop(level, dragon, time);
            }
            // The way is clear, so she no longer needs a route. Any finished one starts from where she was when
            // the search began, and following it later could turn her back.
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
            detour.clear();
            escape.abandon();
            flight.brakeWhilePlanning();
            return;
        }
        if (escape.update(dragon, path, arrival(), time)) {
            detour.clear();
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
        return dragon.getBrain().hasMemoryValue(Obstacles.DETOUR) || path.evasionThreat().isPresent();
    }

    private void navigate(BaseDragon dragon, long time, FlightPath path) {
        var flight = dragon.flight();
        Vec3 target = flight.pathTarget();
        if (target == null) {
            return;
        }
        detour.update(dragon, path);
        Vec3 origin = detour.waypoint() == null ? dragon.position() : detour.waypoint();
        FlightRoute route = flight.planner().plan(dragon, path, origin, target, arrival());
        if (detour.waypoint() != null) {
            flight.avoid(target, detour.waypoint());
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
        if (detour.begin(dragon, local, evading)) {
            escape.depart();
            return;
        }
        if (escape.freed() || evading && local.onApproach()) {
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
            if (escape.beginWithoutRoomToTurn(dragon, path, lastUpdate)) {
                return;
            }
            steerLocally(dragon, path, target);
            return;
        }
        boolean leaving = escape.freed();
        escape.depart();
        if (route.finalApproach(waypoint)) {
            flight.approach(waypoint);
            return;
        }
        if (leaving || evading || flight.awaitingRoute() || flight.needsDepartureHeading(waypoint)) {
            flight.avoid(target, waypoint);
            // The new waypoint may require turning on the spot. Check for room now, because the turn starts this
            // tick and could swing a wing into a wall before the next check.
            escape.update(dragon, path, arrival(), lastUpdate);
        }
    }
}
