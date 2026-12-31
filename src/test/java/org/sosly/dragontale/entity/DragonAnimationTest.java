package org.sosly.dragontale.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.animation.DragonAnimation;
import org.sosly.dragontale.entity.animation.DragonStance;

class DragonAnimationTest {
    @Test
    void partialTicksSampleTheActivePoseWithoutChangingTheTickFrame() {
        var first = new DragonAnimation();
        var second = new DragonAnimation();
        for (DragonStance stance : DragonStance.values()) {
            first.tickStance(stance, 105);
            second.tickStance(stance, 32);
            assertEquals(stance.sample(104.25F), first.frame(0.25F));
            assertEquals(stance.sample(32), second.frame(1));
            assertEquals(stance.sample(105), first.frame(1));
        }
    }

    @Test
    void samplesFlightHistoryAcrossYawWrapAndBufferRollover() {
        DragonAnimation animation = new DragonAnimation();
        for (int i = 0; i < 40; i++) {
            animation.tick(179, i, Vec3.ZERO, 0, 0, 0);
        }
        animation.tick(-179, 40, Vec3.ZERO, 0, 0, 0);
        assertEquals(180, Math.abs(animation.yaw(0, 0.5F)), 0.001);
        assertEquals(39.5, animation.height(0, 0.5F));
        assertEquals(16, animation.height(24, 1));
        assertEquals(50, animation.pitch(1));
    }

    @Test
    void frozenPoseMovesWithTeleportWithoutAdvancingFlightHistory() {
        DragonAnimation animation = new DragonAnimation();
        for (int i = 0; i < 32; i++) {
            animation.tick(140 + i, 80 + i, Vec3.ZERO, 1, -0.4F, 0.5F);
        }
        float flap = animation.flap();
        float pitch = animation.pitch(1);
        Vec3 tail = DragonHitbox.TAIL_TIP.offset(animation);
        for (int i = 0; i < 100; i++) {
            animation.holdPose(-179, 200, 0, 0, 0);
        }
        assertEquals(flap, animation.flap());
        assertEquals(flap, animation.previousFlap());
        assertEquals(-0.4F, animation.headPitch());
        assertEquals(0.5F, animation.jawOpening());
        assertEquals(pitch, animation.pitch(1));
        assertEquals(200, animation.height(0, 1));
        assertEquals(0, tail.yRot((float) Math.toRadians(-10)).distanceTo(DragonHitbox.TAIL_TIP.offset(animation)), 0.002);
        animation.tick(-179, 200, Vec3.ZERO, 0, 0, 0);
        assertEquals(flap, animation.previousFlap());
        assertEquals(flap + 0.2F, animation.flap());
        assertEquals(200, animation.height(1, 1));
    }

    @Test
    void noAiHoldsTheVanillaWingPoseUntilResumed() {
        DragonAnimation animation = new DragonAnimation();
        animation.tick(0, 100, Vec3.ZERO, 0, 0, 0);
        animation.holdWings();
        assertEquals(0.5F, animation.previousFlap());
        assertEquals(0.5F, animation.flap());
        animation.tick(0, 100, Vec3.ZERO, 0, 0, 0);
        assertEquals(0.5F, animation.previousFlap());
        assertEquals(0.7F, animation.flap(), 0.0001F);
    }

    @Test
    void perchAndHeadPoseDoNotRequireFlightOrFightPhases() {
        DragonAnimation animation = new DragonAnimation();
        double[] origin = {0, 100, 0};
        double[] sample = {0, 98, 0};
        animation.tick(0, 100, Vec3.ZERO, 0, 0, 0);
        assertEquals(-2F, animation.neckOffset(4, origin, sample));
        animation.tick(0, 100, Vec3.ZERO, 0.5F, 0, 0);
        assertEquals(2F, animation.neckOffset(4, origin, origin));
        animation.tick(0, 100, Vec3.ZERO, 1, -0.4F, 0.5F);
        assertEquals(4F, animation.neckOffset(4, origin, sample));
        assertEquals(-0.4F, animation.headPitch());
        assertEquals(0.5F, animation.jawOpening());
        assertEquals(0.1F, animation.flap() - animation.previousFlap(), 0.0001);
        animation.freeze();
        assertEquals(animation.previousFlap(), animation.flap());
    }
}
