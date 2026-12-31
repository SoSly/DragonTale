package org.sosly.dragontale.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;

public final class DragonPart extends MultipartPart {
    private final DragonHitbox hitbox;

    DragonPart(BaseDragon dragon, DragonHitbox hitbox) {
        super(dragon);
        this.hitbox = hitbox;
        refreshDimensions();
    }

    void updatePosition() {
        setOldPosAndRot();
        setPos(getParent().position().add(hitbox.offset(getParent().animation())));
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
