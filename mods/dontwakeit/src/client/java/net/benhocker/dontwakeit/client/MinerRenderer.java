package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class MinerRenderer extends MobRenderer<MinerEntity, MinerRenderer.State, MinerModel> {
    private static final Identifier TEXTURE = DontWakeIt.id("textures/entity/miner.png");
    private static final RenderType GLOW = RenderTypes.eyes(DontWakeIt.id("textures/entity/miner_glow.png"));

    public static class State extends LivingEntityRenderState {
        MinerEntity.Mode mode = MinerEntity.Mode.WATCH;
    }

    public MinerRenderer(EntityRendererProvider.Context context) {
        super(context, new MinerModel(context.bakeLayer(MinerModel.LAYER)), 0.4f);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MinerEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.mode = entity.mode();
        if (state.mode == MinerEntity.Mode.FACE) inYourFace(entity, state, partialTicks);
    }

    /** Drawn just ahead of the camera wherever it turns, nearer still if there's a wall. It rushes the last bit. */
    private static void inYourFace(MinerEntity entity, State state, float partialTicks) {
        Entity camera = Minecraft.getInstance().getCameraEntity();
        if (camera == null) return;
        Vec3 eye = camera.getEyePosition(partialTicks), look = camera.getViewVector(partialTicks);
        double distance = 0.95 + 0.5 * Math.max(0, 3 - entity.tickCount - partialTicks);
        HitResult wall = entity.level().clip(new ClipContext(eye, eye.add(look.scale(distance + 0.4)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, camera));
        if (wall.getType() != HitResult.Type.MISS) distance = Math.max(0.6, wall.getLocation().distanceTo(eye) - 0.4);
        Vec3 at = eye.add(look.scale(distance));
        state.x = at.x;
        state.y = at.y - 2.0;       // his eyes level with yours
        state.z = at.z;
        state.bodyRot = camera.getViewYRot(partialTicks) + 180f;
        state.yRot = 0;
        state.xRot = 0;
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
    }

    @Override
    protected boolean affectedByCulling(MinerEntity entity) {
        return entity.mode() != MinerEntity.Mode.FACE && super.affectedByCulling(entity);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return TEXTURE;
    }
}
