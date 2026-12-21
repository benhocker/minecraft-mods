package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class AudienceRenderer extends MobRenderer<AudienceEntity, AudienceRenderer.State, AudienceModel> {
    /** How close you have to be for them to wave, in blocks. */
    private static final double WAVE_RANGE = 9;

    public static class State extends LivingEntityRenderState {
        int variant;
        boolean waving;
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
        state.waving = entity.level().getNearestPlayer(entity, WAVE_RANGE) != null;
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return Merrydeep.id("textures/entity/audience_" + state.variant + ".png");
    }
}
