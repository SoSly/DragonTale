package org.sosly.dragontale.entity.ai.control;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;

/** Owned by the flight request, not by a sensor detection or a local steering maneuver. */
public final class FlightPlanner {
    private FlightRoute route;
    private long lastAdvance = Long.MIN_VALUE;

    public boolean hasRoute() {
        return route != null && route.hasRoute();
    }

    public List<Vec3> remainingWaypoints() {
        return hasRoute() ? route.remainingWaypoints() : List.of();
    }

    public boolean searching() {
        return route != null && route.searching();
    }

    public FlightRoute plan(BaseDragon dragon, FlightPath path, Vec3 origin, Vec3 target, Arrival mode) {
        if (route == null) {
            route = new FlightRoute(path, origin, target, mode);
        }
        advance(dragon.level().getGameTime());
        return route;
    }

    void advance(long time) {
        if (searching() && lastAdvance != time) {
            lastAdvance = time;
            route.advance();
        }
    }

    public void releaseResult() {
        if (!searching()) {
            route = null;
        }
    }

    void cancel() {
        route = null;
        lastAdvance = Long.MIN_VALUE;
    }
}
