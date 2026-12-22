package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

/** Ordinary people, in the shape of a player. What they're wearing depends on the time of day. */
public class TownsfolkRenderer extends HumanoidMobRenderer<TownsfolkEntity, TownsfolkRenderer.State, HumanoidModel<TownsfolkRenderer.State>> {
    public static class State extends HumanoidRenderState {
        Identifier texture;
    }

    public TownsfolkRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TownsfolkEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.texture = DontWakeIt.id("textures/entity/townsfolk_" + entity.look().name().toLowerCase(java.util.Locale.ROOT) + "_" + entity.face() + ".png");
        if (entity.look() == TownsfolkEntity.Look.GIVEN) state.xRot = 18;       // heads down, eyes up
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return state.texture;
    }
}
