package org.sosly.dragontale.entity;

import com.mojang.serialization.Dynamic;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.sosly.dragontale.DragonTale;

public abstract class BaseDragon extends Mob {
    private static final ResourceLocation CHERRY_BLOSSOM = ResourceLocation.fromNamespaceAndPath(
        DragonTale.MOD_ID, "textures/entity/dragon/cherry_blossom.png");
    private static final EntityDataAccessor<Float> PERCH = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEAD = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> JAW = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private final DragonAnimation animation = new DragonAnimation();
    private final DragonPart[] parts = Arrays.stream(DragonHitbox.values())
        .map(hitbox -> new DragonPart(this, hitbox)).toArray(DragonPart[]::new);

    protected BaseDragon(EntityType<? extends BaseDragon> type, Level level) {
        super(type, level);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        setPersistenceRequired();
        noCulling = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 200);
    }

    @Override
    protected Brain.Provider<BaseDragon> brainProvider() {
        return Brain.provider(List.of(), List.of());
    }

    @Override
    protected Brain<BaseDragon> makeBrain(Dynamic<?> dynamic) {
        Brain<BaseDragon> brain = brainProvider().makeBrain(dynamic);
        registerBrainGoals(brain);
        return brain;
    }

    protected void registerBrainGoals(Brain<BaseDragon> brain) {}

    @Override
    @SuppressWarnings("unchecked")
    public Brain<BaseDragon> getBrain() {
        return (Brain<BaseDragon>) super.getBrain();
    }

    @Override
    protected void customServerAiStep() {
        getBrain().tick((ServerLevel) level(), this);
        super.customServerAiStep();
    }

    public final boolean mayChangeBlocks() {
        return level() instanceof ServerLevel server && server.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    public final boolean destroyBlock(BlockPos pos) {
        return mayChangeBlocks() && level().destroyBlock(pos, false, this);
    }

    public final boolean setBlock(BlockPos pos, BlockState state) {
        return mayChangeBlocks() && level().setBlockAndUpdate(pos, state);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public final boolean isMultipartEntity() {
        return true;
    }

    public final DragonPart[] getParts() {
        return parts;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) {
            parts[i].setId(id + i + 1);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PERCH, 0F).define(HEAD, 0F).define(JAW, 0F);
    }

    public ResourceLocation getSkin() {
        return CHERRY_BLOSSOM;
    }

    public DragonAnimation animation() {
        return animation;
    }

    public void setPerchProgress(float progress) {
        entityData.set(PERCH, Mth.clamp(progress, 0F, 1F));
    }

    public void setHeadPose(float pitchRadians, float jawRadians) {
        entityData.set(HEAD, pitchRadians);
        entityData.set(JAW, jawRadians);
    }

    @Override
    public void tick() {
        super.tick();
        if (isDeadOrDying()) {
            animation.freeze();
            return;
        }
        animation.tick(getYRot(), getY(), getDeltaMovement(), entityData.get(PERCH), entityData.get(HEAD), entityData.get(JAW));
        if (isNoAi()) {
            animation.holdWings();
        }
        for (DragonPart part : parts) {
            part.updatePosition();
        }
    }
}
