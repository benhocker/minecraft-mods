package net.benhocker.merrydeep.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Somebody in your skin, and a teal mail cap. */
public class UnderstudyRenderer extends MobRenderer<AudienceEntity, UnderstudyRenderer.State, HumanoidModel<UnderstudyRenderer.State>> {
    public static final ModelLayerLocation CAP = new ModelLayerLocation(Merrydeep.id("mail_cap"), "main");
    private static final Identifier CAP_TEXTURE = Merrydeep.id("textures/entity/mail_cap.png");
    private final HumanoidModel<State> wide, slim;

    /** Not the state players have: the game hands that one straight to its own player renderer, cap or no cap. */
    public static class State extends HumanoidRenderState {
        PlayerSkin skin;
    }

    public UnderstudyRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        this.wide = this.model;
        this.slim = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM));
        HumanoidModel<State> cap = new HumanoidModel<>(context.bakeLayer(CAP));
        addLayer(new RenderLayer<>(this) {
            @Override
            public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, State state, float yRot, float xRot) {
                coloredCutoutModelCopyLayerRender(cap, CAP_TEXTURE, pose, nodes, light, state, -1, 1);
            }
        });
    }

    /** A person with nothing but a cap: a crown, a badge and a peak. */
    public static LayerDefinition cap() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        var root = mesh.getRoot();
        for (String part : new String[] {"body", "right_arm", "left_arm", "right_leg", "left_leg"}) root.addOrReplaceChild(part, CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.75f, -9.5f, -4.75f, 9.5f, 4, 9.5f)
                .texOffs(0, 14).addBox(-4.5f, -6.2f, -8.5f, 9, 0.7f, 4)
                .texOffs(28, 14).addBox(-1.5f, -9, -5.3f, 3, 3, 0.6f), PartPose.ZERO).addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AudienceEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, this.itemModelResolver);
        var player = Minecraft.getInstance().player;
        state.skin = player == null ? DefaultPlayerSkin.getDefaultSkin() : player.getSkin();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        this.model = state.skin.model() == PlayerModelType.SLIM ? slim : wide;
        super.submit(state, pose, nodes, camera);
    }

    @Override
    protected void scale(State state, PoseStack pose) {
        pose.scale(0.9375f, 0.9375f, 0.9375f);     // the size players are drawn at
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return state.skin.body().texturePath();
    }
}
