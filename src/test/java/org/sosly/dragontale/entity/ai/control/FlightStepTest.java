package org.sosly.dragontale.entity.ai.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Clearance;
import org.sosly.dragontale.entity.animation.DragonStance;

class FlightStepTest {
    private static final FlightClearance OPEN_AIR = new FlightClearance(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Vec3.ZERO);

    @Test
    void fastPassCanCrossTheEntireHitboxBetweenTicks() {
        var through = new FlightGoal(Vec3.ZERO, Arrival.FLY_THROUGH, 120, 1, Clearance.NORMAL);
        var stop = new FlightGoal(Vec3.ZERO, Arrival.FLY_TO, 120, 1, Clearance.NORMAL);
        Vec3 velocity = new Vec3(0, 0, -6);
        AABB before = new AABB(-1, -1, 2, 1, 1, 4);
        AABB after = before.move(velocity);
        assertTrue(through.reached(before, after, velocity));
        assertTrue(through.reached(before.move(1, 1, 0), after.move(1, 1, 0), velocity));
        assertFalse(through.reached(before.move(1.01, 0, 0), after.move(1.01, 0, 0), velocity));
        assertFalse(through.reached(before, after.move(6, 0, 0), velocity.add(6, 0, 0)));
        AABB touching = before.move(0, 0, -2);
        assertFalse(stop.reached(before, touching, velocity));
        assertFalse(stop.reached(before, after, Vec3.ZERO));
        assertTrue(stop.reached(before, touching, Vec3.ZERO));
        var step = FlightStep.steer(new Vec3(0, 0, 3), velocity, 0, through, OPEN_AIR);
        assertEquals(velocity, step.velocity());
        assertEquals(DragonStance.FLY, step.stance());
    }

    @Test
    void cruiseTurnsAtSeventeenBlocksWithoutReducingTheBank() {
        var goal = new FlightGoal(new Vec3(100, 0, 0), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL);
        var step = FlightStep.steer(Vec3.ZERO, new Vec3(0, 0, -0.8), 0, goal, OPEN_AIR);
        assertEquals(17, step.velocity().horizontalDistance() / Math.toRadians(step.yaw()), 0.001);
        assertEquals(-0.3223, step.bank(), 0.001);
    }

    @Test
    void slowTurnsNeverPivotInsideEightBlocks() {
        for (double speed : new double[] {0.05, 0.2, 0.4, 0.5}) {
            var goal = new FlightGoal(new Vec3(-50, 0, 0), Arrival.FLY_THROUGH, speed * 20, 2, Clearance.NORMAL);
            var step = FlightStep.steer(Vec3.ZERO, new Vec3(0, 0, -speed), 0, goal, OPEN_AIR);
            assertEquals(8, step.velocity().horizontalDistance() / Math.toRadians(-step.yaw()), 0.001);
        }
    }

    @Test
    void fasterTurnsCarryMomentumAndBankIntoTheTurn() {
        var goal = new FlightGoal(new Vec3(50, 0, 0), Arrival.FLY_THROUGH, 40, 2, Clearance.NORMAL);
        var slow = FlightStep.steer(Vec3.ZERO, new Vec3(0, 0, -0.4), 0, goal, OPEN_AIR);
        var fast = FlightStep.steer(Vec3.ZERO, new Vec3(0, 0, -2), 0, goal, OPEN_AIR);
        assertTrue(fast.yaw() > 0 && fast.yaw() < slow.yaw());
        assertTrue(fast.velocity().z < -1.9);
        assertTrue(fast.bank() < 0);
        assertTrue(fast.velocity().x > 0);
    }

