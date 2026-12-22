package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * The mailbox with its flap hanging open, and the arm. The box is a hair bigger than the block's
 * model, so it covers it. The boxes and texture offsets match tools/make_assets.py.
 */
public class FeltArmModel extends EntityModel<FeltArmRenderer.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Merrydeep.id("felt_arm"), "main");
    private static final int SLEEVE = 16;
    private final ModelPart flap, arm, sleeve, hand;
    private final ModelPart[] fingers = new ModelPart[4];

    public FeltArmModel(ModelPart root) {
        super(root);
        this.flap = root.getChild("flap");
        this.arm = root.getChild("arm");
        this.sleeve = arm.getChild("sleeve");
        this.hand = arm.getChild("hand");
        for (int i = 0; i < 4; i++) fingers[i] = hand.getChild("finger" + i);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation over = new CubeDeformation(0.12f);
        root.addOrReplaceChild("box", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, -1, -6, 10, 12, 12, over)
                .texOffs(0, 24).addBox(-4, -3, -6, 8, 2, 12, over)
                .texOffs(56, 24).addBox(-1, 11, -1, 2, 13, 2, over), PartPose.ZERO);
        root.addOrReplaceChild("flap", CubeListBuilder.create().texOffs(44, 0).addBox(-4, -9, -1, 8, 9, 1), PartPose.offset(0, 10, -6.2f));
        PartDefinition arm = root.addOrReplaceChild("arm", CubeListBuilder.create(), PartPose.offset(0, 5, -3));
        arm.addOrReplaceChild("sleeve", CubeListBuilder.create().texOffs(0, 38).addBox(-2, -2, -SLEEVE, 4, 4, SLEEVE), PartPose.ZERO);
        PartDefinition hand = arm.addOrReplaceChild("hand", CubeListBuilder.create().texOffs(40, 40).addBox(-4, -4, -3, 8, 8, 3), PartPose.ZERO);
        // Three fingers across the top and a thumb underneath, each hinged where it meets the palm.
        CubeListBuilder finger = CubeListBuilder.create().texOffs(40, 51).addBox(-1.2f, -1.2f, -8, 2.4f, 2.4f, 8);
        for (int i = 0; i < 3; i++) hand.addOrReplaceChild("finger" + i, finger, PartPose.offset((i - 1) * 3.1f, -3, -2.5f));
        hand.addOrReplaceChild("finger3", finger, PartPose.offset(0, 3.4f, -2.5f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(FeltArmRenderer.State state) {
        super.setupAnim(state);
        float t = state.age;
        // Bangs open in two ticks, shut again in the last three.
        this.flap.xRot = 2.2f * Math.min(Math.clamp(t / 2, 0, 1), Math.clamp((state.life - t) / 3, 0, 1));
        float out = Math.min(Math.clamp((t - 1) / 3, 0, 1), Math.clamp((state.life - 4 - t) / 3, 0, 1));
        float reach = Math.max(0.5f, state.reach * out);
        this.arm.yRot = state.aimYaw * Mth.DEG_TO_RAD;
        this.arm.xRot = state.aimPitch * Mth.DEG_TO_RAD;
        this.sleeve.zScale = reach / SLEEVE;
        this.hand.z = -reach;
        this.hand.zRot = 0.12f * Mth.sin(t * 1.9f);
        this.hand.visible = out > 0;
        for (int i = 0; i < 4; i++) {   // spread wide, then snatching
            float grab = 0.5f + 0.5f * Mth.sin(t * 1.1f + i * 0.5f);
            this.fingers[i].xRot = (i < 3 ? -1 : 1) * (0.75f - 1.1f * grab);
            this.fingers[i].yRot = i < 3 ? (1 - i) * 0.5f : 0;
        }
    }
}
