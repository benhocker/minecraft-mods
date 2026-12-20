package net.benhocker.hollowreef.client;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.entity.DinerCustomerEntity;
import net.benhocker.hollowreef.entity.DrifterEntity;
import net.benhocker.hollowreef.entity.HeadCookEntity;
import net.benhocker.hollowreef.entity.ModEntities;
import net.benhocker.hollowreef.entity.ReefFolkEntity;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class HollowReefClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PauseMenuSwitch.init();
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.DRIFTER,
                ctx -> new ReefHumanoidRenderer<DrifterEntity>(ctx, ModelLayers.ZOMBIE, 0.5f, 1.0f,
                        e -> 0, v -> HollowReef.id("textures/entity/drifter.png")));
        // Placeholder look: the biped skeleton scaled up 1.4x with a chef-hat texture.
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.HEAD_COOK,
                ctx -> new ReefHumanoidRenderer<HeadCookEntity>(ctx, ModelLayers.ZOMBIE, 0.8f, 1.4f,
                        e -> 0, v -> HollowReef.id("textures/entity/head_cook.png")));
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.REEF_FOLK,
                ctx -> new ReefHumanoidRenderer<ReefFolkEntity>(ctx, ModelLayers.PLAYER, 0.5f, 1.0f,
                        ReefFolkEntity::getVariant,
                        v -> HollowReef.id("textures/entity/reef_folk_" + Math.floorMod(v, 4) + ".png")));
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.DINER_CUSTOMER,
                ctx -> new ReefHumanoidRenderer<DinerCustomerEntity>(ctx, ModelLayers.PLAYER, 0.5f, 1.0f,
                        DinerCustomerEntity::getVariant,
                        v -> HollowReef.id("textures/entity/customer_" + Math.floorMod(v, 3) + ".png")));
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.TALKING_FISH, TalkingFishRenderer::new);
    }
}
