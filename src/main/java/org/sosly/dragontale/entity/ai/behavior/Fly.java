package org.sosly.dragontale.entity.ai.behavior;

import java.util.Map;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPose;
import org.sosly.dragontale.entity.ai.control.FlightGoal;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.animation.DragonStance;

public final class Fly extends DragonBehavior<FlightGoal> {
    private static final int STALL_TICKS = 100;
    private FlightGoal request;
    private boolean blocked;
    private int stalled;
    private double bestDistance;
    private Vec3 waypoint;
    private double bestWaypointDistance;

    public Fly() {
        super(Map.of(), Integer.MAX_VALUE);
    }

    public static FlightGoal command(Vec3 destination, Arrival arrival, double speed) {
        return new FlightGoal(destination, arrival, speed, 2, Clearance.COMMAND);
    }

    @Override
    protected boolean canStart(ServerLevel level, BaseDragon dragon) {
        return false;
    }

    @Override
    public boolean conflictsWith(DragonPose pose) {
        return pose instanceof DragonStance;
    }

    @Override
    protected void start(ServerLevel level, BaseDragon dragon, long time, Optional<FlightGoal> input) {
        request = input.orElseThrow();
        stalled = 0;
        bestDistance = dragon.position().distanceTo(request.destination());
        waypoint = null;
        dragon.flight().follow(request);
    }

    @Override
    protected boolean canStillUse(ServerLevel level, BaseDragon dragon, long time) {
        return dragon.flight().goal() == request;
    }

    @Override
    protected void tick(ServerLevel level, BaseDragon dragon, long time) {
        blocked = dragon.flight().routeBlocked(request);
        Vec3 position = dragon.position();
        double distance = position.distanceTo(request.destination());
        double threshold = Math.min(1, request.speed());
        if (advancedAlongDetour(position, dragon.flight().currentCourse(), threshold) || bestDistance - distance >= threshold) {
            bestDistance = distance;
            stalled = 0;
            return;
        }
        if (dragon.flight().planner().searching()) {
            return;
        }
        stalled++;
        if (stalled >= STALL_TICKS) {
            doStop(level, dragon, time);
        }
    }

    private boolean advancedAlongDetour(Vec3 position, FlightGoal course, double threshold) {
        if (course == request) {
            waypoint = null;
            return false;
        }
        double distance = position.distanceTo(course.destination());
        if (!course.destination().equals(waypoint)) {
            waypoint = course.destination();
            bestWaypointDistance = distance;
            return false;
        }
        if (bestWaypointDistance - distance < threshold) {
            return false;
        }
        bestWaypointDistance = distance;
        return true;
    }

    @Override
    protected void stop(ServerLevel level, BaseDragon dragon, long time) {
        dragon.flight().cancel(request);
        request = null;
        blocked = false;
    }

    @Override
    public String debugString() {
        String name = request != null && request.arrival() == Arrival.FLY_THROUGH ? "FlyThrough" : "FlyTo";
        return blocked ? name + " (blocked)" : name;
    }

    public void save(BaseDragon dragon, CompoundTag tag) {
        if (request == null || dragon.flight().goal() != request) {
            return;
        }
        CompoundTag target = new CompoundTag();
        target.putDouble("X", request.destination().x);
        target.putDouble("Y", request.destination().y);
        target.putDouble("Z", request.destination().z);
        target.putDouble("Speed", request.speed());
        target.putInt("StalledTicks", stalled);
        target.putDouble("BestDistance", bestDistance);
        target.putBoolean("Through", request.arrival() == Arrival.FLY_THROUGH);
        tag.put("FlightCommand", target);
    }

    public void load(BaseDragon dragon, CompoundTag tag) {
        if (!tag.contains("FlightCommand")) {
            return;
        }
        CompoundTag target = tag.getCompound("FlightCommand");
        Vec3 destination = new Vec3(target.getDouble("X"), target.getDouble("Y"), target.getDouble("Z"));
        Arrival arrival = target.getBoolean("Through") ? Arrival.FLY_THROUGH : Arrival.FLY_TO;
        double speed = target.getDouble("Speed");
        if (speed > 0 && Double.isFinite(speed)) {
            startCommanded(dragon, command(destination, arrival, speed));
            stalled = target.getInt("StalledTicks");
            bestDistance = target.getDouble("BestDistance");
            dragon.flight().restorePivot(tag);
        }
    }
}