    @ParameterizedTest
    @EnumSource(Arrival.class)
    void circlesBackAfterAMissAndCompletesOnlyItsRequestedArrival(Arrival arrival) {
        for (double height : new double[] {-25, 0, 25}) {
            var goal = new FlightGoal(new Vec3(0, height, 12), arrival, 32, 2, Clearance.NORMAL);
            AABB box = new AABB(-8, 0, -8, 8, 8, 8);
            Vec3 position = Vec3.ZERO;
            Vec3 velocity = new Vec3(0, 0, -1.6);
            float yaw = 0;
            boolean arrived = false;
            boolean braked = false;
            for (int tick = 0; tick < 400; tick++) {
                FlightStep step = FlightStep.steer(position, velocity, yaw, goal, OPEN_AIR);
                braked |= step.stance() == DragonStance.BACKWING && step.velocity().length() < velocity.length();
                Vec3 from = position;
                velocity = step.velocity();
                yaw = step.yaw();
                position = from.add(velocity);
                if (goal.reached(box.move(from), box.move(position), velocity)) {
                    arrived = true;
                    break;
                }
            }
            assertTrue(arrived, "Missed " + goal + " at " + position);
            assertEquals(arrival == Arrival.FLY_TO, braked);
            assertEquals(arrival == Arrival.FLY_TO, velocity.length() == 0);
        }
    }

    @Test
    void flightClearsARidgeAndGraduallyReturnsToCourse() {
        var goal = new FlightGoal(new Vec3(0, 0, -120), Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL);
        Vec3 position = Vec3.ZERO;
        Vec3 velocity = new Vec3(0, 0, -0.8);
        for (int tick = 0; tick < 240 && position.z > -115; tick++) {
            double floor = position.z < -10 && position.z > -65 ? 9 : -5;
            var space = new FlightClearance(floor, Double.POSITIVE_INFINITY, Vec3.ZERO);
            FlightStep step = FlightStep.steer(position, velocity, 0, goal, space);
            assertTrue(Math.abs(step.velocity().y - velocity.y) < 0.04);
            velocity = step.velocity();
            position = position.add(velocity);
            if (position.z < -36 && position.z > -65) {
                assertTrue(position.y >= 8, "Clearance at " + position);
            }
        }
        assertTrue(position.z <= -115);
        assertEquals(0, position.y, 2);
    }

    @Test
    void verticalDiveBuildsFromCruiseToTerminalSpeedInSixSeconds() {
        Vec3 velocity = new Vec3(0, -0.8, 0);
        for (int tick = 1; tick <= 160; tick++) {
            velocity = straightFlight(velocity, -90);
            assertEquals(Math.min(64, 16 + tick * 0.4), velocity.length() * 20, 0.001);
        }
        assertEquals(256, FlightStep.brakingPath(velocity).length(), 0.001);
        assertEquals(3.18, FlightStep.brake(velocity, 0).velocity().length(), 0.001);
    }

    @Test
    void diveAccelerationAndSustainedClimbSpeedFollowTheSineOfTheAngle() {
        Vec3 dive = new Vec3(0, -0.4, -Math.sqrt(0.48));
        Vec3 climb = new Vec3(0, 0.4, -Math.sqrt(0.48));
        Vec3 vertical = new Vec3(0, 0.8, 0);
        for (int tick = 1; tick <= 100; tick++) {
            dive = straightFlight(dive, -30);
            climb = straightFlight(climb, 30);
            vertical = straightFlight(vertical, 90);
            assertEquals(16 + tick * 0.2, dive.length() * 20, 0.001);
            assertTrue(vertical.y >= 0.4 - 1.0E-6);
        }
        assertEquals(12, climb.length() * 20, 0.001);
        assertEquals(8, vertical.y * 20, 0.001);
    }

    @Test
    void diveMomentumSurvivesPulloutAndBleedsFasterOnAClimb() {
        Vec3 motion = new Vec3(0, -1.2, -1.6);
        for (int tick = 0; tick < 60; tick++) {
            motion = straightFlight(motion, 0);
        }
        assertEquals(0, motion.y, 0.001);
        assertTrue(motion.horizontalDistance() > 0.8);
        Vec3 climbing = motion;
        for (int tick = 0; tick < 40; tick++) {
            climbing = straightFlight(climbing, 60);
            motion = straightFlight(motion, 0);
        }
        assertTrue(climbing.y > 0);
        assertTrue(climbing.length() < motion.length());
        assertTrue(motion.length() < 2);
        for (int tick = 0; tick < 400; tick++) {
            motion = straightFlight(motion, 0);
        }
        assertEquals(16, motion.length() * 20, 0.001);
    }

