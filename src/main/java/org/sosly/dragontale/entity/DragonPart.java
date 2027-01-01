package org.sosly.dragontale.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class DragonPart extends MultipartPart {
    private final DragonHitbox hitbox;
    private AABB relativeBounds;

    DragonPart(BaseDragon dragon, DragonHitbox hitbox) {
        super(dragon);
        this.hitbox = hitbox;
        refreshDimensions();
    }

    void updatePosition() {
        setOldPosAndRot();
        Vec3 offset = hitbox.offset(getParent().animation());
        relativeBounds = hitbox.dimensions().makeBoundingBox(offset);
        setPos(getParent().position().add(offset));
    }

    /** Rebase the last pose after movement or teleport, before the next animation tick. */
    public AABB relativeBounds() {
        if (relativeBounds == null) {
            Vec3 offset = hitbox.offset(getParent().animation()).yRot(-getParent().getYRot() * Mth.DEG_TO_RAD);
            relativeBounds = hitbox.dimensions().makeBoundingBox(offset);
        }
        return relativeBounds;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return hitbox.dimensions();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float damage = hitbox.damage(amount);
        return damage >= 0.01F && !isInvulnerableTo(source) && getParent().hurt(source, damage);
    }

    @Override
    public boolean isPickable() {
        return getParent().isAlive();
    }

    @Override
    public boolean is(Entity other) {
        return this == other || getParent() == other;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
