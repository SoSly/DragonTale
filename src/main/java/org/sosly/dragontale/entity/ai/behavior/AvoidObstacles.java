package org.sosly.dragontale.entity.ai.behavior;

import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.sosly.dragontale.entity.ai.control.FlightRoute;
import org.sosly.dragontale.entity.ai.control.LocalAvoidance;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;

public final class AvoidObstacles extends DragonBehavior<Unit> {
    private static final int RETRY_TICKS = 20;
    private FlightGoal owner;
    private Vec3 correction;
    private boolean checkedLocal;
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
        correction = null;
        checkedLocal = false;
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
            if (path.evasionThreat().isPresent()) {
                flight.reportBlockedRoute();
            }
            return;
        }
        if (time < retryAt) {
            flight.reportBlockedRoute();
            return;
        }
        navigate(dragon, time, path);
    }

    private boolean needsEvasion(BaseDragon dragon, FlightPath path) {
        // Keep a committed detour until the original path clears, even after banking away from the threat.
        return dragon.getBrain().hasMemoryValue(Obstacles.DETOUR) || path.evasionThreat().isPresent();
    }

    private void navigate(BaseDragon dragon, long time, FlightPath path) {
        var flight = dragon.flight();
        Vec3 target = flight.pathTarget();
        if (target == null) {
            return;
        }
        var mode = owner == null ? FlightGoal.Arrival.FLY_THROUGH : owner.arrival();
        FlightRoute route = flight.planner().plan(dragon, path, target, mode);
        if (route.searching()) {
            steerLocally(dragon, path, target);
            return;
        }
        if (!route.hasRoute()) {
            flight.planner().releaseResult();
            checkedLocal = false;
            correction = null;
            retryAt = time + RETRY_TICKS;
            flight.reportBlockedRoute();
            return;
        }
        followRoute(dragon, path, route, target);
    }

    private void steerLocally(BaseDragon dragon, FlightPath path, Vec3 target) {
        var flight = dragon.flight();
        var local = new LocalAvoidance(path, dragon.position(), target);
        if (correction != null && !local.canFollow(correction)) {
            checkedLocal = false;
            correction = null;
        }
        if (!checkedLocal) {
            var obstruction = dragon.getBrain().getMemory(Obstacles.OBSTRUCTION).orElseThrow();
            correction = local.correction(obstruction);
            checkedLocal = true;
        }
        boolean evading = needsEvasion(dragon, path);
        if (correction != null && (evading || flight.awaitingRoute() || flight.needsDepartureHeading(correction))) {
            flight.avoid(target, correction);
        } else if (evading) {
            flight.continueDuringSearch();
        }
    }

    private void followRoute(BaseDragon dragon, FlightPath path, FlightRoute route, Vec3 target) {
        var flight = dragon.flight();
        boolean evading = needsEvasion(dragon, path);
        Vec3 waypoint = route.next(path, dragon.position());
        if (waypoint == null) {
            flight.planner().releaseResult();
            checkedLocal = false;
            steerLocally(dragon, path, target);
            return;
        }
        if (route.finalApproach(waypoint)) {
            flight.approach(waypoint);
            return;
        }
        if (evading || flight.awaitingRoute() || flight.needsDepartureHeading(waypoint)) {
            flight.avoid(target, waypoint);
        }
    }
}
