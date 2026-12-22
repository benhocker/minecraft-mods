package net.benhocker.dontwakeit.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class MinerRenderer extends MobRenderer<MinerEntity, MinerRenderer.State, MinerModel> {
    private static final Identifier TEXTURE = DontWakeIt.id("textures/entity/miner.png");
    private static final RenderType GLOW = RenderTypes.eyes(DontWakeIt.id("textures/entity/miner_glow.png"));

    public static class State extends LivingEntityRenderState {
        MinerEntity.Mode mode = MinerEntity.Mode.WATCH;
        float stoop;
    }

    public MinerRenderer(EntityRendererProvider.Context context) {
        super(context, new MinerModel(), 0.4f);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, State state, float yaw, float pitch) {
                getParentModel().setupAnim(state);
                draw(getParentModel(), pose, nodes, RenderTypes.entityCutout(TEXTURE), light);
                draw(getParentModel(), pose, nodes.order(1), GLOW, LightCoordsUtil.FULL_BRIGHT);
            }
        });
    }

    /** Works out where everything is now, since the drawing itself happens later. */
    private static void draw(MinerModel model, PoseStack pose, OrderedSubmitNodeCollector nodes, RenderType how, int light) {
        List<Consumer<VertexConsumer>> parts = new ArrayList<>();
        model.draw(pose, (at, tube) -> {
            PoseStack.Pose here = at.last().copy();
            parts.add(buffer -> tube.draw(here, buffer, light));
        });
        nodes.submitCustomGeometry(pose, how, (ignored, buffer) -> parts.forEach(part -> part.accept(buffer)));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MinerEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.mode = entity.mode();
        state.stoop = entity.stoop(partialTicks);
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
        state.y = at.y - 2.38;       // his eyes level with yours
        state.z = at.z;
        state.bodyRot = camera.getViewYRot(partialTicks) + 180f;
        state.yRot = 0;
        state.xRot = 0;
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
    }

    /** There's a good deal more of him than of the box he walks about in. */
    @Override
    protected AABB getBoundingBoxForCulling(MinerEntity entity, float partialTicks) {
        return super.getBoundingBoxForCulling(entity, partialTicks).inflate(1.2);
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
