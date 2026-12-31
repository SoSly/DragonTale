package org.sosly.dragontale.entity.ai.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonHitbox;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.animation.pose.Backwing;

class FlightControlTest {
    private final ServerLevel level = mock(ServerLevel.class);
    private Dragon dragon;
    private FlightControl flight;

    private static final class Dragon extends BaseDragon {
        private boolean wall;
        private float damage;

        @SuppressWarnings("unchecked")
        Dragon(ServerLevel level) {
            super((EntityType<? extends BaseDragon>) (EntityType<?>) EntityType.ENDER_DRAGON, level);
        }

        @Override
        public void move(MoverType type, Vec3 movement) {
            horizontalCollision = wall;
            if (wall) {
                setDeltaMovement(movement.multiply(0, 1, 0));
            }
            setPos(position().add(getDeltaMovement()));
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            damage += amount;
            return true;
        }
    }

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void setup() {
        when(level.getRandom()).thenReturn(RandomSource.create(1));
        when(level.damageSources()).thenReturn(mock(DamageSources.class));
        dragon = new Dragon(level);
        dragon.setPos(0, 100, 0);
        dragon.setYRot(0);
        flight = dragon.flight();
    }

    @Test
    void flyToHoldsForThreeCyclesThenGlidesWithoutChoosingAGoal() {
        var goal = new FlightGoal(new Vec3(0, 100, -50), Arrival.FLY_TO, 16, 2, Clearance.NORMAL);
        flight.follow(goal);
        for (int i = 0; i < 100 && flight.goal() != null; i++) {
            flight.tick();
        }
        assertNull(flight.goal());
        Vec3 stop = dragon.position();
        assertTrue(goal.contains(stop));
        for (int i = 0; i < 3 * Backwing.CYCLE_TICKS; i++) {
            assertEquals(stop, dragon.position());
            assertEquals(0, dragon.getDeltaMovement().length());
            flight.tick();
        }
        assertTrue(dragon.getZ() < stop.z);
        assertTrue(dragon.getY() < stop.y);
        assertNull(flight.goal());
    }

    @Test
    void newRequestOutlivesOldOwnerAndFliesThroughFromTheGround() {
        dragon.setOnGround(true);
        var first = new FlightGoal(new Vec3(0, 120, -80), Arrival.FLY_THROUGH, 32, 2, Clearance.COMMAND);
        var second = new FlightGoal(first.destination(), first.arrival(), first.speed(), first.tolerance(), first.clearance());
        flight.follow(first);
        flight.follow(second);
        flight.cancel(first);
        assertSame(second, flight.goal());
        assertTrue(flight.isFlying());
        for (int i = 0; i < 100 && flight.goal() != null; i++) {
            flight.tick();
        }
        assertNull(flight.goal());
        assertTrue(dragon.getY() > 117);
        assertEquals(1.6, dragon.getDeltaMovement().length(), 0.001);
    }

    @Test
    void closeWaypointInsideTheTurningCircleDoesNotBecomeAnEndlessOrbit() {
        var goal = new FlightGoal(new Vec3(2.7, 100, -0.225), Arrival.FLY_TO, 32, 2, Clearance.NORMAL);
        dragon.setDeltaMovement(0, 0, -0.45);
        flight.follow(goal);
        double farthest = 0;
        for (int i = 0; i < 200 && flight.goal() != null; i++) {
            flight.tick();
            farthest = Math.max(farthest, dragon.position().distanceTo(goal.destination()));
        }
        assertTrue(farthest >= 16);
        assertNull(flight.goal());
        assertTrue(goal.contains(dragon.position()));
    }

    @Test
    void blockedRouteBrakesImmediatelyAndHarmlessContactDoesNotStun() {
        dragon.setDeltaMovement(0, 0, -0.35);
        dragon.wall = true;
        flight.reportBlockedRoute();
        flight.tick();
        assertEquals(0, dragon.getDeltaMovement().length());
        assertEquals(0, dragon.damage);
        assertFalse(flight.isStunned());
    }

    @Test
    void impactAbandonsTheGoalAndMidairRecoveryArrestsTheFall() {
        crash();
        for (int i = 1; i < 60; i++) {
            flight.tickStun();
            assertTrue(flight.isStunned());
        }
        dragon.setDeltaMovement(0, -2, 0);
        dragon.fallDistance = 80;
        flight.tickStun();
        assertFalse(flight.isStunned());
        flight.tick();
        assertTrue(dragon.getDeltaMovement().y > -2);
        assertTrue(dragon.fallDistance > 0);
        for (int i = 0; i < 20 && flight.isRecovering(); i++) {
            flight.tick();
        }
        assertFalse(flight.isRecovering());
        assertEquals(0, dragon.fallDistance);
        assertNull(flight.goal());
    }

    @Test
    void touchdownAndReloadPreserveTheOriginalStunDeadline() {
        crash();
        for (int i = 0; i < 30; i++) {
            flight.tickStun();
        }
        CompoundTag tag = new CompoundTag();
        flight.save(tag);
        var restored = new Dragon(level);
        restored.flight().load(tag);
        restored.setOnGround(true);
        for (int i = 0; i < 30; i++) {
            assertTrue(restored.flight().isStunned());
            restored.flight().tickStun();
        }
        assertFalse(restored.flight().isStunned());
        assertFalse(restored.flight().isFlying());
    }

