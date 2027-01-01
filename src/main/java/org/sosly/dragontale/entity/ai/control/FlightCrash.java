package org.sosly.dragontale.entity.ai.control;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.animation.DragonStance;

final class FlightCrash {
    private static final int STUN_TICKS = 60;
    private static final double RECOVERY_LIFT = 0.16;
    private final BaseDragon dragon;
    private int stunned;
    private boolean recovering;

    FlightCrash(BaseDragon dragon) {
        this.dragon = dragon;
    }

    boolean isStunned() {
        return stunned > 0;
    }

    boolean isRecovering() {
        return recovering;
    }

    boolean impact(Vec3 incoming) {
        float damage = kineticDamage(incoming, dragon.getDeltaMovement());
        return damage > 0 && dragon.hurt(dragon.damageSources().flyIntoWall(), damage);
    }

    void stun() {
        recovering = false;
        stunned = STUN_TICKS;
        dragon.setFlightPose(dragon.onGround() ? DragonStance.STAND : DragonStance.GLIDE, 0);
        dragon.resetFallDistance();
    }

    void tickStun() {
        if (stunned > 0 && --stunned == 0) {
            recovering = !dragon.onGround();
            dragon.setFlightPose(recovering ? DragonStance.FLY : DragonStance.STAND, 0);
        }
    }

    FlightStep recover() {
        Vec3 velocity = dragon.getDeltaMovement();
        recovering = velocity.y < -RECOVERY_LIFT;
        Vec3 lift = new Vec3(velocity.x, Math.min(0, velocity.y + RECOVERY_LIFT), velocity.z);
        return new FlightStep(lift, dragon.getYRot(), 0, DragonStance.FLY);
    }

    void land() {
        if (recovering) {
            recovering = false;
            dragon.setFlightPose(DragonStance.STAND, 0);
        }
    }

    static float kineticDamage(Vec3 incoming, Vec3 remaining) {
        double lost = incoming.horizontalDistance() - remaining.horizontalDistance();
        return (float) Math.max(0, lost * 10 - 3);
    }

    void save(CompoundTag tag) {
        tag.putInt("StunTicks", stunned);
        tag.putBoolean("ArrestingFall", recovering);
    }

    void load(CompoundTag tag) {
        stunned = Mth.clamp(tag.getInt("StunTicks"), 0, STUN_TICKS);
        recovering = tag.getBoolean("ArrestingFall");
    }
}
