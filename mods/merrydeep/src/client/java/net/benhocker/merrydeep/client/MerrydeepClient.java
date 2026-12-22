package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class MerrydeepClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModelLayerRegistry.registerModelLayer(NanModel.LAYER, NanModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(AudienceModel.LAYER, AudienceModel::createBodyLayer);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.NAN, NanRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.AUDIENCE, AudienceRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.AUDIENCE_FACE, AudienceRenderer::new);
        ModelLayerRegistry.registerModelLayer(FeltArmModel.LAYER, FeltArmModel::createBodyLayer);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.FELT_ARM, FeltArmRenderer::new);
        ScareEffects.init();
        PauseMenuSwitch.init();
        TitleCardHud.init();
        TownMusic.init();
    }
}
