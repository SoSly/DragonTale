package org.sosly.dragontale.entity;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Dynamic;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.sosly.dragontale.DragonTale;
import org.sosly.dragontale.entity.ai.behavior.AvoidObstacles;
import org.sosly.dragontale.entity.ai.behavior.DragonBehavior;
import org.sosly.dragontale.entity.ai.behavior.Fly;
import org.sosly.dragontale.entity.ai.control.FlightControl;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.sosly.dragontale.entity.animation.DragonAnimation;
import org.sosly.dragontale.entity.animation.DragonStance;

public abstract class BaseDragon extends Mob {
    public static final double DEFAULT_CRUISE_SPEED = 16;
    private static final ResourceLocation CHERRY_BLOSSOM = ResourceLocation.fromNamespaceAndPath(
        DragonTale.MOD_ID, "textures/entity/dragon/cherry_blossom.png");
    private static final EntityDataAccessor<Integer> STANCE = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> STANCE_START = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> PERCH = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEAD = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> JAW = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> HOLDING_POSE = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> BANK = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> IN_FLIGHT = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> FLIGHT_ANGLE = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LEVEL_WINGS = SynchedEntityData.defineId(BaseDragon.class, EntityDataSerializers.BOOLEAN);
    private final FlightControl flight = new FlightControl(this);
    private Fly fly;
    private AvoidObstacles avoidance;
    private boolean frozen;
    private boolean holdingStill;
    private DragonPose commandedPose;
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
        return Brain.provider(List.of(), List.of(Obstacles.TYPE));
    }

    @Override
    protected Brain<BaseDragon> makeBrain(Dynamic<?> dynamic) {
        Brain<BaseDragon> brain = brainProvider().makeBrain(dynamic);
        fly = new Fly();
        avoidance = new AvoidObstacles();
        brain.addActivity(Activity.CORE, 0, ImmutableList.of(fly, avoidance));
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
        if (!frozen) {
            getBrain().tick((ServerLevel) level(), this);
        }
        super.customServerAiStep();
    }

    public final FlightControl flight() {
        return flight;
    }

    public double cruisingSpeed() {
        return DEFAULT_CRUISE_SPEED;
    }

    public final boolean isFrozen() {
        return frozen;
    }

    public final boolean freeze() {
        if (frozen || !isAlive() || !(level() instanceof ServerLevel server)) {
            return false;
        }
        getBrain().stopAll(server, this);
        clearCommandedPose();
        frozen = true;
        holdStill();
        return true;
    }

    public final boolean unfreeze() {
        if (!frozen) {
            return false;
        }
        frozen = false;
        resumeMotion();
        return true;
    }

    public final boolean isHoldingPose() {
        return entityData.get(HOLDING_POSE);
    }

    public final Optional<DragonPose> commandedPose() {
        return Optional.ofNullable(commandedPose);
    }

    public final void setStance(DragonStance stance) {
        entityData.set(STANCE, stance == null ? -1 : stance.ordinal());
        entityData.set(STANCE_START, level().getGameTime());
        entityData.set(BANK, 0F);
        entityData.set(IN_FLIGHT, false);
    }

    public final void setFlightPose(DragonStance stance, float bank) {
        float roll = Mth.approach(entityData.get(BANK), bank, 0.08F);
        if (DragonStance.byId(entityData.get(STANCE)) != stance) {
            setStance(stance);
        }
        entityData.set(BANK, roll);
        entityData.set(IN_FLIGHT, stance != DragonStance.STAND);
    }

    private boolean fitsFlightPose() {
        for (DragonHitbox part : DragonHitbox.values()) {
            Vec3 bottom = position().add(part.offset(animation));
            AABB bounds = part.dimensions().makeBoundingBox(bottom);
            if (level().getBlockCollisions(this, bounds).iterator().hasNext()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        flight.save(tag);
        fly.save(this, tag);
        if (commandedPose instanceof DragonStance stance) {
            tag.putString("DragonStance", stance.commandName());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        flight.load(tag);
        if (level() instanceof ServerLevel) {
            fly.load(this, tag);
        }
        String name = tag.getString("DragonStance");
        for (DragonStance stance : DragonStance.values()) {
            if (stance.commandName().equals(name)) {
                commandPose(stance);
                return;
            }
        }
    }

    public final void commandPose(DragonPose pose) {
        stopConflictingBehaviors(running -> running instanceof DragonBehavior<?> behavior && behavior.conflictsWith(pose));
        clearCommandedPose();
        commandedPose = pose;
        if (pose instanceof DragonStance && !flight.isStunned()) {
            setDeltaMovement(Vec3.ZERO);
        }
        pose.apply(this);
        entityData.set(HOLDING_POSE, false);
    }

    public final void clearCommandedPose() {
        if (commandedPose != null) {
            commandedPose.release(this);
            commandedPose = null;
        }
    }

    @SuppressWarnings("deprecation")
    public final void stopConflictingBehaviors(Predicate<BehaviorControl<? super BaseDragon>> conflicts) {
        ServerLevel server = (ServerLevel) level();
        for (var running : getBrain().getRunningBehaviors()) {
            if (conflicts.test(running)) {
                running.doStop(server, this, server.getGameTime());
            }
        }
    }

    private void holdStill() {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setJumping(false);
        xxa = 0;
        yya = 0;
        zza = 0;
        holdingStill = true;
        entityData.set(HOLDING_POSE, commandedPose == null);
    }

    private void resumeMotion() {
        holdingStill = false;
        entityData.set(HOLDING_POSE, false);
    }

    @Override
    public boolean isEffectiveAi() {
        return !holdingStill && super.isEffectiveAi();
    }

    @Override
    protected boolean isImmobile() {
        return flight.isStunned() || super.isImmobile();
    }

    @Override
    public void travel(Vec3 movement) {
        if (holdingStill) {
            return;
        }
        if (flight.isStunned()) {
            super.travel(Vec3.ZERO);
            if (onGround()) {
                setFlightPose(DragonStance.STAND, 0);
            }
            return;
        }
        if (commandedPose == DragonStance.HOVER) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (isEffectiveAi() && !(commandedPose instanceof DragonStance) && flight.isFlying()) {
            avoidance.beforeFlight((ServerLevel) level(), this);
            flight.tick();
            return;
        }
        super.travel(movement);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (!flight.isStunned()) {
            return super.causeFallDamage(distance, multiplier, source);
        }
        // Hitting the wall started her hurt cooldown, which would absorb the damage from landing moments later.
        // Clear it while the fall damage is applied, then restore whichever cooldown is longer.
        int cooldown = invulnerableTime;
        invulnerableTime = 0;
        boolean damaged = super.causeFallDamage(distance, multiplier, source);
        invulnerableTime = Math.max(cooldown, invulnerableTime);
        return damaged;
    }

    @Override
    public void aiStep() {
        if (!holdingStill) {
            flight.tickStun();
        }
        if (frozen && !isDeadOrDying() && !flight.isStunned() && !flight.isRecovering()) {
            tickCommandedBehaviors((ServerLevel) level());
        }
        super.aiStep();
    }

    @SuppressWarnings("deprecation")
    private void tickCommandedBehaviors(ServerLevel server) {
        // Freeze stopped every behavior. Only explicit starts can run without Brain.tick().
        boolean executing = false;
        for (var behavior : getBrain().getRunningBehaviors()) {
            behavior.tickOrStop(server, this, server.getGameTime());
            executing |= behavior.getStatus() == Behavior.Status.RUNNING;
        }
        if (!executing) {
            holdStill();
            return;
        }
        resumeMotion();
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
    protected void checkInsideBlocks() {
        if (!flight.isFlying() && !flight.isStunned()) {
            super.checkInsideBlocks();
            return;
        }
        var visited = new LongOpenHashSet();
        for (DragonPart part : parts) {
            AABB box = part.relativeBounds().move(position()).deflate(1.0E-7);
            BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
            BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
            for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                if (!isAlive()) {
                    return;
                }
                if (visited.add(pos.asLong())) {
                    touchBlock(pos);
                }
            }
        }
    }

    private void touchBlock(BlockPos pos) {
        int chunkX = SectionPos.blockToSectionCoord(pos.getX());
        int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
        if (!level().getChunkSource().hasChunk(chunkX, chunkZ)) {
            return;
        }
        BlockState state = level().getBlockState(pos);
        state.entityInside(level(), pos, this);
        onInsideBlock(state);
    }

    @Override
    public boolean isInWall() {
        if (noPhysics) {
            return false;
        }
        AABB head = parts[DragonHitbox.HEAD.ordinal()].relativeBounds().move(position());
        return level().collidesWithSuffocatingBlock(this, head.deflate(1.0E-6));
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
        // Defer contact until this tick's pose has positioned the parts.
    }

    private void pushFromParts() {
        AABB bounds = parts[0].getBoundingBox();
        for (int i = 1; i < parts.length; i++) {
            bounds = bounds.minmax(parts[i].getBoundingBox());
        }
        for (Entity entity : level().getEntities(this, bounds, EntitySelector.pushableBy(this))) {
            for (DragonPart part : parts) {
                if (part.getBoundingBox().intersects(entity.getBoundingBox())) {
                    entity.push(part);
                    break;
                }
            }
        }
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
        builder.define(STANCE, -1).define(STANCE_START, 0L).define(BANK, 0F);
        builder.define(IN_FLIGHT, false).define(FLIGHT_ANGLE, 0F).define(LEVEL_WINGS, false);
        builder.define(PERCH, 0F).define(HEAD, 0F).define(JAW, 0F).define(HOLDING_POSE, false);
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
        tickAnimation();
        for (DragonPart part : parts) {
            part.updatePosition();
        }
        pushFromParts();
    }

    private void tickAnimation() {
        if (isHoldingPose()) {
            animation.holdPose(getYRot(), getY(), entityData.get(PERCH), entityData.get(HEAD), entityData.get(JAW));
            return;
        }

        animation.tick(getYRot(), getY(), getDeltaMovement(), entityData.get(PERCH), entityData.get(HEAD), entityData.get(JAW));
        animation.tickBank(entityData.get(BANK));
        DragonStance stance = DragonStance.byId(entityData.get(STANCE));
        long elapsed = level().getGameTime() - entityData.get(STANCE_START);
        if (entityData.get(IN_FLIGHT)) {
            tickFlightAnimation(stance, elapsed);
        } else {
            animation.tickStance(stance, elapsed);
        }
        if (isNoAi()) {
            animation.holdWings();
        }
    }

    private void tickFlightAnimation(DragonStance stance, long elapsed) {
        if (!level().isClientSide) {
            Vec3 motion = getDeltaMovement();
            entityData.set(FLIGHT_ANGLE, (float) Math.atan2(motion.y, motion.horizontalDistance()));
        }
        animation.tickFlight(stance, elapsed, level().getGameTime() + getId(), entityData.get(FLIGHT_ANGLE));
        if (!level().isClientSide) {
            entityData.set(LEVEL_WINGS, !fitsFlightPose());
        }
        if (entityData.get(LEVEL_WINGS)) {
            animation.levelWings(elapsed);
        }
    }
}
