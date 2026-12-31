package org.sosly.dragontale.entity.ai.sensing;

import java.util.Collection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.sensing.Sensor;
import org.sosly.dragontale.entity.BaseDragon;

public abstract class DragonSensor extends Sensor<BaseDragon> {
    protected DragonSensor(int interval) {
        super(interval);
    }

    @Override
    protected final void doTick(ServerLevel level, BaseDragon dragon) {
        scan(level, dragon);
    }

    /** Updates Brain memories and returns only the detections from this scan. */
    public abstract Collection<?> scan(ServerLevel level, BaseDragon dragon);
}
