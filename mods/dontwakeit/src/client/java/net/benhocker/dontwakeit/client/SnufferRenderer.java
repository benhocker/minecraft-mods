package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Something the size of a cat, on six bent legs, mostly mouth, with all the light it's eaten showing between its teeth and through its back. The boxes match tools/make_assets.py. */
public class SnufferRenderer extends MobRenderer<PitEntity, SnufferRenderer.State, SnufferRenderer.Body> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(DontWakeIt.id("snuffer"), "main");
    private static final Identifier TEXTURE = DontWakeIt.id("textures/entity/snuffer.png");
    private static final RenderType GLOW = RenderTypes.eyes(DontWakeIt.id("textures/entity/snuffer_glow.png"));

    public static class State extends LivingEntityRenderState {
        boolean chewing;
    }

    static class Body extends EntityModel<State> {
        private final ModelPart body, head, jaw;
        private final ModelPart[] legs = new ModelPart[6];

        Body(ModelPart root) {
            super(root);
            body = root.getChild("body");
            head = root.getChild("head");
            jaw = head.getChild("jaw");
            for (int i = 0; i < 6; i++) legs[i] = root.getChild("leg" + i);
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            float t = state.ageInTicks, walk = state.walkAnimationPos * 1.6f, stride = Math.min(1, state.walkAnimationSpeed * 1.6f);
            head.yRot = state.yRot * Mth.DEG_TO_RAD * 0.7f;
            head.xRot = state.chewing ? 0.35f : -0.1f;
            jaw.xRot = state.chewing ? 0.3f + 0.3f * Mth.sin(t * 1.3f) : 0.35f + 0.12f * Mth.sin(t * 0.35f);
            body.yScale = 1 + 0.04f * Mth.sin(t * 0.2f);
            for (int i = 0; i < 6; i++) {
                int side = i % 2 == 0 ? -1 : 1;
                float phase = walk + (i / 2 + i % 2) * Mth.PI;
                legs[i].yRot = -side * (i / 2 - 1) * 0.55f + 0.5f * Mth.cos(phase) * stride;
                legs[i].zRot = -side * (0.35f + 0.35f * Math.max(0, Mth.sin(phase)) * stride);
            }
        }
    }

    public SnufferRenderer(EntityRendererProvider.Context context) {
        super(context, new Body(context.bakeLayer(LAYER)), 0.35f);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -3, -1, 8, 5, 10), PartPose.offset(0, 19, 0));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 16).addBox(-4.5f, -4, -6, 9, 4, 6), PartPose.offset(0, 19.5f, -1));
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(0, 27).addBox(-4, 0, -6, 8, 2, 6), PartPose.offset(0, 0, 0));
        for (int i = 0; i < 6; i++) {
            int side = i % 2 == 0 ? -1 : 1;
            // Out from the body and then straight down.
            root.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(37, 0).addBox(side < 0 ? -7 : 0, -0.5f, -0.5f, 7, 1, 1).texOffs(37, 3).addBox(side < 0 ? -7.5f : 6.5f, -0.5f, -0.5f, 1, 7, 1),
                    PartPose.offset(side * 3.5f, 20, 1 + 3 * (i / 2)));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PitEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.chewing = entity.helpless();
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return TEXTURE;
    }
}
