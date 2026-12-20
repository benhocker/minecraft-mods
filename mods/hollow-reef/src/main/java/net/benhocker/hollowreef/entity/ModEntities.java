package net.benhocker.hollowreef.entity;

import net.benhocker.hollowreef.HollowReef;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<DrifterEntity> DRIFTER = register("drifter",
            EntityType.Builder.of(DrifterEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f)
                    .clientTrackingRange(10));

    public static final EntityType<HeadCookEntity> HEAD_COOK = register("head_cook",
            EntityType.Builder.of(HeadCookEntity::new, MobCategory.MONSTER)
                    .sized(0.9f, 2.8f)
                    .clientTrackingRange(12));

    public static final EntityType<ReefFolkEntity> REEF_FOLK = register("reef_folk",
            EntityType.Builder.of(ReefFolkEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .clientTrackingRange(10));

    public static final EntityType<TalkingFishEntity> TALKING_FISH = register("talking_fish",
            EntityType.Builder.of(TalkingFishEntity::new, MobCategory.WATER_AMBIENT)
                    .sized(0.5f, 0.3f)
                    .clientTrackingRange(8));

    public static final EntityType<DinerCustomerEntity> DINER_CUSTOMER = register("diner_customer",
            EntityType.Builder.of(DinerCustomerEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .clientTrackingRange(10));

    private static <T extends net.minecraft.world.entity.Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, HollowReef.id(name));
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
    }
}
