package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.entity.MinerEntity.Mode;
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
 * The lost miner: too tall and too thin, a hard hat with a lamp on it, a jaw that hangs too low, a pick in one hand and a
 * lantern in the other. The boxes and texture offsets match tools/make_assets.py.
 */
public class MinerModel extends EntityModel<MinerRenderer.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(DontWakeIt.id("miner"), "main");
    private final ModelPart body, head, jaw, rightArm, leftArm, rightLeg, leftLeg, pick, lantern;

    public MinerModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        rightArm = body.getChild("right_arm");
        leftArm = body.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        pick = rightArm.getChild("pick");
        lantern = leftArm.getChild("lantern");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 40).addBox(-4.5f, -15, -2.5f, 9, 15, 5)
                .texOffs(0, 62).addBox(-5, -5, -3, 10, 8, 6), PartPose.offset(0, 9, 0));        // coat tails
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8)
                .texOffs(36, 0).addBox(-4.5f, -10.5f, -4.5f, 9, 4, 9)                               // hat
                .texOffs(36, 14).addBox(-5.5f, -6.6f, -6.5f, 11, 1, 12)                              // its brim
                .texOffs(74, 0).addBox(-1.5f, -10, -6, 3, 3, 2), PartPose.offset(0, -15, 0));       // its lamp
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(0, 20).addBox(-3.5f, 0, -7, 7, 3, 7), PartPose.offset(0, -0.5f, 3));
        PartDefinition right = body.addOrReplaceChild("right_arm", arm(false), PartPose.offset(-5, -13.5f, 0));
        PartDefinition left = body.addOrReplaceChild("left_arm", arm(true), PartPose.offset(5, -13.5f, 0));
        right.addOrReplaceChild("pick", CubeListBuilder.create()
                .texOffs(90, 0).addBox(-0.5f, -3, -0.5f, 1, 17, 1)
                .texOffs(74, 8).addBox(-0.5f, 12, -8, 1, 2, 16), PartPose.offset(-1.5f, 16, 0));
        left.addOrReplaceChild("lantern", CubeListBuilder.create()
                .texOffs(96, 0).addBox(-2, 1, -2, 4, 6, 4)
                .texOffs(96, 12).addBox(-1.5f, -1, -0.5f, 3, 2, 1), PartPose.offset(1.5f, 17, 0));
        root.addOrReplaceChild("right_leg", leg(false), PartPose.offset(-2.4f, 9, 0));
        root.addOrReplaceChild("left_leg", leg(true), PartPose.offset(2.4f, 9, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static CubeListBuilder arm(boolean left) {
        return CubeListBuilder.create().texOffs(40, 40).mirror(left).addBox(left ? 0 : -3, -1.5f, -1.5f, 3, 18, 3);
    }

    private static CubeListBuilder leg(boolean left) {
        return CubeListBuilder.create().texOffs(56, 40).mirror(left).addBox(-2, 0, -2, 4, 15, 4);
    }

    @Override
    public void setupAnim(MinerRenderer.State state) {
        super.setupAnim(state);
        float t = state.ageInTicks, walk = state.walkAnimationPos * 0.6f, stride = Math.min(1, state.walkAnimationSpeed);
        boolean hunting = state.mode == Mode.HUNT, kneeling = state.mode == Mode.KNEEL, face = state.mode == Mode.FACE;
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.xRot = state.xRot * Mth.DEG_TO_RAD;
        head.zRot = 0.22f + 0.03f * Mth.sin(t * 0.05f);        // his neck isn't right
        jaw.xRot = hunting ? 0.55f + 0.1f * Mth.sin(t * 0.9f) : face ? 0.75f + 0.12f * Mth.sin(t * 2.2f) : 0.16f;
        body.xRot = hunting ? 0.28f : 0.06f;
        rightLeg.xRot = Mth.cos(walk) * 1.1f * stride;
        leftLeg.xRot = -Mth.cos(walk) * 1.1f * stride;
        rightArm.zRot = 0.07f;
        leftArm.zRot = -0.07f;
        rightArm.xRot = -Mth.cos(walk) * 0.4f * stride - body.xRot;
        leftArm.xRot = Mth.cos(walk) * 0.4f * stride - body.xRot;
        if (hunting) {
            rightArm.xRot = -2.5f + 0.15f * Mth.sin(t * 0.4f);  // the pick, up
            leftArm.xRot = -1.35f + 0.08f * Mth.sin(t * 0.5f);  // the lamp, held out to see you by
            head.xRot -= body.xRot;
        }
        if (kneeling) {
            body.y += 8;
            body.xRot = 0.55f + 0.03f * Mth.sin(t * 0.35f);
            head.xRot = 0.6f + 0.06f * Mth.sin(t * 0.35f);
            head.yRot = 0;
            rightLeg.y += 8;
            leftLeg.y += 8;
            rightLeg.xRot = leftLeg.xRot = 1.5f;
            rightArm.xRot = leftArm.xRot = -1.2f;
            rightArm.zRot = -0.35f;
            leftArm.zRot = 0.35f;
        }
        if (face) rightArm.xRot = leftArm.xRot = -2.2f;
        pick.visible = !kneeling && !face;
        lantern.visible = !kneeling && !face;
        pick.xRot = hunting ? -1.3f : 0.1f;
        lantern.xRot = -leftArm.xRot - body.xRot;               // it always hangs straight down
    }
}
