package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.Things;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class DontWakeItClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.MINER, MinerRenderer::new);
        ModelLayerRegistry.registerModelLayer(EyeRenderer.LAYER, EyeRenderer::createLayer);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.EYE, EyeRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.TOWNSFOLK, TownsfolkRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.HELPER, HelperRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.GIVEN, PitRenderer::new);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.FOREMAN, PitRenderer::new);
        ModelLayerRegistry.registerModelLayer(SnufferRenderer.LAYER, SnufferRenderer::createLayer);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Things.SNUFFER, SnufferRenderer::new);
        Effects.init();
        Outlines.init();
    }
}
