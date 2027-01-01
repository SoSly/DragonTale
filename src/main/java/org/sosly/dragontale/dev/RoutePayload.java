package org.sosly.dragontale.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;

public record RoutePayload(ResourceLocation dimension, Optional<Vec3> destination, List<Vec3> points) implements CustomPacketPayload {
    public static final Type<RoutePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DragonTale.MOD_ID, "debug_route"));
    private static final StreamCodec<FriendlyByteBuf, Vec3> POINT = StreamCodec.of(FriendlyByteBuf::writeVec3, FriendlyByteBuf::readVec3);
    public static final StreamCodec<FriendlyByteBuf, RoutePayload> CODEC = StreamCodec.composite(
        ResourceLocation.STREAM_CODEC, RoutePayload::dimension,
        ByteBufCodecs.optional(POINT), RoutePayload::destination,
        POINT.apply(ByteBufCodecs.list(4098)), RoutePayload::points, RoutePayload::new);

    public RoutePayload {
        points = List.copyOf(points);
    }

    public static RoutePayload capture(BaseDragon dragon) {
        var flight = dragon.flight();
        var goal = flight.goal();
        var dimension = dragon.level().dimension().location();
        if (goal == null) {
            return new RoutePayload(dimension, Optional.empty(), List.of());
        }
        var course = flight.currentCourse();
        List<Vec3> points = new ArrayList<>();
        points.add(dragon.position());
        if (course != goal && course.arrival() == Arrival.FLY_TO) {
            points.add(course.destination());
            return new RoutePayload(dimension, Optional.of(goal.destination()), points);
        }
        List<Vec3> bends = flight.planner().remainingWaypoints();
        if (course == goal) {
            points.addAll(bends);
        } else {
            points.add(course.destination());
            int current = bends.indexOf(course.destination());
            if (current >= 0) {
                points.addAll(bends.subList(current + 1, bends.size()));
            }
        }
        if (!points.getLast().equals(goal.destination())) {
            points.add(goal.destination());
        }
        return new RoutePayload(dimension, Optional.of(goal.destination()), points);
    }

    @Override
    public Type<RoutePayload> type() {
        return TYPE;
    }
}
