package net.benhocker.tallman.client;

import net.benhocker.tallman.Tallman;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class TallmanClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(TallmanRenderer.LAYER, TallmanModel::createBodyLayer);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Tallman.TALLMAN, TallmanRenderer::new);
		ShapeshiftClient.init();
		PauseMenuSwitch.init();
	}
}
