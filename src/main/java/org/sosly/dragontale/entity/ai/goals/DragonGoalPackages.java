package org.sosly.dragontale.entity.ai.goals;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.sosly.dragontale.entity.BaseDragon;
import org.sosly.dragontale.entity.ai.behavior.TestAnimations;

public final class DragonGoalPackages {
    private DragonGoalPackages() {}

    public static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super BaseDragon>>> getTestPackage() {
        return ImmutableList.of(Pair.of(0, new TestAnimations()));
    }
}
