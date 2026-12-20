package net.benhocker.mimic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.benhocker.mimic.entity.DoubleEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Draws the double as a {@link DoubleStandIn}: you, in your own skin and gear. Now and then it twitches. */
public class DoubleRenderer extends EntityRenderer<DoubleEntity, DoubleRenderState> {
	private final RandomSource random = RandomSource.create();

	public DoubleRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.5F;
	}

	@Override
	public DoubleRenderState createRenderState() {
		return new DoubleRenderState();
	}

	@Override
	public void extractRenderState(DoubleEntity entity, DoubleRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		DoubleStandIn body = DoubleBodies.get(entity);
		state.body = body == null ? null : this.entityRenderDispatcher.extractEntity(body, partialTicks);
		if (state.body instanceof ArmedEntityRenderState armed) {
			// the swing lives on the double, not the stand-in
			armed.swingAnimation = entity.getSwingAnimation(partialTicks);
			armed.currentSwing = entity.getCurrentSwing();
		}
		// a twitch every few seconds: the tell
		state.twitch = (entity.tickCount + entity.getId() * 7) % 70 < 2;
	}

	@Override
	public Vec3 getRenderOffset(DoubleRenderState state) {
		Vec3 offset = super.getRenderOffset(state);
		if (!state.twitch) {
			return offset;
		}
		return offset.add(this.random.nextGaussian() * 0.06, 0.0, this.random.nextGaussian() * 0.06);
	}

	@Override
	@SuppressWarnings({"unchecked", "rawtypes"})
	public void submit(DoubleRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.body != null) {
			EntityRenderer renderer = this.entityRenderDispatcher.getRenderer(state.body);
			renderer.submit(state.body, poseStack, collector, camera);
		}
	}
}
