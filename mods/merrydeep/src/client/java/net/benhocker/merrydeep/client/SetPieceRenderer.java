package net.benhocker.merrydeep.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.SetPieceEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/** Draws whichever set piece it is, at its own size. */
public class SetPieceRenderer extends EntityRenderer<SetPieceEntity, SetPieceRenderer.State> {
    /** The doors' colors, in the order of the houses, to go over a pale texture. */
    private static final int[] DOORS = {0xFFEC4E54, 0xFFFFDC4E, 0xFFFF9E42, 0xFF9668DE, 0xFF60C4F4, 0xFF5470E0};
    private static final float HOUSE_SIZE = 2, SUN_SIZE = 2.4f;
    /** The middle of the stopped sun, above the player's feet, in blocks. */
    private static final float SUN_MIDDLE = 4.9f;
    private final SetPieceModel face, leaves, hand, sun, spotlight, sandbag, cutout;

    public static class State extends EntityRenderState {
        EntityType<?> type;
        float yaw, age, toViewer;
        int detail;
    }

    public SetPieceRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.face = new SetPieceModel(context.bakeLayer(SetPieceModel.FACE), SetPieceModel::poseFace);
        this.leaves = new SetPieceModel(context.bakeLayer(SetPieceModel.LEAVES), SetPieceModel::poseLeaves);
        this.hand = new SetPieceModel(context.bakeLayer(SetPieceModel.HAND), SetPieceModel::poseHand);
        this.sun = new SetPieceModel(context.bakeLayer(SetPieceModel.SUN), SetPieceModel::poseSun);
        this.spotlight = new SetPieceModel(context.bakeLayer(SetPieceModel.SPOTLIGHT), SetPieceModel::poseSpotlight);
        this.sandbag = new SetPieceModel(context.bakeLayer(SetPieceModel.SANDBAG), SetPieceModel::poseSandbag);
        this.cutout = new SetPieceModel(context.bakeLayer(SetPieceModel.CUTOUT), SetPieceModel::poseCutout);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected boolean affectedByCulling(SetPieceEntity entity) {
        return false;   // all of them are bigger than the entity's own box
    }

    @Override
    public void extractRenderState(SetPieceEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.type = entity.getType();
        state.yaw = entity.getYRot();
        state.age = entity.tickCount + partialTicks;
        state.detail = entity.detail();
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null) return;
        // The model faces north at yaw 180; this is how far to turn the arm on it to face the viewer.
        double way = Math.atan2(viewer.getZ() - entity.getZ(), viewer.getX() - entity.getX()) - Math.PI / 2;
        state.toViewer = (float) (way - Math.toRadians(state.yaw));
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180f - state.yaw);
        if (state.type == Merrydeep.WRONG_HOUSE) {
            pose.scale(-HOUSE_SIZE, -HOUSE_SIZE, HOUSE_SIZE);
            pose.translate(0f, -1.501f, 0f);
            draw(face, state, pose, nodes, "wrong_house", LightCoordsUtil.FULL_BRIGHT, -1);
            draw(leaves, state, pose, nodes, "wrong_house_door", state.lightCoords, DOORS[Math.floorMod(state.detail, DOORS.length)]);
        } else if (state.type == Merrydeep.PUDDING_HAND) {
            pose.scale(-1f, -1f, 1f);
            pose.translate(0f, -1.501f, 0f);
            draw(hand, state, pose, nodes, "pudding_hand", state.lightCoords, -1);
        } else if (state.type == Merrydeep.SPOTLIGHT) {
            pose.scale(-1f, -1f, 1f);
            pose.translate(0f, -1.501f, 0f);
            pose.last().normal().rotationX(Mth.HALF_PI);
            draw(spotlight, state, pose, nodes, "spotlight", LightCoordsUtil.FULL_BRIGHT, -1);
        } else if (state.type == Merrydeep.SANDBAG || state.type == Merrydeep.CUTOUT) {
            boolean bag = state.type == Merrydeep.SANDBAG;
            pose.scale(-1f, -1f, 1f);
            pose.translate(0f, -1.501f, 0f);
            draw(bag ? sandbag : cutout, state, pose, nodes, bag ? "sandbag" : "cutout", LightCoordsUtil.FULL_BRIGHT, -1);
        } else {
            pose.translate(0f, SUN_MIDDLE + SetPieceModel.sunHeight(state.age), 0f);
            pose.scale(-SUN_SIZE, -SUN_SIZE, SUN_SIZE);
            // Lit as if it faced up: from below, ordinary shading turns it brown.
            pose.last().normal().rotationX(Mth.HALF_PI);
            draw(sun, state, pose, nodes, "falling_sun", LightCoordsUtil.FULL_BRIGHT, -1);
        }
        pose.popPose();
        super.submit(state, pose, nodes, camera);
    }

    private static void draw(SetPieceModel model, State state, PoseStack pose, SubmitNodeCollector nodes, String texture, int light, int tint) {
        Identifier id = Merrydeep.id("textures/entity/" + texture + ".png");
        nodes.submitModel(model, state, pose, RenderTypes.entityCutout(id), light, OverlayTexture.NO_OVERLAY, tint, null, state.outlineColor);
    }
}
