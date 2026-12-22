package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.NanEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class NanRenderer extends MobRenderer<NanEntity, LivingEntityRenderState, NanModel> {
    private static final Identifier TEXTURE = Merrydeep.id("textures/entity/nan_dollop.png"), OFF = Merrydeep.id("textures/entity/nan_dollop_off.png");

    public NanRenderer(EntityRendererProvider.Context context) {
        super(context, new NanModel(context.bakeLayer(NanModel.LAYER)), 0.8f);
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return ScareEffects.calm() ? OFF : TEXTURE;
    }
}
