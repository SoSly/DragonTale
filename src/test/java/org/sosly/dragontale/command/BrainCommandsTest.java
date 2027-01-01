package org.sosly.dragontale.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.common.collect.ImmutableList;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonHitbox;
import org.sosly.dragontale.entity.DragonPose;
import org.sosly.dragontale.entity.ai.behavior.DragonBehavior;
import org.sosly.dragontale.entity.ai.behavior.TestAnimations;
import org.sosly.dragontale.entity.ai.control.FlightGoal.Arrival;
import org.sosly.dragontale.entity.ai.control.FlightPath;
import org.sosly.dragontale.entity.ai.sensing.DragonSensor;
import org.sosly.dragontale.entity.ai.sensing.Obstacles;
import org.sosly.dragontale.entity.animation.DragonStance;

class BrainCommandsTest {
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final ServerLevel level = serverLevel();
    private final FixtureDragon dragon = new FixtureDragon(level);
    private final CommandSource source = mock(CommandSource.class);
    private final CommandSourceStack operator = new CommandSourceStack(source, Vec3.ZERO, Vec2.ZERO, level, 2,
        "operator", Component.literal("operator"), null, dragon);
    private final Brain<BaseDragon> brain = dragon.getBrain();

    private final Move move = new Move();
    private final Hold hold = new Hold();
    private final Watch watch = new Watch();
    private final DragonPose raised = new HeadPose(-0.5F);
    private final DragonPose lowered = new HeadPose(0.5F);

    private record HeadPose(float pitch) implements DragonPose {
        @Override
        public void apply(BaseDragon dragon) {
            dragon.setHeadPose(pitch, 0);
        }

        @Override
        public void release(BaseDragon dragon) {
            dragon.setHeadPose(0, 0);
        }
    }

    private abstract static class Probe extends DragonBehavior<Boolean> {
        int ticks;
        int stops;
        boolean input;

        Probe() {
            super(Map.of(MemoryModuleType.NEAREST_BED, MemoryStatus.VALUE_PRESENT), 20);
        }

        @Override
        protected void start(ServerLevel level, BaseDragon dragon, long time, Optional<Boolean> input) {
            this.input = input.orElse(false);
            ticks = 0;
        }

        @Override
        protected boolean canStillUse(ServerLevel level, BaseDragon dragon, long time) {
            return ticks == 0;
        }

        @Override
        protected void tick(ServerLevel level, BaseDragon dragon, long time) {
            ticks++;
        }

        @Override
        protected void stop(ServerLevel level, BaseDragon dragon, long time) {
            stops++;
        }
    }

    private static final class Hold extends Probe {
        @Override
        public boolean conflictsWith(DragonPose pose) {
            return pose instanceof HeadPose;
        }

        @Override
        protected boolean conflictsWith(BehaviorControl<? super BaseDragon> other) {
            return other instanceof Move;
        }
    }

    private static final class Watch extends Probe {}

    private static final class Move extends Probe {
        @Override
        public boolean conflictsWith(DragonPose pose) {
            return pose instanceof HeadPose;
        }

        @Override
        protected boolean canStart(ServerLevel level, BaseDragon dragon) {
            return false;
        }
    }

    private static final class FixtureSensor extends DragonSensor {
        private static final SensorType<FixtureSensor> TYPE = new SensorType<>(FixtureSensor::new);
        private int scans;

        FixtureSensor() {
            super(1);
        }

        @Override
        public Set<MemoryModuleType<?>> requires() {
            return Set.of(MemoryModuleType.IS_PANICKING);
        }

        @Override
        public List<Integer> scan(ServerLevel level, BaseDragon dragon) {
            scans++;
            if (scans == 2) {
                dragon.getBrain().eraseMemory(MemoryModuleType.IS_PANICKING);
                return List.of();
            }
            dragon.getBrain().setMemory(MemoryModuleType.IS_PANICKING, true);
            return List.of(scans);
        }
    }

    private static final class FixtureDragon extends BaseDragon {
        @SuppressWarnings("unchecked")
        FixtureDragon(ServerLevel level) {
            super((EntityType<? extends BaseDragon>) (EntityType<?>) EntityType.ENDER_DRAGON, level);
        }

        @Override
        protected Brain.Provider<BaseDragon> brainProvider() {
            return Brain.provider(List.of(MemoryModuleType.LAST_SLEPT, MemoryModuleType.IS_PANICKING,
                MemoryModuleType.NEAREST_BED, MemoryModuleType.ATTACK_TARGET), List.of(FixtureSensor.TYPE, Obstacles.TYPE));
        }

        void tickBrain() {
            customServerAiStep();
        }

        void fly() {
            super.travel(Vec3.ZERO);
        }

