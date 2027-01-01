package org.sosly.dragontale.entity.ai.control;

import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;

public final class LocalDetour {
    private Vec3 waypoint;

    public Vec3 waypoint() {
        return waypoint;
    }

    public void update(BaseDragon dragon, FlightPath path) {
        if (waypoint == null) {
            return;
        }
        if (dragon.flight().passed(waypoint) || path.obstruction(dragon.position(), waypoint).isPresent()) {
            clear();
        }
    }

    public boolean begin(BaseDragon dragon, LocalAvoidance local, boolean evading) {
        var flight = dragon.flight();
        Vec3 correction = local.correction(dragon.getBrain().getMemory(Obstacles.OBSTRUCTION).orElseThrow());
        if (correction == null) {
            return false;
        }
        if (!evading && !flight.awaitingRoute() && !flight.needsDepartureHeading(correction)) {
            return false;
        }
        waypoint = correction;
        flight.avoid(local.target(), waypoint);
        return true;
    }

    public void clear() {
        waypoint = null;
    }
}
