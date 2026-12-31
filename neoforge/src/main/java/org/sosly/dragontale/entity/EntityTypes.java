package org.sosly.dragontale.entity;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.sosly.dragontale.DragonTale;

public final class EntityTypes {
    public static final ResourceLocation TEST_DRAGON_ID = ResourceLocation.fromNamespaceAndPath(DragonTale.MOD_ID, "test_dragon");
    public static final EntityType<TestDragon> TEST_DRAGON = TestDragon.builder().build(TEST_DRAGON_ID.toString());

    private EntityTypes() {}
}
