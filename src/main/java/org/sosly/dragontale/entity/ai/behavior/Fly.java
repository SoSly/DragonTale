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
    private FlightGoal request;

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
        dragon.flight().follow(request);
    }

    @Override
    protected boolean canStillUse(ServerLevel level, BaseDragon dragon, long time) {
        return dragon.flight().goal() == request;
    }

    @Override
    protected void stop(ServerLevel level, BaseDragon dragon, long time) {
        dragon.flight().cancel(request);
        request = null;
    }

    @Override
    public String debugString() {
        return request != null && request.arrival() == Arrival.FLY_THROUGH ? "FlyThrough" : "FlyTo";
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
        }
    }
}
