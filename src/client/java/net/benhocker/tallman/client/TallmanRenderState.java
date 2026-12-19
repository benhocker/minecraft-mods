package net.benhocker.tallman.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.jspecify.annotations.Nullable;

public class TallmanRenderState extends HumanoidRenderState {
	/** 1 = fully there, 0 = gone. */
	public float alpha = 1.0F;
	/** Render state of the animal he's pretending to be, or null when he's himself. */
	public @Nullable EntityRenderState disguise;
}
