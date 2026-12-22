package net.benhocker.dontwakeit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.EyeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;

/** One eye, three blocks across, with rock for lids. The boxes and texture offsets match tools/make_assets.py. */
public class EyeRenderer extends EntityRenderer<EyeEntity, EyeRenderer.State> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(DontWakeIt.id("eye"), "main");
    private static final Identifier TEXTURE = DontWakeIt.id("textures/entity/eye.png");
    private final Eye model;

    public static class State extends EntityRenderState {
        float yaw, open, lookX, lookY;
    }

    private static class Eye extends EntityModel<State> {
        private final ModelPart pupil, top, bottom;

        Eye(ModelPart root) {
            super(root);
            pupil = root.getChild("pupil");
            top = root.getChild("top");
            bottom = root.getChild("bottom");
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            pupil.x = state.lookX * 9;
            pupil.y = -state.lookY * 7;
            pupil.xScale = 1.4f - 0.5f * state.open;        // it narrows as it wakes
            top.y = -24 - 19 * state.open;
            bottom.y = 24 + 19 * state.open;
        }
    }

    public EyeRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new Eye(context.bakeLayer(LAYER));
    }

    /** Everything's measured from the middle of the eye. Each lid is as tall as half the eye, and slides behind the rock. */
    static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("ball", CubeListBuilder.create().texOffs(0, 0).addBox(-24, -24, 0, 48, 48, 1), PartPose.ZERO);
        root.addOrReplaceChild("pupil", CubeListBuilder.create().texOffs(100, 0).addBox(-4, -15, -0.6f, 8, 30, 1), PartPose.ZERO);
        root.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 50).addBox(-24, 0, -1.4f, 48, 24, 1), PartPose.ZERO);
        root.addOrReplaceChild("bottom", CubeListBuilder.create().texOffs(0, 76).addBox(-24, -24, -1.4f, 48, 24, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(EyeEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.yaw = entity.getYRot();
        state.open = EyeEntity.open(entity.tickCount + partialTicks);
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null) return;
        double way = Math.toRadians(state.yaw), dx = viewer.getX() - entity.getX(), dz = viewer.getZ() - entity.getZ();
        double side = dx * Math.cos(way) + dz * Math.sin(way), ahead = Math.max(0.5, -dx * Math.sin(way) + dz * Math.cos(way));
        state.lookX = (float) Math.clamp(side / ahead, -1, 1);
        state.lookY = (float) Math.clamp((viewer.getEyeY() - entity.getY() - 1.5) / ahead, -1, 1);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0, 1.5f, 0);
        pose.rotateDegrees(Axis.YP, 180f - state.yaw);
        pose.scale(-1, -1, 1);
        nodes.submitModel(model, state, pose, RenderTypes.entityCutout(TEXTURE), state.open > 0 ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        pose.popPose();
        super.submit(state, pose, nodes, camera);
    }
}
