package org.sosly.dragontale.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.behavior.Fly;
import org.sosly.dragontale.entity.ai.control.FlightControl;
import org.sosly.dragontale.entity.ai.control.FlightGoal;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightPlanner;

class RoutePayloadTest {
    private final BaseDragon dragon = mock(BaseDragon.class);
    private final FlightControl flight = mock(FlightControl.class);
    private final FlightPlanner planner = mock(FlightPlanner.class);
    private final Vec3 start = new Vec3(17, 111, -12);
    private final Vec3 bend = new Vec3(25, 115, -24);
    private final Vec3 end = new Vec3(34.25, 128, -35.125);
    private final FlightGoal goal = Fly.command(end, Arrival.FLY_TO, 16);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void setup() {
        Level level = mock(Level.class);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(dragon.level()).thenReturn(level);
        when(dragon.position()).thenReturn(start);
        when(dragon.flight()).thenReturn(flight);
        when(flight.goal()).thenReturn(goal);
        when(flight.currentCourse()).thenReturn(goal);
        when(flight.planner()).thenReturn(planner);
    }

    @Test
    void directRouteAndClearedRouteRoundTrip() {
        var route = snapshot();
        assertEquals(Level.OVERWORLD.location(), route.dimension());
        assertEquals(end, route.destination().orElseThrow());
        assertEquals(List.of(start, end), route.points());
        when(flight.goal()).thenReturn(null);
        var cleared = snapshot();
        assertTrue(cleared.destination().isEmpty());
        assertTrue(cleared.points().isEmpty());
    }

    @Test
    void showsRemainingBendsWithoutRepeatingTheActiveWaypoint() {
        Vec3 next = new Vec3(31, 122, -24);
        when(planner.remainingWaypoints()).thenReturn(List.of(bend, next));
        assertEquals(List.of(start, bend, next, end), snapshot().points());
        when(flight.currentCourse()).thenReturn(Fly.command(bend, Arrival.FLY_THROUGH, 16));
        assertEquals(List.of(start, bend, next, end), snapshot().points());
        when(flight.currentCourse()).thenReturn(Fly.command(next, Arrival.FLY_THROUGH, 16));
        assertEquals(List.of(start, next, end), snapshot().points());
    }

    @Test
    void preservesTheDestinationDuringLocalSteeringAndAnObstructedFinish() {
        when(flight.currentCourse()).thenReturn(Fly.command(bend, Arrival.FLY_THROUGH, 16));
        assertEquals(List.of(start, bend, end), snapshot().points());
        when(flight.currentCourse()).thenReturn(Fly.command(bend, Arrival.FLY_TO, 16));
        var approach = snapshot();
        assertEquals(List.of(start, bend), approach.points());
        assertEquals(end, approach.destination().orElseThrow());
    }

    private RoutePayload snapshot() {
        var payload = RoutePayload.capture(dragon);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            RoutePayload.CODEC.encode(buffer, payload);
            var received = RoutePayload.CODEC.decode(buffer);
            assertEquals(payload, received);
            return received;
        } finally {
            buffer.release();
        }
    }
}