        @Override
        public void travel(Vec3 movement) {}
    }

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        EntitySelectorOptions.bootStrap();
    }

    private static ServerLevel serverLevel() {
        var level = mock(ServerLevel.class);
        when(level.getRandom()).thenReturn(RandomSource.create(1));
        when(level.getScoreboard()).thenReturn(mock(ServerScoreboard.class));
        when(level.dimensionType()).thenReturn(mock(DimensionType.class));
        when(level.getBlockState(any())).thenReturn(Blocks.AIR.defaultBlockState());
        when(level.getFluidState(any())).thenReturn(Blocks.AIR.defaultBlockState().getFluidState());
        when(level.getProfiler()).thenReturn(InactiveProfiler.INSTANCE);
        when(level.getProfilerSupplier()).thenReturn(level::getProfiler);
        return level;
    }

    @BeforeEach
    void register() {
        when(source.acceptsSuccess()).thenReturn(true);
        brain.addActivity(Activity.IDLE, 0, ImmutableList.of(hold, move, watch));
        brain.useDefaultActivity();
        var commands = new BrainCommands();
        commands.behaviors.then(Commands.literal("move")
            .executes(BehaviorCommand.start(Move.class, (context, target) ->
                BehaviorCommand.require(target, MemoryModuleType.IS_PANICKING, "fast")))
            .then(Commands.argument("fast", BoolArgumentType.bool())
                .executes(BehaviorCommand.start(Move.class, (context, target) -> BoolArgumentType.getBool(context, "fast")))));
        commands.behaviors.then(Commands.literal("hold").executes(BehaviorCommand.start(Hold.class, (context, target) -> true)));
        commands.behaviors.then(Commands.literal("watch").executes(BehaviorCommand.start(Watch.class, (context, target) -> true)));
        commands.pose("raised", raised);
        commands.pose("lowered", lowered);
        commands.sensor("probe", FixtureSensor.TYPE);
        commands.memory.register("slept", MemoryModuleType.LAST_SLEPT, LongArgumentType.longArg(0), LongArgumentType::getLong);
        commands.memory.register("panic", MemoryModuleType.IS_PANICKING, BoolArgumentType.bool(), BoolArgumentType::getBool);
        commands.memory.register("bed", MemoryModuleType.NEAREST_BED, BlockPosArgument.blockPos(), BlockPosArgument::getBlockPos);
        commands.memory.register("target", MemoryModuleType.ATTACK_TARGET, EntityArgument.entity(),
            (context, argument) -> EntityArgument.getEntity(context, argument) instanceof LivingEntity entity ? entity : null);
        DragonCommands.register(dispatcher, commands);
    }

    @Test
    void appliesCommandsIndependentlyAcrossMixedTargets() throws CommandSyntaxException {
        var other = new FixtureDragon(level);
        var otherMove = new Move();
        other.getBrain().addActivity(Activity.IDLE, 0, ImmutableList.of(otherMove));
        other.freeze();
        doAnswer(call -> {
            List<Entity> matches = call.getArgument(3);
            matches.addAll(List.of(dragon, dragon.getParts()[0], other));
            return null;
        }).when(level).getEntities(any(), any(), any(), any(), anyInt());
        assertEquals(2, execute("pose @e[distance=..10] raised"));
        assertEquals(raised, dragon.commandedPose().orElseThrow());
        assertEquals(raised, other.commandedPose().orElseThrow());
        assertEquals(2, execute("memory @e[distance=..10] set slept 1"));
        assertTrue(other.getBrain().hasMemoryValue(MemoryModuleType.LAST_SLEPT));
        assertTrue(brain.hasMemoryValue(MemoryModuleType.LAST_SLEPT));
        assertEquals(2, execute("sense @e[distance=..10] probe"));
        execute("memory @s clear panic");
        assertEquals(1, execute("do @e[distance=..10] move"));
        assertEquals(Behavior.Status.STOPPED, move.getStatus());
        assertEquals(Behavior.Status.RUNNING, otherMove.getStatus());
        assertEquals(raised, dragon.commandedPose().orElseThrow());
        assertTrue(other.commandedPose().isEmpty());
        assertTrue(other.isFrozen());
    }

    @Test
    void flightCommandsResolveCoordinatesAndOverrideOnlyTheCurrentSpeed() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.freeze();
        dragon.commandPose(DragonStance.SIT);
        assertEquals(1, production.execute("dragontale do @s fly_through ~10 ~20 ~-30 65", operator));
        assertTrue(dragon.commandedPose().isEmpty());
        var pass = dragon.flight().goal();
        assertEquals(Arrival.FLY_THROUGH, pass.arrival());
        assertEquals(new Vec3(10, 20, -30), pass.destination());
        assertEquals(65, pass.speed());
        assertTrue(DragonStatus.capture(dragon).lines().contains(Component.translatable("hud.dragontale.status.behaviors", "FlyThrough")));
        assertThrows(CommandSyntaxException.class, () -> production.execute("dragontale do @s fly_to 1 2 3 0", operator));
        assertEquals(pass, dragon.flight().goal());
        assertEquals(1, production.execute("dragontale do @s fly_to ^ ^ ^20", operator));
        var stop = dragon.flight().goal();
        assertEquals(Arrival.FLY_TO, stop.arrival());
        assertEquals(dragon.cruisingSpeed(), stop.speed());
        assertEquals(20, stop.destination().z, 0.001);
        dragon.tick();
        assertTrue(dragon.isFrozen());
        assertFalse(dragon.isHoldingPose());
        dragon.commandPose(DragonStance.HOVER);
        assertNull(dragon.flight().goal());
    }

    @Test
    void frozenCommandAbandonsAStalledFlightAfterExactlyOneHundredTicks() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.freeze();
        production.execute("dragontale do @s fly_to ~ ~ ~100", operator);
        var original = dragon.flight().goal();
        for (int tick = 1; tick <= 100; tick++) {
            assertEquals(original, dragon.flight().goal());
            dragon.flight().avoid(original.destination(), new Vec3(tick, 0, -10));
            dragon.tick();
        }
        assertNull(dragon.flight().goal());
        assertFalse(brain.hasMemoryValue(Obstacles.DETOUR));
        assertTrue(dragon.isFrozen());
        assertTrue(dragon.isHoldingPose());
    }

    @Test
    void flightTimeoutCountsTravelAlongADetourAndThenTowardTheGoal() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.freeze();
        production.execute("dragontale do @s fly_through ~ ~ ~100", operator);
        var original = dragon.flight().goal();
        dragon.flight().avoid(original.destination(), new Vec3(0, 0, -80));
        for (int tick = 1; tick <= 140; tick++) {
            dragon.setPos(0, 0, -tick * 0.5);
            dragon.tick();
        }
        assertEquals(original, dragon.flight().goal());
        dragon.flight().clearAvoidance();
        for (int tick = 1; tick <= 160; tick++) {
            dragon.setPos(0, 0, -70 + tick * 0.5);
            dragon.tick();
        }
        assertEquals(original, dragon.flight().goal());
    }

    @Test
    void circlingAndRepeatedSearchesDoNotRenewTheFlightAfterReload() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.setPos(0, 100, 20);
        production.execute("dragontale do @s fly_through 0.0 100 0.0", operator);
        for (int tick = 0; tick < 70; tick++) {
            dragon.setPos(20 * Math.sin(tick), 100, 20 * Math.cos(tick));
            dragon.flight().continueDuringSearch();
            dragon.tickBrain();
        }
        CompoundTag saved = new CompoundTag();
        dragon.addAdditionalSaveData(saved);
        var restored = new FixtureDragon(level);
        restored.setPos(0, 100, 20);
        restored.readAdditionalSaveData(saved);
        for (int tick = 0; tick < 29; tick++) {
            restored.tickBrain();
        }
        assertEquals(dragon.flight().goal(), restored.flight().goal());
        restored.tickBrain();
        assertNull(restored.flight().goal());
    }

    @Test
    void stoppedDragonCompletesALongSearchEvenWhenLocalAvoidanceLosesSightOfTheWall() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        when(level.getChunkSource()).thenReturn(mock(ServerChunkCache.class));
        when(level.getChunkSource().hasChunk(anyInt(), anyInt())).thenReturn(true);
        when(level.getMaxBuildHeight()).thenReturn(320);
        var cave = List.of(new AABB(-200, 0, -200, 200, 88, 200), new AABB(-200, 120, -200, 200, 160, 200),
            new AABB(-48, 88, -24, 48, 120, -20), new AABB(-48, 88, -20, -44, 120, 44),
            new AABB(44, 88, -20, 48, 120, 44));
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB box = call.getArgument(1);
            return cave.stream().filter(box::intersects).map(Shapes::create).toList();
        });
        dragon.setPos(0, 100, 0);
        dragon.setYRot(0);
        dragon.noPhysics = true;
        dragon.freeze();
        production.execute("dragontale do @s fly_to 0.0 100 -60.0", operator);
        var original = dragon.flight().goal();
        int tick = 0;
        while (!brain.hasMemoryValue(Obstacles.DETOUR) && tick < 260) {
            when(level.getGameTime()).thenReturn((long) ++tick);
            if (tick % 30 == 0) {
                brain.eraseMemory(Obstacles.OBSTRUCTION);
            }
            dragon.tick();
            dragon.fly();
            dragon.setPos(0, 100, 0);
            dragon.setDeltaMovement(Vec3.ZERO);
            assertEquals(original, dragon.flight().goal(), "Flight lost at tick " + tick);
        }
        assertTrue(tick > 100);
        assertTrue(brain.getMemory(Obstacles.DETOUR).orElseThrow().z > 0);
        assertFalse(dragon.flight().planner().searching());
        for (; tick < 800 && dragon.flight().goal() != null; tick++) {
            when(level.getGameTime()).thenReturn((long) tick + 1);
            dragon.tick();
            dragon.fly();
        }
        assertNull(dragon.flight().goal());
        assertTrue(dragon.position().distanceTo(original.destination()) <= original.tolerance(), "Stopped at " + dragon.position());
    }

    @Test
    void backwingsOutOfASlotTooNarrowToTurnInAndFliesOn() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        when(level.getChunkSource()).thenReturn(mock(ServerChunkCache.class));
        when(level.getChunkSource().hasChunk(anyInt(), anyInt())).thenReturn(true);
        when(level.getMaxBuildHeight()).thenReturn(320);
        var slot = List.of(new AABB(-40, 0, -20, 40, 180, -9), new AABB(-40, 0, -9, -6.5, 180, 7), new AABB(6.5, 0, -9, 40, 180, 7),
            new AABB(-40, 0, -9, 40, 97, 7), new AABB(-40, 108, -9, 40, 180, 7));
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB box = call.getArgument(1);
            return slot.stream().filter(box::intersects).map(Shapes::create).toList();
        });
        when(level.getWorldBorder()).thenReturn(mock(WorldBorder.class));
        dragon.setPos(0, 100, 0);
        dragon.setYRot(0);
        dragon.freeze();
        production.execute("dragontale do @s fly_to 0.0 100 -80.0", operator);
        var goal = dragon.flight().goal();
        boolean backedOut = false;
        for (int tick = 1; tick <= 1200 && dragon.flight().goal() != null; tick++) {
            when(level.getGameTime()).thenReturn((long) tick);
            dragon.tick();
            dragon.fly();
            if (Math.abs(dragon.getX()) < 7 && dragon.getZ() < 7 && dragon.getZ() > 1) {
                assertEquals(0, dragon.getYRot(), 0.01, "Turned inside the slot at " + dragon.position());
                backedOut = true;
            }
        }
        assertTrue(backedOut, "Never left the slot: " + dragon.position());
        assertNull(dragon.flight().goal(), "Stuck at " + dragon.position() + " heading " + dragon.getYRot());
        assertTrue(dragon.getBoundingBox().distanceToSqr(goal.destination()) == 0, "Gave up at " + dragon.position());
    }

    @Test
    void aProtrudingTailStillObstructsFlightAfterTeleporting() {
        dragon.setPos(40, 100, 0);
        dragon.setYRot(0);
        dragon.commandPose(DragonStance.BACKWING);
        dragon.tick();
        var tail = dragon.getParts()[DragonHitbox.TAIL_TIP.ordinal()];
        assertTrue(tail.getBoundingBox().maxY < dragon.getBoundingBox().minY);
        AABB rock = tail.getBoundingBox().move(-40, 0, -12);
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB bounds = call.getArgument(1);
            return bounds.intersects(rock) ? List.of(Shapes.create(rock)) : List.of();
        });
        Vec3 travel = new Vec3(0, 0, -16);
        assertTrue(new FlightPath(dragon).obstruction(dragon.position(), dragon.position().add(travel)).isEmpty());
        dragon.setPos(0, 100, 0);
        assertFalse(dragon.getBoundingBox().expandTowards(travel).intersects(rock));
        assertTrue(new FlightPath(dragon).obstruction(dragon.position(), dragon.position().add(travel)).isPresent());
    }

    @Test
    void vanillaMovementSlidesPastAnEmptyCornerButClipsAtThePosedWing() {
        when(level.getWorldBorder()).thenReturn(mock(WorldBorder.class));
        when(level.getChunkSource()).thenReturn(mock(ServerChunkCache.class));
        when(level.getChunkSource().hasChunk(anyInt(), anyInt())).thenReturn(true);
        dragon.setPos(0, 100, 0);
        dragon.setYRot(0);
        dragon.commandPose(DragonStance.GLIDE);
        dragon.tick();
        dragon.clearCommandedPose();
        var wing = dragon.getParts()[DragonHitbox.LEFT_WING.ordinal()].getBoundingBox();
        AABB corner = new AABB(7, 102, -10, 8, 103, -9);
        assertTrue(wing.maxX < corner.minX);
        double y = wing.getCenter().y;
        AABB branch = new AABB(wing.maxX - 1, y, -15, wing.maxX, y + 1, -14);
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB box = call.getArgument(1);
            return List.of(corner, branch).stream().filter(box::intersects).map(Shapes::create).toList();
        });
        dragon.setDeltaMovement(0, 0, -2);
        dragon.move(MoverType.SELF, dragon.getDeltaMovement());
        assertTrue(dragon.getBoundingBox().intersects(corner));
        assertFalse(dragon.horizontalCollision);
        assertEquals(-2, dragon.getZ(), 0.001);
        dragon.setDeltaMovement(0.1, 0, -12);
        dragon.move(MoverType.SELF, dragon.getDeltaMovement());
        assertTrue(dragon.horizontalCollision);
        assertEquals(branch.maxZ, wing.minZ + dragon.getZ(), 0.001);
        assertEquals(0, dragon.getDeltaMovement().z);
        assertEquals(0.1, dragon.getDeltaMovement().x, 0.001);
    }

    @Test
    void frozenFlightAutomaticallyDetoursAndReleasesBothMemoriesAsSoonAsThePillarDisappears() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        when(level.getChunkSource()).thenReturn(mock(ServerChunkCache.class));
        when(level.getChunkSource().hasChunk(anyInt(), anyInt())).thenReturn(true);
        when(level.getMaxBuildHeight()).thenReturn(320);
        var terrain = new ArrayList<AABB>();
        terrain.add(new AABB(3, 80, -33, 4, 150, -32));
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB box = call.getArgument(1);
            return terrain.stream().filter(box::intersects).map(Shapes::create).toList();
        });
        dragon.noPhysics = true;
        dragon.setPos(0, 100, 0);
        dragon.setYRot(0);
        dragon.freeze();
        production.execute("dragontale do @s fly_through 0.0 100 -65.0", operator);
        var original = dragon.flight().goal();
        assertEquals(1, production.execute("dragontale sense @s obstacles", operator));
        assertTrue(brain.hasMemoryValue(Obstacles.OBSTRUCTION));
        assertFalse(brain.hasMemoryValue(Obstacles.DETOUR));
        for (int tick = 1; tick <= 80 && !brain.hasMemoryValue(Obstacles.DETOUR); tick++) {
            when(level.getGameTime()).thenReturn((long) tick);
            dragon.tick();
            dragon.fly();
        }
        assertTrue(brain.hasMemoryValue(Obstacles.DETOUR));
        assertEquals(original, dragon.flight().goal());
        assertTrue(dragon.isFrozen());
        assertEquals(1, production.execute("dragontale memory @s get detour", operator));
        assertEquals(1, production.execute("dragontale do @s avoid_obstacles", operator));
        assertEquals(original, dragon.flight().goal());
        terrain.clear();
        when(level.getGameTime()).thenReturn(81L);
        dragon.tick();
        dragon.fly();
        assertFalse(brain.hasMemoryValue(Obstacles.OBSTRUCTION));
        assertFalse(brain.hasMemoryValue(Obstacles.DETOUR));
        assertEquals(original, dragon.flight().goal());
        assertTrue(dragon.isFrozen());
    }

    @Test
    void obstacleDebugCommandsUseTheDragonsOwnBrain() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.freeze();
        assertThrows(CommandSyntaxException.class, () -> production.execute("dragontale do @s avoid_obstacles", operator));
        assertEquals(1, production.execute("dragontale memory @s set obstruction 1 2 3", operator));
        assertEquals(new BlockPos(1, 2, 3), brain.getMemory(Obstacles.OBSTRUCTION).orElseThrow());
        assertEquals(1, production.execute("dragontale memory @s set detour ~1 ~2 ~3 10", operator));
        assertEquals(new Vec3(1, 2, 3), brain.getMemory(Obstacles.DETOUR).orElseThrow());
        assertEquals(10, brain.getTimeUntilExpiry(Obstacles.DETOUR));
        assertEquals(1, production.execute("dragontale sense @s obstacles", operator));
        assertFalse(brain.hasMemoryValue(Obstacles.OBSTRUCTION));
        assertFalse(brain.hasMemoryValue(Obstacles.DETOUR));
        assertTrue(dragon.isFrozen());
    }

    @Test
    void commandedDescentMovesTheHeadAndTailWithTheRenderedDive() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.noPhysics = true;
        dragon.setPos(0, 180, 0);
        dragon.setYRot(0);
        production.execute("dragontale do @s fly_through 0.0 60 -40.0", operator);
        for (int i = 0; i < 30; i++) {
            dragon.flight().tick();
            dragon.tick();
        }
        assertTrue(dragon.getY() < 180);
        var dive = dragon.animation().frame(1);
        assertTrue(dive.pitch() < -1);
        assertTrue(dive.wing().sweep() < DragonStance.GLIDE.sample(1).wing().sweep());
        assertTrue(dragon.getParts()[DragonHitbox.HEAD.ordinal()].getY() < dragon.getY());
        assertTrue(dragon.getParts()[DragonHitbox.TAIL_TIP.ordinal()].getY() > dragon.getY());
        dragon.commandPose(DragonStance.FLY);
        dragon.tick();
        assertEquals(DragonStance.FLY.sample(1), dragon.animation().frame(1));
    }

    @Test
    void frozenDragonEscapesTheCliffAndResumesTheSamePivotAfterReload() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        dragon.setPos(-172.987, 82.996, -293.49);
        dragon.setYRot(294.91F);
        dragon.noPhysics = true;
        AABB cliff = new AABB(-200, 60, -310, -181, 120, -280);
        when(level.getBlockCollisions(any(), any())).thenAnswer(call -> {
            AABB bounds = call.getArgument(1);
            return bounds.intersects(cliff) ? List.of(Shapes.create(cliff)) : List.of();
        });
        dragon.freeze();
        production.execute("dragontale do @s fly_to -140.746 95.741 -265.584", operator);
        var goal = dragon.flight().goal();
        for (int i = 0; i < 12; i++) {
            dragon.tick();
            dragon.flight().tick();
        }
        assertTrue(dragon.isFrozen());
        assertTrue(dragon.getX() > -172);
        assertEquals(234.91F, dragon.getYRot(), 0.001);
        CompoundTag saved = new CompoundTag();
        dragon.addAdditionalSaveData(saved);
        var restored = new FixtureDragon(level);
        restored.noPhysics = true;
        restored.setPos(dragon.position());
        restored.setYRot(dragon.getYRot());
        restored.setDeltaMovement(dragon.getDeltaMovement());
        restored.readAdditionalSaveData(saved);
        for (int i = 0; i < 120 && dragon.flight().goal() != null; i++) {
            dragon.tick();
            dragon.flight().tick();
            restored.flight().tick();
            if (i < 16) {
                assertEquals(dragon.position(), restored.position());
                assertEquals(dragon.getYRot(), restored.getYRot());
            }
        }
        dragon.tick();
        assertTrue(dragon.position().distanceTo(goal.destination()) <= goal.tolerance());
        assertTrue(restored.position().distanceTo(goal.destination()) <= goal.tolerance());
        assertNull(restored.flight().goal());
        assertNull(dragon.flight().goal());
        assertTrue(dragon.isHoldingPose());
        assertTrue(dragon.isFrozen());
    }

    @Test
    void restoresTheCommandOwnerAndRejectsBehaviorCommandsDuringStun() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        production.execute("dragontale do @s fly_to 4.0 5 6.0 21", operator);
        CompoundTag saved = new CompoundTag();
        dragon.addAdditionalSaveData(saved);
        var restored = new FixtureDragon(level);
        restored.readAdditionalSaveData(saved);
        assertEquals(dragon.flight().goal(), restored.flight().goal());
        restored.commandPose(DragonStance.STAND);
        assertNull(restored.flight().goal());
        CompoundTag stun = new CompoundTag();
        stun.putInt("StunTicks", 60);
        dragon.flight().load(stun);
        assertThrows(CommandSyntaxException.class, () -> production.execute("dragontale do @s fly_through 1 2 3", operator));
        assertThrows(CommandSyntaxException.class, () -> execute("do @s move true"));
    }

    @Test
    void productionPosesReplaceOneAnotherOnActiveAndFrozenDragons() throws CommandSyntaxException {
        var production = new CommandDispatcher<CommandSourceStack>();
        DragonCommands.register(production);
        var parse = production.parse("dragontale pose @s ", operator);
        assertEquals(List.of("backwing", "fly", "glide", "hover", "perch", "sit", "sleep", "stand"),
            production.getCompletionSuggestions(parse).join().getList().stream().map(Suggestion::getText).toList());
        for (int pass = 0; pass < 2; pass++) {
            for (DragonStance stance : DragonStance.values()) {
                assertEquals(1, production.execute("dragontale pose @s " + stance.commandName(), operator));
                dragon.tick();
                dragon.tick();
                assertEquals(stance, dragon.commandedPose().orElseThrow());
                assertEquals(stance.sample(0.5F), dragon.animation().frame(0.5F));
                assertEquals(pass == 1, dragon.isFrozen());
                assertFalse(dragon.isHoldingPose());
            }
            if (pass == 0) {
                assertTrue(dragon.freeze());
            }
        }
        execute("pose @s raised");
        dragon.tick();
        assertNull(dragon.animation().frame(1));
        assertEquals(-0.5F, dragon.animation().headPitch());
    }

    @Test
    void frozenDragonPushesOnlyOnContactWithHerCurrentPose() {
        dragon.freeze();
        dragon.commandPose(DragonStance.SLEEP);
        var player = mock(Player.class);
        when(player.isPushable()).thenReturn(true);
        when(level.getEntities(any(Entity.class), any(AABB.class), any())).thenAnswer(call -> {
            AABB bounds = call.getArgument(1);
            Predicate<Entity> filter = call.getArgument(2);
            return bounds.intersects(player.getBoundingBox()) && filter.test(player) ? List.of(player) : List.of();
        });
        AABB clear = new AABB(-3.2, 0, -3.7, -2.6, 1.8, -3.1);
        assertTrue(dragon.getBoundingBox().intersects(clear));
        when(player.getBoundingBox()).thenReturn(clear);
        dragon.tick();
        verify(player, never()).push(any(Entity.class));

        var head = dragon.getParts()[0];
        when(player.getBoundingBox()).thenReturn(head.getBoundingBox());
        dragon.tick();
        verify(player).push(head);
        dragon.commandPose(DragonStance.FLY);
        dragon.tick();
        verify(player).push(any(Entity.class));

        var neck = dragon.getParts()[1];
        AABB overlap = head.getBoundingBox().intersect(neck.getBoundingBox());
        assertTrue(overlap.getSize() > 0);
        when(player.getBoundingBox()).thenReturn(overlap);
        dragon.tick();
        verify(player, times(2)).push(any(Entity.class));
    }

    @Test
    void poseInterruptsOnlyConflictsAndBlocksAutonomousRestarts() throws CommandSyntaxException {
        assertEquals(List.of("lowered", "raised"), suggestions("pose @s "));
        execute("memory @s set bed 1 2 3");
        execute("do @s hold");
        execute("do @s watch");
        assertEquals(1, execute("pose @s raised"));
        verifyFeedback(Component.translatable("commands.dragontale.pose.applied", "raised"));
        assertEquals(1, hold.stops);
        dragon.tickBrain();
        assertEquals(Behavior.Status.STOPPED, hold.getStatus());
        assertEquals(1, watch.ticks);
        assertEquals(0, watch.stops);
    }

    @Test
    void onlySuccessfulConflictingCommandsReplaceThePose() throws CommandSyntaxException {
        execute("pose @s raised");
        execute("pose @s lowered");
        assertEquals(lowered, dragon.commandedPose().orElseThrow());
        assertThrows(CommandSyntaxException.class, () -> execute("pose @s unknown"));
        assertThrows(CommandSyntaxException.class, () -> execute("do @s move"));
        execute("do @s watch");
        assertEquals(lowered, dragon.commandedPose().orElseThrow());
        execute("do @s move true");
        assertTrue(dragon.commandedPose().isEmpty());
        assertEquals(Behavior.Status.RUNNING, move.getStatus());
        assertEquals(Behavior.Status.RUNNING, watch.getStatus());
    }

    @Test
    void poseAnimatesWithoutResumingFrozenMovementOrBrain() throws CommandSyntaxException {
        dragon.freeze();
        execute("pose @s raised");
        dragon.tick();
        assertEquals(-0.5F, dragon.animation().headPitch());
        float flap = dragon.animation().flap();
        dragon.tick();
        assertTrue(dragon.animation().flap() > flap);
        assertTrue(dragon.isFrozen());
        assertFalse(dragon.isEffectiveAi());
        assertFalse(brain.hasMemoryValue(MemoryModuleType.IS_PANICKING));
        execute("pose @s lowered");
        dragon.tick();
        assertEquals(0.5F, dragon.animation().headPitch());
        execute("do @s move true");
        dragon.tick();
        assertEquals(0, dragon.animation().headPitch());
        dragon.tick();
        assertTrue(dragon.isHoldingPose());
        assertTrue(dragon.isFrozen());
    }

    @Test
    void compatibleBehaviorCanFinishWithoutStoppingAFrozenDragonsPose() throws CommandSyntaxException {
        dragon.freeze();
        execute("do @s hold");
        execute("do @s watch");
        execute("pose @s raised");
        assertEquals(1, hold.stops);
        dragon.tick();
        assertEquals(1, watch.ticks);
        dragon.tick();
        assertEquals(1, watch.stops);
        assertFalse(dragon.isEffectiveAi());
        assertFalse(dragon.isHoldingPose());
        assertTrue(dragon.isFrozen());
        assertEquals(-0.5F, dragon.animation().headPitch());
    }

    @Test
    void developmentAnimationCycleYieldsToTheCommandedPose() throws CommandSyntaxException {
        var cycle = new TestAnimations();
        brain.addActivity(Activity.IDLE, 3, ImmutableList.of(cycle));
        dragon.tickCount = 99;
        dragon.tick();
        assertEquals(Behavior.Status.RUNNING, cycle.getStatus());
        assertEquals(0.6F, dragon.animation().jawOpening());
        execute("pose @s lowered");
        dragon.tick();
        assertEquals(Behavior.Status.STOPPED, cycle.getStatus());
        assertEquals(0.5F, dragon.animation().headPitch());
        assertEquals(0, dragon.animation().jawOpening());
        execute("do @s move true");
        dragon.tickBrain();
        assertEquals(Behavior.Status.RUNNING, cycle.getStatus());
    }

    @Test
    void resolvesInputBeforeInterruptingOnlyConflicts() throws CommandSyntaxException {
        assertEquals(List.of("hold", "move", "watch"), suggestions("do @s "));
        assertEquals(List.of("false", "true"), suggestions("do @s move "));
        execute("do @s hold");
        execute("do @s watch");
        var missing = assertThrows(CommandSyntaxException.class, () -> execute("do @s move"));
        assertEquals(Component.translatable("commands.dragontale.do.missing", "fast"), missing.getRawMessage());
        assertEquals(0, hold.stops);
        execute("sense @s probe");
        execute("do @s move");
        assertTrue(move.input);
        assertEquals(1, hold.stops);
        assertEquals(Behavior.Status.RUNNING, watch.getStatus());
        assertEquals(Behavior.Status.RUNNING, move.getStatus());
        var hud = DragonStatus.capture(dragon).lines();
        assertTrue(hud.contains(Component.translatable("hud.dragontale.status.behaviors", "Move, Watch")));
        assertTrue(hud.contains(Component.literal("  minecraft:is_panicking: true")));
        execute("do @s move false");
        assertFalse(move.input);
        assertEquals(1, move.stops);
        assertEquals(0, watch.stops);
    }

    @Test
    void autonomousConflictCannotRestartOverCommand() throws CommandSyntaxException {
        execute("memory @s set bed 1 2 3");
        dragon.tickBrain();
        assertEquals(Behavior.Status.RUNNING, hold.getStatus());
        assertEquals(Behavior.Status.STOPPED, move.getStatus());
        execute("do @s move true");
        dragon.tickBrain();
        assertEquals(Behavior.Status.STOPPED, hold.getStatus());
        assertEquals(1, move.ticks);
        dragon.tickBrain();
        dragon.tickBrain();
        assertEquals(Behavior.Status.STOPPED, move.getStatus());
        assertEquals(Behavior.Status.RUNNING, hold.getStatus());
    }

    @Test
    void frozenDragonRunsOnlyCommandedBehaviorAndReturnsToHeldPose() throws CommandSyntaxException {
        dragon.freeze();
        execute("do @s move true");
        dragon.aiStep();
        assertTrue(dragon.isFrozen());
        assertFalse(dragon.isHoldingPose());
        assertEquals(1, move.ticks);
        dragon.aiStep();
        assertEquals(1, move.stops);
        assertTrue(dragon.isHoldingPose());
        assertTrue(dragon.isFrozen());
        assertFalse(brain.hasMemoryValue(MemoryModuleType.IS_PANICKING));
    }

    @Test
    void manualScanUsesTheScheduledInstanceAndDoesNotResumeItsBrain() throws CommandSyntaxException {
        assertEquals(List.of("probe"), suggestions("sense @s "));
        dragon.tickBrain();
        assertTrue(brain.hasMemoryValue(MemoryModuleType.IS_PANICKING));
        dragon.freeze();
        assertEquals(1, execute("sense @s probe"));
        assertFalse(brain.hasMemoryValue(MemoryModuleType.IS_PANICKING));
        verifyFeedback(Component.translatable("commands.dragontale.sense.empty", "probe"));
        dragon.tickBrain();
        assertFalse(brain.hasMemoryValue(MemoryModuleType.IS_PANICKING));
        execute("sense @s probe");
        verifyFeedback(Component.literal("probe: [3]"));
        assertTrue(brain.hasMemoryValue(MemoryModuleType.IS_PANICKING));
        assertTrue(dragon.isFrozen());
    }

    private void verifyFeedback(Component message) {
        verify(source).sendSystemMessage(Component.translatable("commands.dragontale.result", dragon.getName(), dragon.getId(), message));
    }

    @Test
    void editsTheBrainAndReplacesExpiry() throws CommandSyntaxException {
        assertEquals(1, execute("memory @s set slept 123 40"));
        assertEquals(123L, brain.getMemory(MemoryModuleType.LAST_SLEPT).orElseThrow());
        assertEquals(40L, brain.getTimeUntilExpiry(MemoryModuleType.LAST_SLEPT));
        dragon.tickBrain();
        assertEquals(1, execute("memory @s get slept"));
        verifyFeedback(Component.translatable("commands.dragontale.memory.timed", "slept: 123", 39L));
        execute("memory @s clear panic");
        assertEquals(1, execute("memory @s list"));
        execute("memory @s set slept 456");
        assertEquals(Long.MAX_VALUE, brain.getTimeUntilExpiry(MemoryModuleType.LAST_SLEPT));
        assertEquals(List.of("minecraft:last_slept: 456"), DragonStatus.memories(brain));
        execute("memory @s clear slept");
        assertFalse(brain.hasMemoryValue(MemoryModuleType.LAST_SLEPT));
    }

    @Test
    void expiryOnlyAdvancesWhenTheBrainIsActive() throws CommandSyntaxException {
        assertTrue(dragon.freeze());
        execute("memory @s set slept 123 2");
        dragon.tickBrain();
        assertEquals(2L, brain.getTimeUntilExpiry(MemoryModuleType.LAST_SLEPT));
        assertTrue(dragon.unfreeze());
        dragon.tickBrain();
        assertEquals(1L, brain.getTimeUntilExpiry(MemoryModuleType.LAST_SLEPT));
        dragon.tickBrain();
        dragon.tickBrain();
        assertFalse(brain.hasMemoryValue(MemoryModuleType.LAST_SLEPT));
    }

    @Test
    void rejectsBadInputBeforeReplacingMemory() throws CommandSyntaxException {
        execute("memory @s set slept 42 10");
        for (String input : List.of("oops", "-1", "3 0", "3 -2", "3 5 extra")) {
            assertThrows(CommandSyntaxException.class, () -> execute("memory @s set slept " + input));
        }
        assertEquals(42L, brain.getMemory(MemoryModuleType.LAST_SLEPT).orElseThrow());
        assertEquals(10L, brain.getTimeUntilExpiry(MemoryModuleType.LAST_SLEPT));
    }

    @Test
    void usesVanillaValueParsersAndSuggestions() throws CommandSyntaxException {
        assertTrue(suggestions("memory @s get ").contains("bed"));
        assertEquals(List.of("false", "true"), suggestions("memory @s set panic "));
        execute("memory @s set target @s");
        assertEquals(dragon, brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElseThrow());
        execute("memory @s set bed ~1 ~2 ~3");
        assertEquals("1, 2, 3", brain.getMemory(MemoryModuleType.NEAREST_BED).orElseThrow().toShortString());
    }

    private List<String> suggestions(String command) {
        var parse = dispatcher.parse("dragontale " + command, operator);
        return dispatcher.getCompletionSuggestions(parse).join().getList().stream().map(Suggestion::getText).toList();
    }

    private int execute(String command) throws CommandSyntaxException {
        return dispatcher.execute("dragontale " + command, operator);
    }
}
