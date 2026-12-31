package org.sosly.dragontale.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class DragonFrameTest {
    @ParameterizedTest
    @EnumSource(value = DragonStance.class, names = {"STAND", "SIT", "SLEEP", "PERCH"})
    void allFourFeetStayPlantedThroughBreathsAndWingbeats(DragonStance stance) {
        var start = new DragonFrame(stance, 0);
        for (float tick = 0; tick < 125; tick += 0.5F) {
            var sample = new DragonFrame(stance, tick);
            for (boolean front : new boolean[] {true, false}) {
                Vector3f sole = sole(sample, front);
                assertEquals(0, sole.y, 0.001);
                assertEquals(0, sole.distance(sole(start, front)), 0.001);
            }
        }
    }

    private static Vector3f sole(DragonFrame frame, boolean front) {
        var leg = frame.leg(front);
        float upper = leg.upper() - frame.pitch();
        float lower = upper + leg.knee();
        float foot = lower + leg.ankle();
        assertEquals(0, foot, 0.001);
        var thigh = front ? new Vector3f(0, 20, -1) : new Vector3f(0, 32, -4);
        var shin = front ? new Vector3f(0, 23, 0) : new Vector3f(0, 31, 4);
        var offset = thigh.rotateX(upper).add(shin.rotateX(lower));
        var hip = front ? new Vector3f(0, 4, -22) : new Vector3f(0, 0, 18);
        return offset.add(hip.rotateX(-frame.pitch())).add(0, (front ? 4 : 6) - frame.height(), 0);
    }

    @Test
    void sleepingHeadRestsAtGroundLevelThroughoutDeepBreaths() {
        var stand = new DragonFrame(DragonStance.STAND, 0);
        assertFalse(stand.eyesClosed());
        assertTrue(new DragonFrame(DragonStance.STAND, 105).eyesClosed());
        assertFalse(new DragonFrame(DragonStance.STAND, 110).eyesClosed());
        for (int i = 0; i < 130; i++) {
            var sleep = new DragonFrame(DragonStance.SLEEP, i);
            var head = sleep.head();
            assertTrue(sleep.eyesClosed());
            assertTrue(Math.abs(head.x()) > 24);
            assertEquals(0.5, sleep.worldOffset(head.x(), head.y(), head.z()).y, 0.001);
            var tip = sleep.tail(DragonFrame.TAIL_SEGMENTS - 1);
            assertEquals(head.x() - 22 * Math.sin(head.yaw()), tip.x(), 1.5);
            assertEquals(head.z() - 22 * Math.cos(head.yaw()), tip.z(), 1.5);
            assertEquals(head.y() - 8, tip.y(), 0.01);
        }
    }

    @Test
    void seatedDragonKeepsForelegsStraightAndFlicksOnlyTheTailTip() {
        var sit = new DragonFrame(DragonStance.SIT, 0);
        var flick = new DragonFrame(DragonStance.SIT, 118);
        assertEquals(0, sit.leg(true).knee());
        assertEquals(sit.pitch(), sit.leg(true).upper());
        assertTrue(sit.worldOffset(0, 28, 56).y < 0.15);
        assertEquals(new DragonFrame(DragonStance.STAND, 0).wing(), sit.wing());
        assertFalse(sit.eyesClosed());
        assertTrue(new DragonFrame(DragonStance.SIT, 105).eyesClosed());
        assertNotEquals(sit.chestRise(), flick.chestRise());
        assertEquals(sit.tail(8), flick.tail(8));
        assertNotEquals(sit.tail(11).x(), flick.tail(11).x());
    }

    @Test
    void glideAdjustsTipsWithoutFlappingAndBackwingSweepsForward() {
        var glide = new DragonFrame(DragonStance.GLIDE, 0);
        var adjust = new DragonFrame(DragonStance.GLIDE, 12);
        assertEquals(glide.wing().roll(), adjust.wing().roll());
        assertNotEquals(glide.wing().tip(), adjust.wing().tip());
        var brake = new DragonFrame(DragonStance.BACKWING, 8);
        assertTrue(brake.wing().sweep() > new DragonFrame(DragonStance.BACKWING, 0).wing().sweep());
        assertEquals(brake.pitch(), brake.head().pitch());
        assertTrue(brake.pitch() > new DragonFrame(DragonStance.HOVER, 0).pitch());
    }

    @ParameterizedTest
    @EnumSource(value = DragonStance.class, names = {"HOVER", "FLY", "PERCH", "BACKWING"})
    void fullWingbeatsHaveDistinctUpAndDownStrokes(DragonStance stance) {
        float high = 0;
        float low = 0;
        for (int tick = 0; tick < 16; tick++) {
            var sample = new DragonFrame(stance, tick);
            high = Math.min(high, sample.wing().roll());
            low = Math.max(low, sample.wing().roll());
        }
        assertTrue(low - high > 1);
    }
}
