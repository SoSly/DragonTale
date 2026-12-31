package org.sosly.dragontale.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.animation.DragonAnimation;
import org.sosly.dragontale.entity.animation.DragonStance;

class DragonHitboxTest {
    @Test
    void onlyHeadReceivesUnmodifiedDamage() {
        assertEquals(8F, DragonHitbox.HEAD.damage(8F));
        assertEquals(0.5F, DragonHitbox.HEAD.damage(0.5F));
        for (DragonHitbox part : DragonHitbox.values()) {
            if (part != DragonHitbox.HEAD) {
                assertEquals(3F, part.damage(8F), part.name());
                assertEquals(0.625F, part.damage(0.5F), part.name());
            }
        }
    }

    @Test
    void bankingLowersTheInsideWingAndKeepsTheTorsoOnItsPivot() {
        DragonAnimation animation = new DragonAnimation();
        animation.tick(0, 100, Vec3.ZERO, 0, 0, 0);
        animation.tickStance(DragonStance.FLY, 3);
        Vec3 body = DragonHitbox.BODY.offset(animation);
        double wing = DragonHitbox.LEFT_WING.offset(animation).y;
        animation.tickBank(-0.5F);
        assertEquals(-0.25F, animation.bank(0.5F));
        assertEquals(body, DragonHitbox.BODY.offset(animation));
        assertTrue(DragonHitbox.LEFT_WING.offset(animation).y < wing);
        assertTrue(DragonHitbox.RIGHT_WING.offset(animation).y > wing);
    }

    @Test
    void eightPartsFollowTheDragonAtVanillaOffsets() {
        DragonAnimation animation = new DragonAnimation();
        animation.tick(0, 100, Vec3.ZERO, 0, 0, 0);
        assertEquals(8, DragonHitbox.values().length);
        assertBox(animation, DragonHitbox.HEAD, 1, 1, 0, 0, -6.5);
        assertBox(animation, DragonHitbox.NECK, 3, 3, 0, 0, -5.5);
        assertBox(animation, DragonHitbox.BODY, 5, 3, 0, 0, -0.5);
        assertBox(animation, DragonHitbox.LEFT_WING, 4, 2, 4.5, 2, 0);
        assertBox(animation, DragonHitbox.RIGHT_WING, 4, 2, -4.5, 2, 0);
        assertBox(animation, DragonHitbox.TAIL_BASE, 2, 2, 0, 1.5, 3.5);
        assertBox(animation, DragonHitbox.TAIL_MIDDLE, 2, 2, 0, 1.5, 5.5);
        assertBox(animation, DragonHitbox.TAIL_TIP, 2, 2, 0, 1.5, 7.5);
        animation.tick(90, 100, Vec3.ZERO, 1, 0, 0);
        assertBox(animation, DragonHitbox.HEAD, 1, 1, 6.5, -1, 0);
    }

    private void assertBox(DragonAnimation animation, DragonHitbox part, float width, float height, double x, double y, double z) {
        assertEquals(width, part.dimensions().width());
        assertEquals(height, part.dimensions().height());
        assertEquals(0, part.offset(animation).distanceTo(new Vec3(x, y, z)), 0.001, part.name());
    }
}
