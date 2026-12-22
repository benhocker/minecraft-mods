package net.benhocker.merrydeep.client;

import java.util.function.BiConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;

/** A cast member's model; {@link Cast} says what it's made of and how it moves. */
public class PuppetModel extends EntityModel<PuppetRenderer.State> {
    private final BiConsumer<ModelPart, PuppetRenderer.State> pose;

    public PuppetModel(ModelPart root, BiConsumer<ModelPart, PuppetRenderer.State> pose) {
        super(root);
        this.pose = pose;
    }

    @Override
    public void setupAnim(PuppetRenderer.State state) {
        super.setupAnim(state);
        pose.accept(root(), state);
    }
}