    private void crash() {
        flight.follow(new FlightGoal(new Vec3(0, 100, -40), Arrival.FLY_THROUGH, 20, 2, Clearance.LOW));
        dragon.setDeltaMovement(0, 0, -1);
        dragon.wall = true;
        flight.reportBlockedRoute();
        flight.tick();
        dragon.wall = false;
        assertEquals(6.35, dragon.damage, 0.001);
        assertTrue(flight.isStunned());
        assertNull(flight.goal());
    }

    @Test
    void detectsRisingGroundAheadAndAllowsOnlyDeliberatelyLowApproaches() {
        terrain(new AABB(-20, 70, -40, 20, 94, -18), new AABB(-20, 122, -40, 20, 160, 20));
        dragon.setDeltaMovement(0, 0, -0.8);
        flight.tick();
        assertTrue(dragon.getDeltaMovement().y > 0);
        Vec3 low = new Vec3(0, 97, -25);
        var normal = new FlightGoal(low, Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL);
        assertEquals(102, FlightClearance.sample(dragon, normal).floor(), 0.001);
        var command = new FlightGoal(low, Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        assertEquals(low.y, FlightClearance.sample(dragon, command).floor(), 0.001);
        var high = new FlightGoal(low.add(0, 30, 0), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        assertEquals(102, FlightClearance.sample(dragon, high).floor(), 0.001);
        var charge = new FlightGoal(low, Arrival.FLY_THROUGH, 16, 2, Clearance.LOW);
        assertTrue(FlightClearance.sample(dragon, charge).floor() < low.y);
    }

    private void terrain(AABB... blocks) {
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB bounds = call.getArgument(1);
            return Arrays.stream(blocks).filter(bounds::intersects).map(Shapes::create).toList();
        });
    }

    @Test
    void steersAwayFromNearbyWallAndCeiling() {
        terrain(new AABB(-20, 80, -100, -10, 120, 20), new AABB(-20, 111, -100, 20, 130, 20));
        flight.follow(new FlightGoal(new Vec3(0, 100, -80), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL));
        for (int i = 0; i < 20; i++) {
            flight.tick();
        }
        assertTrue(dragon.getX() > 0);
        assertTrue(dragon.getY() < 100);
    }

    @Test
    void relaxesPreferredMarginsToReachACommandedPointNearTheRoofAndWall() {
        terrain(new AABB(-20, 70, -100, 20, 81, 20), new AABB(-20, 111, -100, 20, 130, 20),
            new AABB(-20, 81, -100, -9, 111, 20));
        var goal = new FlightGoal(new Vec3(0, 100, -80), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        for (int i = 0; i < 160 && flight.goal() != null; i++) {
            flight.tick();
            assertTrue(dragon.getBoundingBox().minX >= -9);
            assertTrue(dragon.getBoundingBox().maxY <= 111);
        }
        assertNull(flight.goal());
        assertTrue(goal.contains(dragon.position()));
    }

    @Test
    void acceptsLessThanEightBlocksOnAllSidesInAPassableTunnel() {
        terrain(new AABB(-20, 70, -100, 20, 99, 20), new AABB(-20, 109, -100, 20, 130, 20),
            new AABB(-20, 70, -100, -9, 130, 20), new AABB(9, 70, -100, 20, 130, 20));
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL));
        for (int i = 0; i < 120 && flight.goal() != null; i++) {
            flight.tick();
            assertEquals(100, dragon.getY(), 0.001);
            assertEquals(0, dragon.getX(), 0.001);
        }
        assertNull(flight.goal());
        assertTrue(dragon.getZ() <= -58);
    }

    @Test
    void checksProtrudingPartsEvenWhenTheBodyFits() {
        terrain(new AABB(-10, 97, -15, 10, 99, -10));
        Vec3 travel = new Vec3(0, 0, -16);
        assertFalse(FlightClearance.obstructed(dragon, travel));
        var tail = dragon.getParts()[DragonHitbox.TAIL_TIP.ordinal()];
        tail.setPos(0, 98, 4);
        assertTrue(FlightClearance.obstructed(dragon, travel));
    }

    @Test
    void sweptFitCheckFindsThinBarriersButNotEmptyDiagonalCorners() {
        terrain(new AABB(-8, 100, -19, -6, 110, -18), new AABB(18, 100, 6, 19, 110, 8));
        assertFalse(FlightClearance.obstructed(dragon, new Vec3(15, 0, -15)));
        assertTrue(FlightClearance.obstructed(dragon, new Vec3(0, 0, -40)));
        assertTrue(FlightClearance.obstructed(dragon, new Vec3(40, 0, 0)));
    }

    @Test
    void evenALowFlightCommandBrakesBeforeAnUndersizedOpening() {
        terrain(new AABB(-20, 80, -40, -7.5, 140, -30), new AABB(7.5, 80, -40, 20, 140, -30));
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        for (int i = 0; i < 120; i++) {
            flight.tick();
            assertTrue(dragon.getBoundingBox().minZ >= -30);
        }
        assertTrue(dragon.getZ() < -15);
        assertEquals(0, dragon.getDeltaMovement().length());
    }

    @Test
    void brakesBeforeACeilingTooLowForTheBodyEvenWithClearanceOverridden() {
        terrain(new AABB(-20, 80, -100, 20, 100, 20), new AABB(-20, 107, -100, 20, 130, -30));
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.LOW));
        for (int i = 0; i < 120; i++) {
            flight.tick();
            assertTrue(dragon.getBoundingBox().minZ >= -30);
            assertTrue(dragon.getY() >= 100);
        }
    }
}
