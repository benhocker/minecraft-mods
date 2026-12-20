package net.benhocker.mimic.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.jspecify.annotations.Nullable;

public class DoubleRenderState extends EntityRenderState {
	/** The stand-in's state: a player model in your skin. Null until the stand-in exists. */
	public @Nullable EntityRenderState body;
	public boolean twitch;
}
