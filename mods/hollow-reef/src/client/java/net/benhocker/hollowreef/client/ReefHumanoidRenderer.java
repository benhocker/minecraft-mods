package net.benhocker.hollowreef.client;

import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

/**
 * Every reef humanoid (Drifter, Head Cook, locals, customers) is the vanilla biped skeleton with
 * one of our own textures, picked by variant. The Head Cook is drawn bigger.
 */
public class ReefHumanoidRenderer<T extends Mob>
        extends HumanoidMobRenderer<T, ReefHumanoidRenderState, HumanoidModel<ReefHumanoidRenderState>> {
    private final ToIntFunction<T> variant;
    private final IntFunction<Identifier> texture;
    private final float size;

    public ReefHumanoidRenderer(EntityRendererProvider.Context ctx, ModelLayerLocation layer, float shadow, float size,
            ToIntFunction<T> variant, IntFunction<Identifier> texture) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(layer)), shadow);
        this.variant = variant;
        this.texture = texture;
        this.size = size;
    }

    @Override
    public ReefHumanoidRenderState createRenderState() {
        return new ReefHumanoidRenderState();
    }

    @Override
    public void extractRenderState(T entity, ReefHumanoidRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.variant = variant.applyAsInt(entity);
    }

    @Override
    protected void scale(ReefHumanoidRenderState state, PoseStack poseStack) {
        if (size != 1.0f) poseStack.scale(size, size, size);
    }

    @Override
    public Identifier getTextureLocation(ReefHumanoidRenderState state) {
        return texture.apply(state.variant);
    }
}
