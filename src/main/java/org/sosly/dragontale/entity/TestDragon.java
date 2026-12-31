package org.sosly.dragontale.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.Level;
import org.sosly.dragontale.entity.ai.goals.DragonGoalPackages;

public final class TestDragon extends BaseDragon {
    static EntityType.Builder<TestDragon> builder() {
        return EntityType.Builder.of(TestDragon::new, MobCategory.CREATURE).sized(16, 8).clientTrackingRange(10).updateInterval(3);
    }

    private TestDragon(EntityType<? extends TestDragon> type, Level level) {
        super(type, level);
    }

    @Override
    protected double getDefaultGravity() {
        if (commandedPose().isPresent() && !flight().isStunned()) {
            return 0;
        }
        return super.getDefaultGravity();
    }

    @Override
    protected void registerBrainGoals(Brain<BaseDragon> brain) {
        brain.addActivity(Activity.IDLE, DragonGoalPackages.getTestPackage());
        brain.setDefaultActivity(Activity.IDLE);
        brain.useDefaultActivity();
    }
}
