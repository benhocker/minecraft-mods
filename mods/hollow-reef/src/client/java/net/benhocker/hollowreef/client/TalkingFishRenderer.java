package net.benhocker.hollowreef.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.benhocker.hollowreef.entity.TalkingFishEntity;
import net.minecraft.client.model.animal.fish.CodModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Reuses the vanilla cod model and texture (referenced from the game, not shipped); a custom skin can replace it later. */
public class TalkingFishRenderer extends MobRenderer<TalkingFishEntity, LivingEntityRenderState, CodModel> {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/fish/cod.png");

    public TalkingFishRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CodModel(ctx.bakeLayer(ModelLayers.COD)), 0.3f);
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return TEXTURE;
    }

    @Override
    protected void setupRotations(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float scale) {
        super.setupRotations(state, poseStack, bodyRot, scale);
        // Same tail wiggle and out-of-water flop as a vanilla cod.
        poseStack.rotateDegrees(Axis.YP, 4.3f * Mth.sin(0.6f * state.ageInTicks));
        if (!state.isInWater) {
            poseStack.translate(0.1f, 0.1f, -0.1f);
            poseStack.rotateDegrees(Axis.ZP, 90.0f);
        }
    }
}
