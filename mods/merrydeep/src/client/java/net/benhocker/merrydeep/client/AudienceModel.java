package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A felt fish person: one stuffed body with button eyes, a comb of a fin, floppy side fins and little boots.
 * The boxes and texture offsets match tools/make_assets.py.
 */
public class AudienceModel extends EntityModel<AudienceRenderer.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Merrydeep.id("audience"), "main");
    private final ModelPart body;
    private final ModelPart pout;
    private final ModelPart tail;
    private final ModelPart rightArm;
    private final ModelPart leftArm;

    public AudienceModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.pout = body.getChild("pout");
        this.tail = body.getChild("tail");
        this.rightArm = body.getChild("right_arm");
        this.leftArm = body.getChild("left_arm");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, -14, -4, 10, 14, 8)
                .texOffs(36, 0).addBox(-0.5f, -19, -3, 1, 5, 9)         // comb
                .texOffs(0, 22).addBox(-6, -13, -5, 4, 4, 2)            // goggling button eyes, out at the sides
                .texOffs(0, 22).addBox(2, -13, -5, 4, 4, 2),
                PartPose.offset(0, 19, 0));
        body.addOrReplaceChild("pout", CubeListBuilder.create().texOffs(0, 28).addBox(-2.5f, -8.5f, -6, 5, 3, 2), PartPose.ZERO);
        body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 34).addBox(-5, -5, 0, 10, 7, 1), PartPose.offsetAndRotation(0, -1, 4, 0.9f, 0, 0));
        body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(14, 22).addBox(-4, 0, -0.5f, 4, 8, 1), PartPose.offset(-5, -8, 0));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(14, 22).mirror().addBox(0, 0, -0.5f, 4, 8, 1), PartPose.offset(5, -8, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(32, 26).addBox(-1.5f, 0, -2.5f, 3, 5, 4), PartPose.offset(-2.5f, 19, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(32, 26).addBox(-1.5f, 0, -2.5f, 3, 5, 4), PartPose.offset(2.5f, 19, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(AudienceRenderer.State state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        this.body.zRot = 0.05f * Mth.sin(t * 0.1f);
        this.tail.yRot = 0.35f * Mth.sin(t * 0.2f);
        this.leftArm.zRot = -0.3f - 0.08f * Mth.sin(t * 0.1f);
        // Up by the ear and side to side when someone's there; otherwise hanging.
        this.rightArm.zRot = state.waving ? 2.5f + 0.4f * Mth.sin(t * 0.45f) : 0.3f + 0.08f * Mth.sin(t * 0.1f);
        this.pout.visible = !state.face;   // the face has a mouth instead, drawn on
        if (state.face) {
            this.body.zRot = 0.09f * Mth.sin(t * 2.7f);
            this.rightArm.zRot = 2.2f + 0.2f * Mth.sin(t * 2.3f);
            this.leftArm.zRot = -2.2f + 0.2f * Mth.sin(t * 2.9f);
        }
    }
}
