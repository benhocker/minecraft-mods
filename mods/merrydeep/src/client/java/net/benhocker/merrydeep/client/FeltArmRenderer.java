package net.benhocker.merrydeep.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.FeltArmEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class FeltArmRenderer extends EntityRenderer<FeltArmEntity, FeltArmRenderer.State> {
    private static final Identifier TEXTURE = Merrydeep.id("textures/entity/felt_arm.png");
    /** Where the arm hinges, above the entity's feet, and how far short of your eyes the palm stops, in blocks. */
    private static final double SHOULDER = 19 / 16.0, SHORT = 1.55;
    private final FeltArmModel model;

    public static class State extends EntityRenderState {
        float yaw, aimYaw, aimPitch, age;
        /** In model pixels. */
        float reach;
        int life;
    }

    public FeltArmRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new FeltArmModel(context.bakeLayer(FeltArmModel.LAYER));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected boolean affectedByCulling(FeltArmEntity entity) {
        return false;   // the arm reaches well outside the entity's own box
    }

    @Override
    public void extractRenderState(FeltArmEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.yaw = entity.getYRot();
        state.age = entity.tickCount + partialTicks;
        state.life = FeltArmEntity.LIFE;
        Player player = entity.level().getNearestPlayer(entity, 16);
        if (player == null) return;
        Vec3 way = player.getEyePosition(partialTicks).subtract(0, 0.12, 0).subtract(entity.getX(), entity.getY() + SHOULDER, entity.getZ());
        state.aimYaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90f - state.yaw;
        state.aimPitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        state.reach = (float) Math.clamp((way.length() - SHORT) * 16, 6, 72);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - state.yaw);
        pose.scale(-1f, -1f, 1f);
        pose.translate(0f, -1.501f, 0f);
        nodes.submitModel(model, state, pose, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
        super.submit(state, pose, nodes, camera);
    }
}
