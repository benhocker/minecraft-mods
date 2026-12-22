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
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.AUDIENCE_SEATED, AudienceRenderer::new);
        ModelLayerRegistry.registerModelLayer(FeltArmModel.LAYER, FeltArmModel::createBodyLayer);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.FELT_ARM, FeltArmRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.AUDIENCE_RING, AudienceRenderer::new);
        ModelLayerRegistry.registerModelLayer(UnderstudyRenderer.CAP, UnderstudyRenderer::cap);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.UNDERSTUDY, UnderstudyRenderer::new);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.FACE, SetPieceModel::face);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.LEAVES, SetPieceModel::leaves);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.HAND, SetPieceModel::hand);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.SUN, SetPieceModel::sun);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.SPOTLIGHT, SetPieceModel::spotlight);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.SANDBAG, SetPieceModel::sandbag);
        ModelLayerRegistry.registerModelLayer(SetPieceModel.CUTOUT, SetPieceModel::cutout);
        // One line each: in a loop they would all be the same object, which the registry refuses.
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.WRONG_HOUSE, SetPieceRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.PUDDING_HAND, SetPieceRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.FALLING_SUN, SetPieceRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.SPOTLIGHT, SetPieceRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.SANDBAG, SetPieceRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Merrydeep.CUTOUT, SetPieceRenderer::new);
        for (Cast cast : Cast.values()) {
            ModelLayerRegistry.registerModelLayer(cast.layer, cast::createLayer);
            EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, cast.type, context -> new PuppetRenderer(context, cast));
        }
        ScareEffects.init();
        PauseMenuSwitch.init();
        TitleCardHud.init();
        TownMusic.init();
    }
}
