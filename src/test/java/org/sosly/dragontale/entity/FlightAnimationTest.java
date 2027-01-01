package org.sosly.dragontale.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.animation.DragonAnimation;
import org.sosly.dragontale.entity.animation.DragonFrame;
import org.sosly.dragontale.entity.animation.DragonStance;

class FlightAnimationTest {
    private final DragonAnimation animation = new DragonAnimation();
    private int time;

    private DragonFrame tick(float yaw, float degrees, DragonStance stance, int elapsed) {
        float angle = degrees * Mth.DEG_TO_RAD;
        Vec3 movement = new Vec3(0, Mth.sin(angle), -Mth.cos(angle));
        animation.tick(yaw, 100, movement, 0, 0, 0);
        animation.tickFlight(stance, elapsed, time++, angle);
        return animation.frame(1);
    }

    private DragonFrame fly(float degrees) {
        return tick(0, degrees, DragonStance.FLY, time);
    }

    @Test
    void climbingBeatsContinuouslyAndLevelFlightSpacesOutTheStrokes() {
        assertEquals(5, strokes(30));
        assertEquals(6, strokes(90));
        assertEquals(1, strokes(0));
        assertEquals(0, strokes(-5));
    }

    @Test
    void steeperClimbsUseStrongerDownstrokes() {
        float shallow = strongestStroke(10);
        float vertical = strongestStroke(90);
        assertTrue(vertical > shallow + 0.1F);
    }

    private float strongestStroke(float degrees) {
        float peak = 0;
        for (int i = 0; i < 60; i++) {
            peak = Math.max(peak, fly(degrees).wing().roll());
        }
        return peak;
    }

    private int strokes(float degrees) {
        int strokes = 0;
        boolean raised = false;
        for (int i = 0; i < 60; i++) {
            fly(degrees);
        }
        for (int i = 0; i < 60; i++) {
            boolean high = fly(degrees).wing().roll() < -0.65F;
            if (high && !raised) {
                strokes++;
            }
            raised = high;
        }
        return strokes;
    }

    @Test
    void descendingTiltsTheHeadDownAndTucksProgressivelyPastFortyFiveDegrees() {
        for (int i = 0; i < 20; i++) {
            fly(-30);
        }
        DragonFrame shallow = fly(-30);
        assertEquals(-30, shallow.pitch() * Mth.RAD_TO_DEG, 0.01);
        assertTrue(DragonHitbox.HEAD.offset(animation).y < DragonHitbox.BODY.offset(animation).y);
        assertTrue(DragonHitbox.TAIL_TIP.offset(animation).y > DragonHitbox.BODY.offset(animation).y);
        for (int i = 0; i < 30; i++) {
            assertEquals(shallow.wing().roll(), fly(-30).wing().roll());
        }
        for (int i = 0; i < 10; i++) {
            fly(-45);
        }
        assertEquals(shallow.wing().sweep(), fly(-45).wing().sweep());
        DragonFrame dive = fly(-70);
        assertTrue(dive.wing().sweep() < shallow.wing().sweep());
        for (int i = 0; i < 10; i++) {
            fly(-70);
        }
        assertTrue(fly(-70).wing().sweep() < dive.wing().sweep());
        for (int i = 0; i < 20; i++) {
            fly(20);
        }
        assertTrue(fly(20).pitch() > 0);
    }

    @Test
    void headLeadsThenBodyAndTailFollowAcrossYawWrap() {
        for (int i = 0; i < 32; i++) {
            tick(175, 0, DragonStance.FLY, i);
        }
        DragonFrame lead = tick(-179, -10, DragonStance.FLY, 32);
        assertEquals(175, animation.bodyYaw(1));
        assertTrue(lead.head().yaw() > 0);
        assertTrue(lead.head().pitch() > 0);
        assertEquals(0, lead.pitch());
        for (int i = 0; i < 6; i++) {
            tick(-170, -20, DragonStance.FLY, 33 + i);
        }
        assertEquals(-170, animation.bodyYaw(1));
        var frame = animation.frame(1);
        assertTrue(frame.pitch() < 0);
        assertTrue(frame.tail(10).yaw() < Mth.PI - 0.1F);
        assertTrue(frame.tail(10).pitch() > 0);
    }

    @Test
    void brakingBlendsFromTheLastRenderedPoseAndCanBeInterruptedWithoutSnapping() {
        for (int i = 0; i < 20; i++) {
            fly(-30);
        }
        DragonFrame start = animation.frame(1);
        DragonFrame braking = tick(0, -20, DragonStance.BACKWING, 1);
        assertEquals(start, animation.frame(0));
        assertTrue(braking.pitch() > start.pitch());
        assertTrue(braking.pitch() < 0);
        assertEquals((start.pitch() + braking.pitch()) / 2, animation.frame(0.5F).pitch(), 0.001);
        for (int i = 2; i <= 8; i++) {
            tick(0, -10, DragonStance.BACKWING, i);
        }
        DragonFrame sweep = animation.frame(1);
        assertEquals(DragonStance.BACKWING.sample(8), sweep);
        DragonFrame hover = tick(0, 0, DragonStance.HOVER, 1);
        assertEquals(sweep, animation.frame(0));
        assertNotEquals(DragonStance.HOVER.sample(1), hover);
        fly(10);
        assertEquals(hover, animation.frame(0));
        animation.freeze();
        assertEquals(animation.frame(1), animation.frame(0));
    }
}
