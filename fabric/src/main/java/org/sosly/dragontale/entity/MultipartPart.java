package org.sosly.dragontale.entity;

import net.minecraft.world.entity.Entity;

abstract class MultipartPart extends Entity {
    private final BaseDragon parent;

    MultipartPart(BaseDragon dragon) {
        super(dragon.getType(), dragon.level());
        parent = dragon;
    }

    public BaseDragon getParent() {
        return parent;
    }
}
