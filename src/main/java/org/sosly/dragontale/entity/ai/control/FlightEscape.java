package org.sosly.dragontale.entity.ai.control;

import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;

public final class FlightEscape {
    private static final int RETRY_TICKS = 20;
    private static final int TIMEOUT_TICKS = 100;
    private static final double EXIT_TOLERANCE = 0.1;
    private Vec3 exit;
    private long deadline;
    private long nextSearch;
    private boolean freed;

    public boolean update(BaseDragon dragon, FlightPath path, Arrival arrival, long time) {
        var flight = dragon.flight();
        Vec3 target = flight.pathTarget();
        if (target == null) {
            return false;
        }
        if (exit == null && flight.stuckOn().isPresent()) {
            findExit(dragon, path, time);
        }
        if (exit == null) {
            return false;
        }
        flight.planner().plan(dragon, path, exit, target, arrival);
        if (time < deadline && dragon.position().distanceTo(exit) > EXIT_TOLERANCE) {
            flight.backwing(target, exit);
            return true;
        }
        flight.brakeWhilePlanning();
        if (dragon.getDeltaMovement().lengthSqr() == 0) {
            exit = null;
            freed = true;
        }
        return true;
    }

    public boolean beginWithoutRoomToTurn(BaseDragon dragon, FlightPath path, long time) {
        if (dragon.getDeltaMovement().lengthSqr() > 0 || path.hasRoomToTurn()) {
            return false;
        }
        findExit(dragon, path, time);
        if (exit == null) {
            return false;
        }
        var flight = dragon.flight();
        flight.backwing(flight.pathTarget(), exit);
        return true;
    }

    public boolean freed() {
        return freed;
    }

    public void depart() {
        freed = false;
    }

    public void abandon() {
        exit = null;
    }

    public void reset() {
        exit = null;
        nextSearch = 0;
        freed = false;
    }

    private void findExit(BaseDragon dragon, FlightPath path, long time) {
        if (time < nextSearch) {
            return;
        }
        nextSearch = time + RETRY_TICKS;
        exit = path.wayOut();
        deadline = time + TIMEOUT_TICKS;
    }
}
