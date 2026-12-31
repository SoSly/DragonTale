package org.sosly.dragontale.entity.ai.behavior;

import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.DragonPose;

public final class TestAnimations extends DragonBehavior<Void> {
    private static final int CYCLE = 200;

    public TestAnimations() {
        super(Map.of(), CYCLE);
    }

    @Override
    protected boolean conflictsWith(BehaviorControl<? super BaseDragon> other) {
        return other instanceof Fly;
    }

    @Override
    public boolean conflictsWith(DragonPose pose) {
        return true;
    }

    @Override
    protected void start(ServerLevel level, BaseDragon dragon, long time, Optional<Void> input) {}

    @Override
    protected void stop(ServerLevel level, BaseDragon dragon, long time) {
        dragon.setPerchProgress(0);
        dragon.setHeadPose(0, 0);
    }

    @Override
    protected boolean canStillUse(ServerLevel level, BaseDragon dragon, long time) {
        return true;
    }

    @Override
    protected void tick(ServerLevel level, BaseDragon dragon, long time) {
        int tick = dragon.tickCount % CYCLE;
        float perch = Mth.clamp((50 - Math.abs(tick - 100)) / 20F, 0F, 1F);
        float roar = Mth.clamp((20 - Math.abs(tick - 100)) / 10F, 0F, 1F);
        dragon.setPerchProgress(perch);
        dragon.setHeadPose(-0.5F * roar, 0.6F * roar);
    }
}
