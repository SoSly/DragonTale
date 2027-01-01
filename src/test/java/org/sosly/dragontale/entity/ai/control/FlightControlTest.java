package org.sosly.dragontale.entity.ai.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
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
            Vec3 allowed = new FlightPath(this).collide(movement);
            horizontalCollision = wall || allowed.x != movement.x || allowed.z != movement.z;
            verticalCollision = allowed.y != movement.y;
            setDeltaMovement(wall || allowed.x != movement.x ? 0 : movement.x, verticalCollision ? 0 : movement.y,
                wall || allowed.z != movement.z ? 0 : movement.z);
            setPos(position().add(allowed));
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
        when(level.getWorldBorder()).thenReturn(mock(WorldBorder.class));
        when(level.damageSources()).thenReturn(mock(DamageSources.class));
        when(level.getChunkSource()).thenReturn(mock(ServerChunkCache.class));
        when(level.getChunkSource().hasChunk(anyInt(), anyInt())).thenReturn(true);
        when(level.getMaxBuildHeight()).thenReturn(320);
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
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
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
        double slope = 20 / Math.hypot(80, 20);
        assertEquals(32 - (32 - 8) * slope, dragon.getDeltaMovement().length() * 20, 0.001);
    }

    @Test
    void flyToBrakesInsideTheBoxInsteadOfCirclingBackToAlignTheCenter() {
        var goal = new FlightGoal(new Vec3(2.7, 100, -0.225), Arrival.FLY_TO, 32, 2, Clearance.NORMAL);
        dragon.setDeltaMovement(0, 0, -0.45);
        flight.follow(goal);
        flight.tick();
        assertSame(goal, flight.goal());
        assertEquals(0.43, dragon.getDeltaMovement().length(), 0.001);
        for (int i = 0; i < 25 && flight.goal() != null; i++) {
            flight.tick();
        }
        assertNull(flight.goal());
        assertEquals(Vec3.ZERO, dragon.getDeltaMovement());
        assertEquals(0, dragon.getBoundingBox().distanceToSqr(goal.destination()));
    }

    @Test
    void flyToAcceptsAStationaryCornerEvenWithAnActiveDetour() {
        Vec3 corner = new Vec3(8, 109.5, 7.5);
        flight.follow(new FlightGoal(corner, Arrival.FLY_TO, 16, 2, Clearance.COMMAND));
        flight.avoid(corner, new Vec3(0, 150, -80));
        flight.tick();
        assertNull(flight.goal());
        assertEquals(new Vec3(0, 100, 0), dragon.position());
        assertEquals(Vec3.ZERO, dragon.getDeltaMovement());
    }

    @Test
    void flyToDescendsUntilTheBottomOfTheBoxActuallyTouches() {
        var goal = new FlightGoal(new Vec3(0, 92, 0), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        flight.tick();
        assertSame(goal, flight.goal());
        for (int tick = 0; tick < 40 && flight.goal() != null; tick++) {
            flight.tick();
        }
        assertNull(flight.goal());
        assertTrue(goal.touches(flight.arrivalBox()));
        assertEquals(Vec3.ZERO, dragon.getDeltaMovement());
    }

    @Test
    void lateDetourBesideAnObstructedPointStillFinishes() {
        terrain(new AABB(-146, 67, -284, -145, 68, -283));
        var goal = new FlightGoal(new Vec3(-145.81, 67.793, -282.872), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        dragon.setPos(-145.14, 69.28, -282.2);
        dragon.setDeltaMovement(0.103, -0.168, 0.021);
        flight.follow(goal);
        for (int tick = 0; tick < 60 && flight.goal() != null; tick++) {
            flight.avoid(goal.destination(), new Vec3(-125, 80, -279));
            flight.tick();
        }
        assertNull(flight.goal());
        assertEquals(Vec3.ZERO, dragon.getDeltaMovement());
        assertTrue(goal.touches(flight.arrivalBox()));
    }

    @Test
    void flyThroughAlreadyTouchingTheRearFaceDoesNotTurnOrSlowDown() {
        var goal = new FlightGoal(new Vec3(0, 104, 7.5), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        dragon.setDeltaMovement(0, 0, -0.8);
        flight.follow(goal);
        flight.tick();
        assertNull(flight.goal());
        assertEquals(new Vec3(0, 0, -0.8), dragon.getDeltaMovement());
        assertEquals(0, dragon.getYRot());
    }

    @Test
    void flyThroughReleasesOnFirstContactWithoutBraking() {
        var goal = new FlightGoal(new Vec3(0, 100, -8.5), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        dragon.setDeltaMovement(0, 0, -0.8);
        flight.follow(goal);
        flight.tick();
        assertNull(flight.goal());
        assertEquals(-0.8, dragon.getZ(), 0.001);
        assertEquals(-0.8, dragon.getDeltaMovement().z, 0.001);
    }

    @Test
    void blockedRouteBrakesImmediatelyAndHarmlessContactDoesNotStun() {
        dragon.setDeltaMovement(0, 0, -0.31);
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
        assertEquals(6.8, dragon.damage, 0.001);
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
        doAnswer(call -> {
            AABB bounds = call.getArgument(1);
            return Arrays.stream(blocks).filter(bounds::intersects).map(Shapes::create).toList();
        }).when(level).getBlockCollisions(any(), any());
    }

    private void assertPartsClear(AABB block) {
        for (var part : dragon.getParts()) {
            AABB bounds = part.relativeBounds().move(dragon.position());
            assertFalse(block.intersects(bounds.deflate(1.0E-6)), "Block " + block + " intersects " + bounds);
        }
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
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void acceptsLessThanEightBlocksOnAllSidesInAPassableTunnel() {
        terrain(new AABB(-20, 70, -100, 20, 99, 20), new AABB(-20, 109, -100, 20, 130, 20),
            new AABB(-20, 70, -100, -9, 130, 20), new AABB(9, 70, -100, 20, 130, 20));
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL));
        for (int i = 0; i < 120 && flight.goal() != null; i++) {
            flight.tick();
            for (var part : dragon.getParts()) {
                AABB bounds = part.relativeBounds().move(dragon.position());
                assertTrue(bounds.minY >= 99 && bounds.maxY <= 109);
                assertTrue(bounds.minX >= -9 && bounds.maxX <= 9);
            }
        }
        assertNull(flight.goal());
        assertTrue(dragon.getBoundingBox().minZ <= -60);
        assertTrue(dragon.getZ() > -53);
    }

    private void navigate(int tick) {
        when(level.getGameTime()).thenReturn((long) tick);
        dragon.travel(Vec3.ZERO);
    }

    @Test
    void slowDepartureDoesNotPivotForADistantPillar() {
        terrain(new AABB(-2, 0, -43, 2, 200, -41));
        flight.follow(new FlightGoal(new Vec3(0, 100, -100), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        for (int tick = 0; tick < 10; tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
            assertEquals(0, dragon.getYRot());
            assertEquals((tick + 1) * 0.035, dragon.getDeltaMovement().length(), 0.001);
        }
    }

    @Test
    void distantPillarDoesNotDivertCruiseUntilThereAreTwoStoppingDistancesLeft() {
        terrain(new AABB(-2, 0, -42, 2, 200, -40));
        flight.follow(new FlightGoal(new Vec3(0, 100, -100), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, -0.8);
        for (int tick = 0; tick < 2; tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
            assertEquals(0, dragon.getYRot());
            assertEquals(0.8, dragon.getDeltaMovement().length(), 0.001);
        }
        Obstacles.detect(dragon);
        navigate(2);
        assertTrue(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertTrue(Math.abs(dragon.getYRot()) > 0);
    }

    @Test
    void divingDetourStillBrakesForTheOriginalHoverPoint() {
        var goal = new FlightGoal(new Vec3(0, 64, 0), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        dragon.setDeltaMovement(0, -1.2, 0);
        for (int tick = 0; tick < 70 && flight.goal() != null; tick++) {
            flight.avoid(goal.destination(), new Vec3(0, 40, 0));
            flight.tick();
        }
        assertNull(flight.goal());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
        assertEquals(Vec3.ZERO, dragon.getDeltaMovement());
    }

    @Test
    void aLateDetourCannotPullHerOutOfABrakedArrival() {
        var goal = new FlightGoal(new Vec3(0, 100, -1), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        dragon.setDeltaMovement(0, 0, -0.16);
        for (int i = 0; i < 8; i++) {
            flight.avoid(goal.destination(), new Vec3(5, 120, -5));
            flight.tick();
        }
        assertNull(flight.goal());
        assertEquals(0, dragon.getDeltaMovement().length());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void safeStopAtTheEdgeOfTheArrivalBoxWinsOverALocalDetour() {
        terrain(new AABB(-3, 80, -26, 3, 140, -25));
        var goal = new FlightGoal(new Vec3(0, 100, -23.5), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        dragon.setDeltaMovement(0, 0, -0.8);
        flight.avoid(goal.destination(), new Vec3(16, 100, -25));
        for (int tick = 0; tick < 40; tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
            assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
            assertEquals(0, dragon.getYRot());
            assertEquals(0.8 - 0.02 * (tick + 1), dragon.getDeltaMovement().length(), 0.001);
        }
        assertNull(flight.goal());
        assertEquals(-15.6, dragon.getZ(), 0.001);
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void aProjectedStopInsideTheGoalIsNotSafeIfTheWingWouldClipTerrain() {
        var goal = new FlightGoal(new Vec3(0, 100, -20), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        dragon.setDeltaMovement(0, 0, -0.8);
        var path = new FlightPath(dragon);
        assertTrue(path.canBrakeInto(goal));
        terrain(new AABB(5, 102, -10, 6, 103, -9));
        assertFalse(path.canBrakeInto(goal));
    }

    @Test
    void noApproachingCorrectionBrakesWithoutCancellingTheSearch() {
        terrain(new AABB(-150, 0, -35, 150, 320, -34));
        var goal = new FlightGoal(new Vec3(0, 100, -48), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        dragon.setDeltaMovement(0, 0, -0.8);
        Obstacles.detect(dragon);
        navigate(1);
        assertTrue(flight.planner().searching());
        assertFalse(flight.routeBlocked(goal));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertEquals(-0.78, dragon.getDeltaMovement().z, 0.001);
    }

    @Test
    void aPillarBeyondThePlannedStopDoesNotDivertTheFinalApproach() {
        terrain(new AABB(-3, 80, -36, 3, 140, -35));
        var goal = new FlightGoal(new Vec3(0, 100, -20), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        dragon.setDeltaMovement(0, 0, -0.8);
        for (int tick = 0; tick < 65 && flight.goal() != null; tick++) {
            assertTrue(Obstacles.detect(dragon).isEmpty());
            navigate(tick);
            assertEquals(0, dragon.getYRot());
        }
        assertNull(flight.goal());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void anImminentImpactTakesPriorityOverAnAvailableDetour() {
        terrain(new AABB(-2, 0, -25, 2, 200, -23));
        flight.follow(new FlightGoal(new Vec3(0, 100, -100), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, -0.8);
        Obstacles.detect(dragon);
        navigate(1);
        assertEquals(0, dragon.getYRot());
        assertEquals(-0.78, dragon.getDeltaMovement().z, 0.0001);
        assertEquals(0, dragon.getDeltaMovement().x, 0.0001);
    }

    @Test
    void dangerousMomentumOverridesADifferentObstructionOnThePlannedRoute() {
        terrain(new AABB(-2, 0, -13, 2, 200, -12), new AABB(40, 0, -2, 41, 200, 2));
        flight.follow(new FlightGoal(new Vec3(100, 100, 0), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, -0.8);
        assertEquals(-13, Obstacles.detect(dragon).getFirst().getZ());
        navigate(1);
        assertEquals(-0.78, dragon.getDeltaMovement().z, 0.0001);
    }

    @Test
    void suddenObstacleCanStillCauseADamagingCrashAfterBraking() {
        terrain(new AABB(-5, 80, -11, 5, 140, -10));
        flight.follow(new FlightGoal(new Vec3(0, 100, -100), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, -0.8);
        for (int tick = 0; tick < 4; tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
        }
        assertEquals(-3, dragon.getZ(), 0.001);
        assertEquals(4.2, dragon.damage, 0.001);
        assertTrue(flight.isStunned());
        assertNull(flight.goal());
    }

    @Test
    void highSpeedCollisionPredictionExtendsBeyondThePlanningHorizon() {
        terrain(new AABB(-3, 80, -130, 3, 140, -129));
        flight.follow(new FlightGoal(new Vec3(0, 100, -300), Arrival.FLY_THROUGH, 48, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, -2.4);
        assertFalse(Obstacles.detect(dragon).isEmpty());
        navigate(1);
        assertEquals(-2.38, dragon.getDeltaMovement().z, 0.0001);
    }

    @Test
    void localSteeringAndBrakingLeaveTheSearchRunningUntilTheOwnerCancels() {
        terrain(new AABB(-3, 0, -43, 3, 200, -39), new AABB(-200, 0, -75, 200, 320, -70));
        var original = new FlightGoal(new Vec3(0, 100, -85), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        flight.follow(original);
        dragon.setDeltaMovement(0, 0, -0.8);
        Obstacles.detect(dragon);
        navigate(1);
        assertTrue(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertTrue(flight.planner().searching());
        flight.reportBlockedRoute();
        assertTrue(flight.planner().searching());
        flight.clearAvoidance();
        assertTrue(flight.planner().searching());
        flight.cancel(original);
        assertFalse(flight.planner().searching());
        assertFalse(flight.planner().hasRoute());
    }

    @Test
    void pendingSearchCarriesTheLastSafeVelocityUntilBrakingDistance() {
        AABB wall = new AABB(-400, 0, -35, 400, 320, -34);
        terrain(wall);
        var goal = new FlightGoal(new Vec3(0, 100, -70), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        Vec3 motion = new Vec3(0.1, 0.05, -0.8);
        dragon.setDeltaMovement(motion);
        boolean braked = false;
        for (int tick = 0; tick < 60; tick++) {
            Vec3 before = dragon.getDeltaMovement();
            boolean mustBrake = FlightClearance.obstructed(dragon, FlightStep.brakingPath(before));
            Obstacles.detect(dragon);
            navigate(tick);
            assertFalse(flight.routeBlocked(goal));
            assertTrue(dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION));
            assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
            if (!braked && !mustBrake) {
                assertEquals(motion, dragon.getDeltaMovement(), "Slowed in clear air on tick " + tick);
            } else {
                braked = true;
                assertTrue(dragon.getDeltaMovement().length() <= before.length());
            }
            assertPartsClear(wall);
        }
        assertTrue(braked);
        assertEquals(0, dragon.getDeltaMovement().z, 0.001);
        assertTrue(dragon.getDeltaMovement().length() < 0.02);
        assertFalse(flight.isStunned());
        assertTrue(dragon.getZ() < -24);
        terrain();
        Obstacles.detect(dragon);
        navigate(61);
        assertTrue(dragon.getDeltaMovement().length() > 0);
    }

    @Test
    void routesOutOfADeadEndBeforeReturningToTheOriginalGoal() {
        AABB[] cave = {
            new AABB(-100, 80, -120, 100, 98, 80), new AABB(-100, 110, -120, 100, 130, 80),
            new AABB(-16, 98, -26, 16, 110, -22), new AABB(-16, 98, -22, -12, 110, 12),
            new AABB(12, 98, -22, 16, 110, 12)
        };
        terrain(cave);
        var original = new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(original);
        boolean turnedAway = false;
        for (int i = 0; i < 600 && flight.goal() != null; i++) {
            Obstacles.detect(dragon);
            navigate(i);
            if (dragon.getBrain().hasMemoryValue(Obstacles.DETOUR)) {
                assertSame(original, flight.goal());
                turnedAway |= dragon.getZ() >= 19;
            }
            for (AABB rock : cave) {
                assertPartsClear(rock);
            }
        }
        assertTrue(turnedAway, "Never left the dead end: " + dragon.position());
        assertNull(flight.goal(), "Stuck at " + dragon.position() + " heading " + dragon.getYRot());
        assertTrue(original.touches(dragon.flight().arrivalBox()));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION));
    }

    @Test
    void blockedFlyToFinishesOnceTheGoalIsInsideTheArrivalBox() {
        AABB rock = new AABB(-1, 100, -61, 1, 103, -59);
        terrain(rock);
        var original = new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(original);
        for (int i = 0; i < 400 && flight.goal() != null; i++) {
            assertSame(original, flight.goal());
            Obstacles.detect(dragon);
            navigate(i);
            assertPartsClear(rock);
        }
        assertNull(flight.goal(), "Stuck at " + dragon.position());
        assertEquals(0, dragon.getDeltaMovement().length());
        assertTrue(original.touches(flight.arrivalBox()));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION));
    }

    @Test
    void fractionalOverlapAtTheEdgeOfTheBodyDoesNotForceAnotherTurn() {
        AABB rock = new AABB(-146, 67, -284, -145, 68, -283);
        terrain(rock);
        var goal = new FlightGoal(new Vec3(-145.81, 67.793, -282.872), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        dragon.setPos(-150.2, 70, -282.5);
        dragon.setYRot(90);
        dragon.setDeltaMovement(0.5, -0.3, 0);
        flight.follow(goal);
        for (int i = 0; i < 40 && flight.goal() != null; i++) {
            Obstacles.detect(dragon);
            navigate(i);
            assertPartsClear(rock);
            assertEquals(90, dragon.getYRot(), 0.01);
        }
        assertNull(flight.goal());
        assertTrue(goal.touches(flight.arrivalBox()));
        assertEquals(0, dragon.getDeltaMovement().length());
    }

    @Test
    void clearingTheDestinationDuringApproachRestoresTheExactGoal() {
        terrain(new AABB(-1, 100, -41, 1, 103, -39));
        var original = new FlightGoal(new Vec3(0, 100, -40), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(original);
        for (int tick = 0; tick < 200 && flight.goal() != null; tick++) {
            if (tick == 15) {
                terrain();
            }
            Obstacles.detect(dragon);
            navigate(tick);
        }
        assertNull(flight.goal());
        assertTrue(original.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void fliesAsFarAsPossibleInsideASealedTunnel() {
        terrain(new AABB(-30, 80, -40, 30, 130, -20), new AABB(-30, 80, 20, 30, 130, 40),
            new AABB(-30, 80, -20, -10, 130, 20), new AABB(10, 80, -20, 30, 130, 20),
            new AABB(-30, 80, -20, 30, 99, 20), new AABB(-30, 109, -20, 30, 130, 20));
        var original = new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(original);
        for (int i = 0; i < 100 && flight.goal() != null; i++) {
            Obstacles.detect(dragon);
            navigate(i);
            assertPartsClear(new AABB(-30, 80, -40, 30, 130, -20));
        }
        assertNull(flight.goal());
        assertEquals(-13, dragon.getZ(), 0.15);
        assertEquals(0, dragon.getDeltaMovement().length());
    }

    @Test
    void climbsOverAMountainInsteadOfRoutingToABuriedLookAheadPoint() {
        AABB ridge = new AABB(-160, 0, -140, 160, 130, -80);
        terrain(ridge);
        var goal = new FlightGoal(new Vec3(0, 100, -204), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        double peak = 100;
        for (int tick = 0; tick < 420 && flight.goal() != null; tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
            assertFalse(ridge.intersects(dragon.getBoundingBox()));
            assertFalse(flight.routeBlocked(goal), "Blocked at " + dragon.position());
            peak = Math.max(peak, dragon.getY());
        }
        assertTrue(peak > ridge.maxY);
        assertNull(flight.goal(), "Did not descend into the basin: " + dragon.position());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void descentRejectsTheRecordedCorrectionPastTheBasinButNotAFlyThroughPass() {
        Vec3 start = new Vec3(-268.184, 118.766, -323.603);
        Vec3 target = new Vec3(-285.692, 85.117, -322.312);
        Vec3 beyond = new Vec3(-305.403, 99.118, -320.859);
        dragon.setPos(start);
        FlightPath path = new FlightPath(dragon);
        assertTrue(beyond.distanceTo(target) < start.distanceTo(target));
        assertFalse(new LocalAvoidance(path, start, target, Arrival.FLY_TO).approaching(beyond));
        assertTrue(new LocalAvoidance(path, start, target, Arrival.FLY_THROUGH).approaching(beyond));
    }

    @Test
    void keepsHerTemporaryWaypointUntilSheReachesItOrTheWayIsBlocked() {
        AABB pillar = new AABB(-3, 0, -44, 3, 200, -40);
        terrain(pillar);
        flight.follow(new FlightGoal(new Vec3(0, 100, -150), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, -0.8);
        int tick = 0;
        while (!dragon.getBrain().hasMemoryValue(Obstacles.DETOUR) && tick < 40) {
            Obstacles.detect(dragon);
            navigate(tick++);
        }
        Vec3 chosen = dragon.getBrain().getMemory(Obstacles.DETOUR).orElseThrow();
        for (int i = 0; i < 10; i++) {
            Obstacles.detect(dragon);
            navigate(tick++);
            assertEquals(chosen, dragon.getBrain().getMemory(Obstacles.DETOUR).orElseThrow());
        }
        Vec3 middle = dragon.position().add(chosen).scale(0.5);
        terrain(pillar, AABB.ofSize(middle, 4, 30, 1));
        Obstacles.detect(dragon);
        navigate(tick);
        assertFalse(dragon.getBrain().getMemory(Obstacles.DETOUR).filter(chosen::equals).isPresent());
    }

    @Test
    void ducksBelowAnOverhangWhenBothSidesAreBlocked() {
        terrain(new AABB(-100, 100, -44, 100, 190, -40));
        Vec3 waypoint = firstCorrection();
        assertEquals(95, waypoint.y, 0.001);
        assertEquals(0, waypoint.x, 0.001);
    }

    @Test
    void passesEitherSideWhenTheVerticalRouteIsClosed() {
        terrain(new AABB(-100, 0, -44, 2, 200, -40));
        assertEquals(10, firstCorrection().x, 0.001);
        terrain(new AABB(-2, 0, -44, 100, 200, -40));
        assertEquals(-10, firstCorrection().x, 0.001);
    }

    private Vec3 firstCorrection() {
        dragon.setDeltaMovement(0, 0, -2);
        var goal = new FlightGoal(new Vec3(0, 100, -200), Arrival.FLY_TO, 40, 2, Clearance.COMMAND);
        flight.follow(goal);
        var obstacle = Obstacles.detect(dragon).getFirst();
        FlightPath path = new FlightPath(dragon);
        var avoidance = new LocalAvoidance(path, dragon.position(), goal.destination(), goal.arrival());
        Vec3 waypoint = avoidance.correction(obstacle);
        assertTrue(path.clear(dragon.position(), waypoint));
        return waypoint;
    }

    @Test
    void climbsOverAWallWithNoHorizontalRouteAndFliesThroughTheGoal() {
        AABB wall = new AABB(-150, 0, -44, 150, 106, -40);
        terrain(wall);
        var goal = new FlightGoal(new Vec3(0, 100, -85), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        boolean climbed = false;
        for (int i = 0; i < 350 && flight.goal() != null; i++) {
            Obstacles.detect(dragon);
            navigate(i);
            assertFalse(wall.intersects(dragon.getBoundingBox()));
            climbed |= dragon.getY() >= wall.maxY;
        }
        assertTrue(climbed, "Stuck below wall at " + dragon.position());
        assertNull(flight.goal(), "Missed the original waypoint at " + dragon.position());
        assertTrue(dragon.getDeltaMovement().length() > 0);
    }

    @Test
    void fliesAroundAPillarWithoutStoppingAtTheDetour() {
        AABB pillar = new AABB(-3, 0, -44, 3, 200, -40);
        terrain(pillar);
        var goal = new FlightGoal(new Vec3(0, 100, -85), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        dragon.setDeltaMovement(0, 0, -0.8);
        boolean steered = false;
        for (int i = 0; i < 350 && flight.goal() != null; i++) {
            Obstacles.detect(dragon);
            navigate(i);
            assertPartsClear(pillar);
            steered |= Math.abs(dragon.getX()) >= 9;
        }
        assertTrue(steered, "Stuck in front of pillar at " + dragon.position());
        assertNull(flight.goal(), "Stuck at " + dragon.position());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void chargeBrakesInsteadOfDetouringAndClearsTheReportWhenRockDisappears() {
        terrain(new AABB(-2, 90, -30, 2, 120, -28));
        var charge = new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 32, 2, Clearance.CHARGE);
        flight.follow(charge);
        dragon.setDeltaMovement(0, 0, -1);
        Obstacles.detect(dragon);
        navigate(1);
        assertTrue(flight.routeBlocked(charge));
        assertTrue(dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertTrue(dragon.getDeltaMovement().length() < 1);
        terrain();
        Obstacles.detect(dragon);
        navigate(2);
        assertFalse(flight.routeBlocked(charge));
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.OBSTRUCTION));
    }

    @Test
    void sealedPassageReportsFailureOnlyToItsOwnerAndLeavesNoDetour() {
        terrain(new AABB(-30, 80, -40, 30, 130, -20), new AABB(-30, 80, 20, 30, 130, 40),
            new AABB(-30, 80, -20, -10, 130, 20), new AABB(10, 80, -20, 30, 130, 20),
            new AABB(-30, 80, -20, 30, 99, 20), new AABB(-30, 109, -20, 30, 130, 20));
        var goal = new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL);
        flight.follow(goal);
        dragon.setDeltaMovement(0, 0, -0.5);
        Obstacles.detect(dragon);
        navigate(1);
        assertTrue(flight.routeBlocked(goal));
        assertSame(goal, flight.goal());
        assertFalse(dragon.getBrain().hasMemoryValue(Obstacles.DETOUR));
        assertTrue(dragon.getDeltaMovement().length() < 0.5);
        flight.follow(new FlightGoal(new Vec3(0, 100, 1), Arrival.FLY_TO, 16, 2, Clearance.NORMAL));
        assertFalse(flight.routeBlocked(goal));
    }

    @Test
    void sensorChecksMomentumEvenWhenTheDestinationIsClear() {
        terrain(new AABB(-1, 100, -11, 1, 104, -10));
        flight.follow(new FlightGoal(new Vec3(60, 100, 0), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL));
        dragon.setDeltaMovement(0, 0, -0.8);
        assertFalse(Obstacles.detect(dragon).isEmpty());
        dragon.setDeltaMovement(0.8, 0, 0);
        assertTrue(Obstacles.detect(dragon).isEmpty());
    }

    @Test
    void terrainInsideAnEmptyCornerDoesNotBlockOrBrakeFlight() {
        AABB corner = new AABB(7, 102, -9, 8, 103, -8);
        terrain(corner);
        Vec3 motion = new Vec3(0, 0, -0.8);
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.LOW));
        dragon.setDeltaMovement(motion);
        assertTrue(Obstacles.detect(dragon).isEmpty());
        FlightPath path = new FlightPath(dragon);
        assertFalse(path.mustBrake());
        assertTrue(path.clearAxis(dragon.position(), new Vec3(0, 0, -4)));
        assertTrue(path.exclusion(dragon.position().add(motion)).isEmpty());
        navigate(1);
        assertTrue(corner.intersects(dragon.getBoundingBox()));
        assertEquals(motion, dragon.getDeltaMovement());
        assertEquals(0, dragon.damage);
        assertFalse(flight.isStunned());
    }

    @Test
    void aBranchCanPassBeneathTheWingWithoutAnObstruction() {
        AABB branch = new AABB(5, 100, -9, 6, 101, -8);
        terrain(branch);
        FlightPath path = new FlightPath(dragon);
        Vec3 travel = new Vec3(0, 0, -10);
        assertTrue(dragon.getBoundingBox().move(travel).intersects(branch));
        assertTrue(path.clear(dragon.position(), dragon.position().add(travel)));
        assertTrue(path.exclusion(dragon.position().add(travel)).isEmpty());
        assertEquals(travel, path.collide(travel));
    }

    @Test
    void aPoseThatDipsIntoTheGroundCanRiseButNotSinkThroughIt() {
        terrain(new AABB(-50, 99, -50, 50, 100.5, 50), new AABB(-50, 90, -50, 50, 99, 50));
        FlightPath path = new FlightPath(dragon);
        assertEquals(0, path.collide(new Vec3(0, -0.4, 0)).y);
        assertEquals(0.4, path.collide(new Vec3(0, 0.4, 0)).y, 0.001);
    }

    @Test
    void backwingsStraightOutOfABankHerHeadIsStuckIn() {
        AABB bank = new AABB(-30, 80, -40, 30, 140, -6.5);
        terrain(bank);
        flight.follow(new FlightGoal(new Vec3(0, 100, 80), Arrival.FLY_TO, 16, 2, Clearance.COMMAND));
        assertTrue(flight.stuckOn().isPresent());
        for (int tick = 0; tick < 100 && (tick == 0 || flight.isBackwinging()); tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
            assertTrue(!flight.isBackwinging() || dragon.getYRot() == 0, "Turned while backing out");
        }
        assertFalse(flight.isBackwinging());
        assertTrue(dragon.getZ() > 1, "Still at " + dragon.position());
        assertPartsClear(bank);
        assertTrue(new FlightPath(dragon).hasRoomToTurn());
    }

    @Test
    void neverSetsOffTowardAWallInHerFaceWhenTheGoalIsBehindHer() {
        for (double gap : new double[] {0.3, 1, 3, 5, 7}) {
            for (double x : new double[] {0, 20, 50}) {
                setup();
                terrain(new AABB(-60, 60, -60, 60, 160, -7 - gap));
                var goal = new FlightGoal(new Vec3(x, 97, 50), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
                flight.follow(goal);
                for (int tick = 0; tick < 300 && flight.goal() != null; tick++) {
                    Obstacles.detect(dragon);
                    navigate(tick);
                    assertTrue(dragon.getZ() > 20 || dragon.getDeltaMovement().z > -1.0E-6,
                        "Flew at the wall, gap " + gap + ", goal x " + x + ", tick " + tick + ", at " + dragon.position());
                }
                assertNull(flight.goal(), "Stuck at " + dragon.position() + ", gap " + gap + ", goal x " + x);
                assertTrue(goal.touches(dragon.flight().arrivalBox()));
            }
        }
    }

    @Test
    void sensesAWallFourBlocksAheadAtAStandstillWithoutBrakingForIt() {
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        terrain(new AABB(-20, 60, -20, 20, 160, -10));
        FlightPath path = new FlightPath(dragon);
        assertTrue(path.evasionThreat().isPresent());
        assertFalse(path.mustBrake());
    }

    private FlightRoute search(Vec3 target) {
        var route = new FlightRoute(new FlightPath(dragon), dragon.position(), target, Arrival.FLY_TO);
        for (int tick = 0; tick < 1000 && route.searching(); tick++) {
            route.advance();
        }
        return route;
    }

    @Test
    void crossesAMountainInSubchunkSteps() {
        terrain(new AABB(-160, 0, -140, 160, 200, -80));
        var route = search(new Vec3(0, 100, -204));
        var bends = route.remainingWaypoints();
        assertTrue(bends.stream().anyMatch(point -> point.y > 200), "No way over: " + bends);
        for (Vec3 bend : bends) {
            assertEquals(0, bend.x % 16, 0.001);
            assertEquals(0, bend.z % 16, 0.001);
        }
    }

    @Test
    void onlyUsesFineStepsForATargetWithinThirtyTwoBlocks() {
        // The only opening sits between subchunk steps.
        terrain(new AABB(-2000, 0, -18, 1, 320, -16), new AABB(17, 0, -18, 2000, 320, -16));
        assertTrue(search(new Vec3(9, 100, -30)).remainingWaypoints().stream().anyMatch(point -> point.z < -18));
        assertTrue(search(new Vec3(9, 100, -80)).remainingWaypoints().stream().noneMatch(point -> point.z < -18));
    }

    @Test
    void aGoalJustBelowHerInATightSpotIsReachedInsteadOfBackingAway() {
        terrain(new AABB(-60, 60, -60, 60, 160, -7.1));
        flight.follow(new FlightGoal(new Vec3(0, 99.98, 0.7), Arrival.FLY_TO, 16, 2, Clearance.COMMAND));
        dragon.setDeltaMovement(0, 0, 0.02);
        for (int tick = 0; tick < 5 && flight.goal() != null; tick++) {
            Obstacles.detect(dragon);
            navigate(tick);
            assertFalse(flight.isBackwinging());
        }
        assertNull(flight.goal());
        assertEquals(Vec3.ZERO, dragon.getDeltaMovement());
    }

    @Test
    void aPassageNarrowerThanTheParentBoxIsUsableWhenBothWingsFit() {
        AABB left = new AABB(-20, 80, -70, -7, 140, -20);
        AABB right = new AABB(7, 80, -70, 20, 140, -20);
        terrain(left, right);
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        for (int tick = 0; tick < 100 && flight.goal() != null; tick++) {
            assertTrue(Obstacles.detect(dragon).isEmpty());
            navigate(tick);
            assertPartsClear(left);
            assertPartsClear(right);
        }
        assertNull(flight.goal());
        assertTrue(left.intersects(dragon.getBoundingBox()));
        assertTrue(right.intersects(dragon.getBoundingBox()));
        assertEquals(-0.8, dragon.getDeltaMovement().z, 0.001);
    }

    @Test
    void theSameBlockAtWingHeightCanBrakeAndStopTheDragon() {
        terrain(new AABB(5, 102, -9, 6, 103, -8));
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.LOW));
        dragon.setDeltaMovement(0, 0, -0.8);
        assertFalse(Obstacles.detect(dragon).isEmpty());
        assertTrue(new FlightPath(dragon).mustBrake());
        for (int tick = 0; tick < 12 && !flight.isStunned(); tick++) {
            flight.tick();
        }
        assertTrue(flight.isStunned());
        assertEquals(-6, dragon.getZ(), 0.001);
        assertTrue(dragon.damage > 0);
    }

    @Test
    void sweptFitCheckFindsThinBarriersButNotEmptyDiagonalCorners() {
        terrain(new AABB(-8, 100, -19, -6, 110, -18), new AABB(18, 100, 6, 19, 110, 8));
        assertFalse(FlightClearance.obstructed(dragon, new Vec3(15, 0, -15)));
        assertTrue(FlightClearance.obstructed(dragon, new Vec3(0, 0, -40)));
        assertTrue(FlightClearance.obstructed(dragon, new Vec3(40, 0, 0)));
    }

    @Test
    void backsOffAndPivotsWhenANewGoalIsBehindHerAtACliff() {
        terrain(new AABB(-50, 50, -30, 50, 160, -8.01));
        FlightGoal goal = new FlightGoal(new Vec3(0, 100, 35), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        flight.tick();
        assertTrue(dragon.getZ() > 0);
        assertTrue(Math.abs(dragon.getYRot()) > 0 && Math.abs(dragon.getYRot()) < 10);
        for (int i = 0; i < 160 && flight.goal() != null; i++) {
            flight.tick();
            assertTrue(dragon.getBoundingBox().minZ >= -8.01);
        }
        assertNull(flight.goal());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void pivotsWithoutReversingWhenThereIsNoRearClearance() {
        terrain(new AABB(-50, 50, -30, 50, 160, -9), new AABB(-50, 50, 8.5, 50, 160, 30));
        FlightGoal goal = new FlightGoal(new Vec3(35, 100, 0), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND);
        flight.follow(goal);
        for (int i = 0; i < 120 && flight.goal() != null; i++) {
            flight.tick();
            assertPartsClear(new AABB(-50, 50, -30, 50, 160, -9));
            assertPartsClear(new AABB(-50, 50, 8.5, 50, 160, 30));
        }
        assertNull(flight.goal());
        assertTrue(goal.touches(dragon.flight().arrivalBox()));
    }

    @Test
    void evenALowFlightCommandBrakesBeforeAnUndersizedOpening() {
        AABB left = new AABB(-20, 80, -40, -6, 140, -30);
        AABB right = new AABB(6, 80, -40, 20, 140, -30);
        terrain(left, right);
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.COMMAND));
        for (int i = 0; i < 120; i++) {
            flight.tick();
            assertPartsClear(left);
            assertPartsClear(right);
        }
        assertTrue(dragon.getZ() < -15);
        assertEquals(0, dragon.getDeltaMovement().length());
    }

    @Test
    void brakesBeforeACeilingTooLowForTheBodyEvenWithClearanceOverridden() {
        AABB ceiling = new AABB(-20, 103, -100, 20, 130, -30);
        terrain(new AABB(-20, 80, -100, 20, 100, 20), ceiling);
        flight.follow(new FlightGoal(new Vec3(0, 100, -60), Arrival.FLY_THROUGH, 16, 2, Clearance.LOW));
        for (int i = 0; i < 120; i++) {
            flight.tick();
            assertPartsClear(ceiling);
            assertTrue(dragon.getY() >= 100);
        }
    }
}
