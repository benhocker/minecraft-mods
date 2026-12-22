package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class PuppetRenderer extends MobRenderer<PuppetEntity, PuppetRenderer.State, PuppetModel> {
    private final Cast cast;

    public static class State extends LivingEntityRenderState {
        int variant, mood;
    }

    public PuppetRenderer(EntityRendererProvider.Context context, Cast cast) {
        super(context, new PuppetModel(context.bakeLayer(cast.layer), cast.pose), cast.shadow);
        this.cast = cast;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PuppetEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.variant = entity.getVariant();
        state.mood = entity.getMood();
        if (cast == Cast.WICK) state.lightCoords = LightCoordsUtil.FULL_BRIGHT;     // by their own lamp
    }

    @Override
    protected boolean affectedByCulling(PuppetEntity entity) {
        return cast != Cast.ROPE_THING && super.affectedByCulling(entity);     // its rope goes up out of sight
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return Merrydeep.id("textures/entity/" + cast.id + (cast == Cast.CUSTOMER ? "_" + Math.floorMod(state.variant, 3) : cast.smiles && ScareEffects.calm() ? "_off" : "") + ".png");
    }
}