    private Vec3 straightFlight(Vec3 velocity, double pitch) {
        double angle = Math.toRadians(pitch);
        Vec3 point = new Vec3(0, Math.sin(angle), -Math.cos(angle)).scale(1000);
        var goal = new FlightGoal(point, Arrival.FLY_THROUGH, 16, 2, Clearance.NORMAL);
        return FlightStep.steer(Vec3.ZERO, velocity, 0, goal, OPEN_AIR).velocity();
    }

    @Test
    void pilotSpeedOverridesRemainAvailableOutsideTheNaturalFlightEnvelope() {
        var fast = new FlightGoal(new Vec3(0, -500, 0), Arrival.FLY_THROUGH, 80, 2, Clearance.COMMAND);
        var slow = new FlightGoal(new Vec3(0, 500, 0), Arrival.FLY_THROUGH, 4, 2, Clearance.COMMAND);
        assertEquals(-4, FlightStep.steer(Vec3.ZERO, new Vec3(0, -4, 0), 0, fast, OPEN_AIR).velocity().y, 0.001);
        assertEquals(0.2, FlightStep.steer(Vec3.ZERO, new Vec3(0, 0.2, 0), 0, slow, OPEN_AIR).velocity().y, 0.001);
    }

    @Test
    void steepFlyToBrakesIntoAHoverInsteadOfAcceleratingThroughThePoint() {
        var goal = new FlightGoal(new Vec3(0, -300, 0), Arrival.FLY_TO, 16, 2, Clearance.COMMAND);
        Vec3 position = Vec3.ZERO;
        Vec3 velocity = new Vec3(0, -0.8, 0);
        boolean braking = false;
        for (int i = 0; i < 300; i++) {
            FlightStep step = FlightStep.steer(position, velocity, 0, goal, OPEN_AIR);
            braking |= step.stance() == DragonStance.BACKWING;
            if (braking) {
                assertTrue(step.velocity().length() <= velocity.length());
            }
            velocity = step.velocity();
            position = position.add(velocity);
            if (velocity.lengthSqr() == 0) {
                break;
            }
        }
        assertTrue(braking);
        assertEquals(0, velocity.length());
        assertTrue(goal.contains(position));
    }

    @Test
    void predictedStopMatchesDiscreteBrakingIncludingPartialLastTicks() {
        for (Vec3 initial : new Vec3[] {Vec3.ZERO, new Vec3(0, 0, -0.01), new Vec3(0.37, -0.83, 0.14), new Vec3(0, -3.2, 0)}) {
            Vec3 velocity = initial;
            Vec3 displacement = Vec3.ZERO;
            for (int tick = 0; tick < 161 && velocity.lengthSqr() > 0; tick++) {
                velocity = FlightStep.brake(velocity, 0).velocity();
                displacement = displacement.add(velocity);
            }
            assertEquals(0, FlightStep.stoppingDisplacement(initial).distanceTo(displacement), 1.0E-8);
        }
    }

    @Test
    void cruiseBrakesAtEightBlocksPerSecondSquaredForFortyTicks() {
        Vec3 velocity = new Vec3(0, 0, -0.8);
        assertEquals(16, FlightStep.brakingPath(velocity).length(), 0.001);
        assertEquals(64, FlightStep.brakingPath(velocity.scale(2)).length(), 0.001);
        assertEquals(144, FlightStep.brakingPath(velocity.scale(3)).length(), 0.001);
        for (int tick = 1; tick <= 40; tick++) {
            velocity = FlightStep.brake(velocity, 0).velocity();
            assertEquals(0.8 - tick * 0.02, velocity.length(), 0.0001);
        }
        assertEquals(Vec3.ZERO, velocity);
    }

    @Test
    void kineticDamageUsesOnlyHorizontalSpeedLostAfterBraking() {
        Vec3 velocity = new Vec3(0.6, 0, -0.8);
        assertEquals(1, FlightControl.kineticDamage(velocity, new Vec3(0.6, 0, 0)), 0.001);
        assertEquals(0, FlightControl.kineticDamage(new Vec3(0.3, -3, 0), Vec3.ZERO));
        var brake = FlightStep.brake(velocity, 0);
        assertEquals(DragonStance.BACKWING, brake.stance());
        assertEquals(6.8, FlightControl.kineticDamage(brake.velocity(), Vec3.ZERO), 0.001);
    }
}
