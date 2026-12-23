package net.benhocker.dontwakeit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.benhocker.dontwakeit.entity.PitEntity.Kind;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The two that walk on two legs: the given, who used to live in Lull, and the foreman, half as big again and with a sack on his head. */
public class PitRenderer extends HumanoidMobRenderer<PitEntity, PitRenderer.State, PitRenderer.Bent> {
    public static class State extends HumanoidRenderState {
        Identifier texture;
        boolean foreman, helpless;
    }

    static class Bent extends HumanoidModel<State> {
        Bent(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            float t = state.ageInTicks;
            if (state.foreman) {
                // Listening: the head goes from side to side, and one hand feels for the wall.
                head.yRot += state.helpless ? 0.5f * Mth.sin(t * 0.05f) : 0;
                head.zRot = 0.25f * Mth.sin(t * 0.037f);
                leftArm.xRot = -1.2f + 0.15f * Mth.sin(t * 0.08f);
            } else if (state.helpless) {
                // An arm across the eyes.
                leftArm.xRot = -2.1f + 0.06f * Mth.sin(t * 0.9f);
                leftArm.yRot = 0.7f;
                head.xRot = 0.5f;
            } else {
                head.zRot = 0.3f + 0.05f * Mth.sin(t * 0.06f);
                head.xRot += 0.25f;
                leftArm.xRot = leftArm.xRot * 0.4f + 0.15f;
            }
        }
    }

    public PitRenderer(EntityRendererProvider.Context context) {
        super(context, new Bent(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PitEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.foreman = entity.kind() == Kind.FOREMAN;
        state.helpless = entity.helpless();
        state.texture = DontWakeIt.id("textures/entity/" + (state.foreman ? "foreman" : "townsfolk_given_" + entity.face()) + ".png");
    }

    @Override
    protected void scale(State state, PoseStack pose) {
        super.scale(state, pose);
        if (state.foreman) pose.scale(1.25f, 1.2f, 1.25f);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return state.texture;
    }
}
