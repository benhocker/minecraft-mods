package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class AudienceRenderer extends MobRenderer<AudienceEntity, AudienceRenderer.State, AudienceModel> {
    /** How close you have to be for them to wave, in blocks. */
    private static final double WAVE_RANGE = 9;

    public static class State extends LivingEntityRenderState {
        int variant;
        boolean waving;
        boolean face;
    }

    public AudienceRenderer(EntityRendererProvider.Context context) {
        super(context, new AudienceModel(context.bakeLayer(AudienceModel.LAYER)), 0.4f);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AudienceEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.variant = Math.floorMod(entity.getVariant(), AudienceEntity.VARIANTS);
        state.waving = entity.level().getNearestPlayer(entity, WAVE_RANGE) != null && !ScareEffects.calm();
        state.face = entity.getType() == Merrydeep.AUDIENCE_FACE;
        if (state.face) {
            inYourFace(entity, state, partialTicks);
            return;
        }
        if (entity.getMood() == AudienceEntity.Mood.CALM) {
            entity.stoppedAt = -1;
            return;
        }
        // Stopped dead, arm still in the air.
        if (entity.stoppedAt < 0) entity.stoppedAt = state.ageInTicks;
        state.ageInTicks = entity.stoppedAt;
        if (entity.getMood() == AudienceEntity.Mood.STARING) state.bodyRot = entity.getYHeadRot();
    }

    /** Drawn just ahead of the camera wherever it turns, nearer still if there's a wall. It rushes the last bit. */
    private static void inYourFace(AudienceEntity entity, State state, float partialTicks) {
        Entity camera = Minecraft.getInstance().getCameraEntity();
        if (camera == null) return;
        Vec3 eye = camera.getEyePosition(partialTicks), look = camera.getViewVector(partialTicks);
        double distance = 1.15 + 0.5 * Math.max(0, 3 - entity.tickCount - partialTicks);
        HitResult wall = entity.level().clip(new ClipContext(eye, eye.add(look.scale(distance + 0.4)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, camera));
        if (wall.getType() != HitResult.Type.MISS) distance = Math.max(0.6, wall.getLocation().distanceTo(eye) - 0.4);
        Vec3 at = eye.add(look.scale(distance));
        state.x = at.x;
        state.y = at.y - 0.74;   // eyes and mouth level with yours
        state.z = at.z;
        state.bodyRot = camera.getViewYRot(partialTicks) + 180f;
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    public boolean shouldRender(AudienceEntity entity, Frustum frustum, double x, double y, double z, float partialTicks) {
        return entity.getMood() != AudienceEntity.Mood.HIDDEN && super.shouldRender(entity, frustum, x, y, z, partialTicks);
    }

    @Override
    protected boolean affectedByCulling(AudienceEntity entity) {
        return entity.getType() != Merrydeep.AUDIENCE_FACE && super.affectedByCulling(entity);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return Merrydeep.id("textures/entity/audience_" + (state.face ? "face_" : "") + state.variant + ".png");
    }
}
