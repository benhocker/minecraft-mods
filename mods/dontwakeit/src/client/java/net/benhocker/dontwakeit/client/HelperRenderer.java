package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

/** Another player, as far as anybody can see: their own skin, whatever they're wearing and holding, and a name over their head. */
public class HelperRenderer extends HumanoidMobRenderer<HelperEntity, HelperRenderer.State, HumanoidModel<HelperRenderer.State>> {
    public static class State extends HumanoidRenderState {
        Identifier texture;
    }

    public HelperRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new), context.getEquipmentRenderer()));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HelperEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.texture = DontWakeIt.id("textures/entity/helper_" + entity.who() + (entity.isHollow() ? "_hollow" : "") + ".png");
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return state.texture;
    }
}
