package net.benhocker.tallman.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.benhocker.tallman.Tallman;
import net.benhocker.tallman.entity.TallmanEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public class TallmanRenderer extends MobRenderer<TallmanEntity, TallmanRenderState, TallmanModel> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Tallman.id("tallman"), "main");
	private static final Identifier TEXTURE = Tallman.id("textures/entity/tallman.png");
	/** He is drawn 1.6x the model size: 58 px tall -> about 5.8 blocks. */
	private static final float SIZE = 1.6F;
	/** How hard a disguised Tallman shakes, in blocks. */
	private static final double SHAKE = 0.035;

	private final RandomSource random = RandomSource.create();

	public TallmanRenderer(EntityRendererProvider.Context context) {
		super(context, new TallmanModel(context.bakeLayer(LAYER)), 0.6F);
	}

	@Override
	public TallmanRenderState createRenderState() {
		return new TallmanRenderState();
	}

	@Override
	public void extractRenderState(TallmanEntity entity, TallmanRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, this.itemModelResolver);
		int fade = entity.getFade();
		state.alpha = fade > 0 ? Math.max(0.0F, (fade - partialTicks) / TallmanEntity.FADE_TICKS) : 1.0F;
		state.disguise = entity.isDisguised() && entity.disguiseBody != null
			? this.entityRenderDispatcher.extractEntity(entity.disguiseBody, partialTicks)
			: null;
	}

	@Override
	protected void scale(TallmanRenderState state, PoseStack poseStack) {
		poseStack.scale(SIZE, SIZE, SIZE);
	}

	@Override
	public Vec3 getRenderOffset(TallmanRenderState state) {
		Vec3 offset = super.getRenderOffset(state);
		if (state.disguise == null) {
			return offset;
		}
		// The tell: a disguised Tallman can't quite hold still.
		return offset.add(this.random.nextGaussian() * SHAKE, this.random.nextGaussian() * SHAKE * 0.5, this.random.nextGaussian() * SHAKE);
	}

	@Override
	@SuppressWarnings({"unchecked", "rawtypes"})
	public void submit(TallmanRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.disguise != null) {
			EntityRenderer renderer = this.entityRenderDispatcher.getRenderer(state.disguise);
			renderer.submit(state.disguise, poseStack, collector, camera);
			return;
		}
		super.submit(state, poseStack, collector, camera);
	}

	@Override
	protected int getModelTint(TallmanRenderState state) {
		return ARGB.color(Math.round(state.alpha * 255.0F), 255, 255, 255);
	}

	@Override
	public Identifier getTextureLocation(TallmanRenderState state) {
		return TEXTURE;
	}
}
