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
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/**
 * Nan Dollop: a round manatee sitting up on her tail, in an apron, with a mixing bowl for a hat and
 * spoons stuck in it. The boxes and texture offsets match tools/make_assets.py.
 */
public class NanModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Merrydeep.id("nan_dollop"), "main");
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightFlipper;
    private final ModelPart leftFlipper;

    public NanModel(ModelPart root) {
        super(root);
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.rightFlipper = root.getChild("right_flipper");
        this.leftFlipper = root.getChild("left_flipper");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-8, -20, -7, 16, 20, 14)          // belly
                .texOffs(60, 0).addBox(-6, -23, -5, 12, 3, 10)          // shoulders
                .texOffs(0, 34).addBox(-7, -16, -8, 14, 14, 1),         // apron
                PartPose.offset(0, 23, 0));
        body.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(46, 34).addBox(-6, -2, 0, 12, 3, 12), PartPose.offset(0, 0, 6));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 52).addBox(-6, -10, -6, 12, 10, 11)
                .texOffs(46, 52).addBox(-5, -5, -10, 10, 5, 4),         // muzzle
                PartPose.offset(0, 0, 0));
        head.addOrReplaceChild("bowl", CubeListBuilder.create()
                .texOffs(0, 73).addBox(-5, -14, -5, 10, 4, 10)
                .texOffs(40, 73).addBox(-6, -11, -6, 12, 1, 12), PartPose.ZERO);
        float[][] spoons = {{-4, -0.35f}, {-1.5f, -0.1f}, {1.5f, 0.15f}, {4, 0.4f}};
        for (int i = 0; i < spoons.length; i++) {
            head.addOrReplaceChild("spoon" + i, spoon(), PartPose.offsetAndRotation(spoons[i][0], -13, i % 2 * 3 - 1, 0, 0, spoons[i][1]));
        }
        PartDefinition right = root.addOrReplaceChild("right_flipper", flipper(false), PartPose.offset(-7.5f, 3, 0));
        root.addOrReplaceChild("left_flipper", flipper(true), PartPose.offset(7.5f, 3, 0));
        right.addOrReplaceChild("spoon", spoon(), PartPose.offsetAndRotation(-1.5f, 11, -2, 1.2f, 0, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static CubeListBuilder spoon() {
        return CubeListBuilder.create()
                .texOffs(96, 52).addBox(-0.5f, -7, -0.5f, 1, 7, 1)
                .texOffs(102, 52).addBox(-1.5f, -11, -0.5f, 3, 4, 1);
    }

    private static CubeListBuilder flipper(boolean left) {
        return CubeListBuilder.create().texOffs(76, 52).mirror(left).addBox(left ? 0 : -3, 0, -3, 3, 12, 6);
    }

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
        this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
        this.head.zRot = 0.05f * Mth.sin(t * 0.06f);
        this.body.zRot = 0.03f * Mth.sin(t * 0.06f + 1);
        this.rightFlipper.zRot = 0.25f + 0.08f * Mth.sin(t * 0.09f);
        this.rightFlipper.xRot = -0.9f + 0.15f * Mth.sin(t * 0.12f);     // stirring
        this.leftFlipper.zRot = -0.25f - 0.08f * Mth.sin(t * 0.09f);
    }
}
