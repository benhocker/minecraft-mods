package net.benhocker.merrydeep.client;

import java.util.function.BiConsumer;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.entity.SetPieceEntity;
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

/** The big things that appear in a scare. The boxes and texture offsets match tools/make_assets.py. */
public class SetPieceModel extends EntityModel<SetPieceRenderer.State> {
    public static final ModelLayerLocation FACE = layer("wrong_house"), LEAVES = layer("wrong_house_door"), HAND = layer("pudding_hand"), SUN = layer("falling_sun"), SPOTLIGHT = layer("spotlight"),
            SANDBAG = layer("sandbag"), CUTOUT = layer("cutout");
    private final BiConsumer<ModelPart, SetPieceRenderer.State> pose;

    public SetPieceModel(ModelPart root, BiConsumer<ModelPart, SetPieceRenderer.State> pose) {
        super(root);
        this.pose = pose;
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Merrydeep.id(name), "main");
    }

    @Override
    public void setupAnim(SetPieceRenderer.State state) {
        super.setupAnim(state);
        pose.accept(root(), state);
    }

    // ---------------------------------------------------------------- the wrong house, at two units to a pixel

    /** A hole where the door was, and what's in it: a round felt cushion of a face with odd buttons for eyes. */
    public static LayerDefinition face() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("hole", CubeListBuilder.create().texOffs(0, 0).addBox(-20, -20, 0, 40, 40, 0), PartPose.offset(0, 4, 0));
        PartDefinition face = root.addOrReplaceChild("face", CubeListBuilder.create()
                .texOffs(80, 0).addBox(-18, -18, -8.05f, 36, 36, 0)
                .texOffs(84, 40).addBox(-17, -10, -8, 34, 20, 8)
                .texOffs(84, 68).addBox(-10, -17, -8, 20, 34, 8)
                .texOffs(0, 82).addBox(-14, -14, -8, 28, 28, 8), PartPose.offset(0, 4, 0));
        face.addOrReplaceChild("small_eye", CubeListBuilder.create().texOffs(140, 68).addBox(-4.5f, -4.5f, -2, 9, 9, 2), PartPose.offset(-7, -5, -8));
        face.addOrReplaceChild("big_eye", CubeListBuilder.create().texOffs(140, 80).addBox(-5.5f, -5.5f, -2, 11, 11, 2), PartPose.offset(7, -6, -8));
        return LayerDefinition.create(mesh, 176, 160);
    }

    static void poseFace(ModelPart root, SetPieceRenderer.State s) {
        float open = open(s.age);
        ModelPart face = root.getChild("face");
        root.getChild("hole").visible = face.visible = open > 0;
        face.z = -11 * open;
        face.xScale = face.yScale = 0.75f + 0.25f * open;
        face.zRot = 0.07f * Mth.sin(s.age * 2.3f);
        face.x = 0.5f * Mth.sin(s.age * 3.1f);
        face.getChild("small_eye").zRot = s.age * 0.5f;
        face.getChild("big_eye").zRot = -s.age * 0.35f;
    }

    /** The door itself, split down the middle. */
    public static LayerDefinition leaves() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("left", CubeListBuilder.create().texOffs(0, 0).addBox(0, -20, -1, 20, 40, 1), PartPose.offset(-20, 4, -0.2f));
        root.addOrReplaceChild("right", CubeListBuilder.create().texOffs(42, 0).addBox(-20, -20, -1, 20, 40, 1), PartPose.offset(20, 4, -0.2f));
        return LayerDefinition.create(mesh, 96, 48);
    }

    static void poseLeaves(ModelPart root, SetPieceRenderer.State s) {
        float swing = 1.75f * open(s.age);
        root.getChild("left").yRot = swing;
        root.getChild("right").yRot = -swing;
    }

    /** Open in two ticks, shut in the last three. */
    private static float open(float age) {
        return Math.min(Math.clamp(age / 2, 0, 1), Math.clamp((SetPieceEntity.DOOR_LIFE - age) / 3, 0, 1));
    }

    // ---------------------------------------------------------------- the pudding and the hand in it

    public static LayerDefinition hand() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeDeformation over = new CubeDeformation(0.3f);   // just covers the real one
        PartDefinition pudding = root.addOrReplaceChild("pudding", CubeListBuilder.create()
                .texOffs(0, 64).addBox(-5, -1, -5, 10, 1, 10, over)
                .texOffs(0, 75).addBox(-4, -4, -4, 8, 3, 8, over), PartPose.offset(0, 24, 0));
        pudding.addOrReplaceChild("lid", CubeListBuilder.create()
                .texOffs(32, 75).addBox(-3, -6, -3, 5, 2, 6, over)
                .texOffs(56, 64).addBox(2, -11, 0, 1, 8, 1, over), PartPose.ZERO);
        PartDefinition arm = root.addOrReplaceChild("arm", CubeListBuilder.create(), PartPose.offset(0, 21, 0));
        arm.addOrReplaceChild("sleeve", CubeListBuilder.create().texOffs(0, 38).addBox(-2, -2, -16, 4, 4, 16), PartPose.rotation(-Mth.HALF_PI, 0, 0));
        PartDefinition hand = arm.addOrReplaceChild("hand", CubeListBuilder.create().texOffs(40, 40).addBox(-4, -8, -1.5f, 8, 8, 3), PartPose.ZERO);
        CubeListBuilder finger = CubeListBuilder.create().texOffs(40, 51).addBox(-1.2f, -1.2f, -8, 2.4f, 2.4f, 8);
        for (int i = 0; i < 3; i++) hand.addOrReplaceChild("finger" + i, finger, PartPose.offset((i - 1) * 3.1f, -7.5f, 0));
        hand.addOrReplaceChild("finger3", finger, PartPose.offset(3.6f, -2.5f, 0));
        return LayerDefinition.create(mesh, 64, 96);
    }

    static void poseHand(ModelPart root, SetPieceRenderer.State s) {
        float t = s.age - s.detail;
        ModelPart pudding = root.getChild("pudding"), lid = pudding.getChild("lid"), arm = root.getChild("arm"), hand = arm.getChild("hand");
        float shake = t < 0 ? 0.04f + 0.1f * s.age / Math.max(1, s.detail) : 0.02f;
        pudding.zRot = shake * Mth.sin(s.age * 2.6f);
        pudding.xRot = shake * Mth.cos(s.age * 2.1f);
        float out = Math.min(Math.clamp(t / 3, 0, 1), Math.clamp((SetPieceEntity.HAND_LIFE - t) / 5, 0, 1));
        arm.visible = out > 0;
        lid.visible = out == 0;
        float reach = Math.max(0.5f, 27 * out);
        arm.yRot = s.toViewer;
        arm.xRot = 0.32f * out + 0.05f * Mth.sin(t * 0.9f);
        arm.zRot = 0.08f * Mth.sin(t * 0.7f);
        arm.getChild("sleeve").zScale = reach / 16;
        hand.y = -reach;
        hand.zRot = 0.2f * Mth.sin(t * 1.3f);
        for (int i = 0; i < 4; i++) {   // up and spread, then closing on you
            ModelPart finger = hand.getChild("finger" + i);
            float grab = 0.5f + 0.5f * Mth.sin(t * 0.9f + i * 0.5f);
            finger.xRot = -1.45f + 1.0f * grab;
            finger.yRot = i < 3 ? (1 - i) * 0.28f : -1.0f;
        }
    }

    // ---------------------------------------------------------------- the sun, coming down

    /** One flat sheet of plywood on two ropes, face down toward you. */
    public static LayerDefinition sun() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("disk", CubeListBuilder.create().texOffs(0, 0).addBox(-20, -20, -1, 40, 40, 2), PartPose.offset(0, 0, 0));
        for (int side = -1; side <= 1; side += 2) {
            root.addOrReplaceChild(side < 0 ? "left_rope" : "right_rope", CubeListBuilder.create().texOffs(88, 0).addBox(-0.5f, -200, 0, 1, 200, 1),
                    PartPose.offset(side * 10, -14, 3));
        }
        return LayerDefinition.create(mesh, 96, 208);
    }

    /** A pool of light on the floor, and the beam it comes down in: two sheets of dots, crossed. */
    public static LayerDefinition spotlight() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("pool", CubeListBuilder.create().texOffs(0, 0).addBox(-32, 0, -32, 64, 0, 64), PartPose.offset(0, 23.4f, 0));
        for (int i = 0; i < 2; i++) {
            root.addOrReplaceChild("beam" + i, CubeListBuilder.create().texOffs(0, 64).addBox(-32, -160, 0, 64, 160, 0), PartPose.offsetAndRotation(0, 24, 0, 0, i * Mth.HALF_PI, 0));
        }
        return LayerDefinition.create(mesh, 256, 256);
    }

    static void poseSpotlight(ModelPart root, SetPieceRenderer.State s) {
        root.getChild("pool").yRot = s.age * 0.02f;
    }

    // ---------------------------------------------------------------- behind the set, and in front of it

    /** A stage weight, with a face somebody painted on it. */
    public static LayerDefinition sandbag() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition bag = mesh.getRoot().addOrReplaceChild("swing", CubeListBuilder.create().texOffs(56, 0).addBox(-0.5f, -10, -0.5f, 1, 160, 1), PartPose.offset(0, -160, 0))
                .addOrReplaceChild("bag", CubeListBuilder.create().texOffs(0, 0).addBox(-7, 0, -5.5f, 14, 17, 11), PartPose.offset(0, 152, 0));
        bag.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(0, 30).addBox(-2.5f, -4, -2.5f, 5, 4, 5), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 164);
    }

    static void poseSandbag(ModelPart root, SetPieceRenderer.State s) {
        float t = s.age - SetPieceEntity.BAG_FALL, fall = Math.clamp(-t / SetPieceEntity.BAG_FALL, 0, 1), up = Math.clamp((t - 27) / 10, 0, 1);
        ModelPart swing = root.getChild("swing");
        swing.y = -160 - 170 * (fall + up * up) + (t > 0 ? 7 * Mth.sin(t * 1.4f) * (float) Math.exp(-t * 0.25) : 0);
        swing.xRot = t > 0 ? 0.035f * Mth.sin(t * 0.55f) : 0;      // at you, and back
        swing.getChild("bag").yRot = t > 0 ? 0.35f * Mth.sin(t * 0.4f) * (float) Math.exp(-t * 0.06) : 0;
    }

    /** One of those painted boards you put your face through. Somebody has. */
    public static LayerDefinition cutout() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition board = mesh.getRoot().addOrReplaceChild("board", CubeListBuilder.create().texOffs(0, 0).addBox(-14, -38, -0.5f, 28, 38, 1), PartPose.offset(0, 24, 0));
        board.addOrReplaceChild("face", CubeListBuilder.create().texOffs(0, 40).addBox(-5, -5, 0, 10, 10, 9), PartPose.offset(0, -26, 1));
        return LayerDefinition.create(mesh, 64, 64);
    }

    static void poseCutout(ModelPart root, SetPieceRenderer.State s) {
        float t = s.age, up = Math.clamp(t / 3, 0, 1), down = Math.clamp((t - SetPieceEntity.CUTOUT_LIFE + 5) / 4, 0, 1);
        ModelPart board = root.getChild("board"), face = board.getChild("face");
        // Flat on its back in the sand, and up like a spring.
        board.xRot = -Mth.HALF_PI * Math.max(1 - up, down) + (up == 1 ? 0.22f * Mth.sin(t * 1.5f) * (float) Math.exp(-(t - 3) * 0.3) : 0);
        face.z = 1 - 9 * Math.clamp((t - 6) / 3, 0, 1);
        face.zRot = 0.12f * Mth.sin(t * 1.9f);
    }

    /** Blocks above where it stops. */
    static float sunHeight(float age) {
        float fall = 1 - Math.clamp(age / SetPieceEntity.SUN_FALL, 0, 1), up = Math.clamp((age - SetPieceEntity.SUN_FALL - 22) / 16, 0, 1);
        float t = age - SetPieceEntity.SUN_FALL;
        float bounce = t > 0 && t < 22 ? 0.35f * Mth.sin(t * 1.3f) * (float) Math.exp(-t * 0.25) : 0;
        return 34 * (fall * (2 - fall) + up * up) + bounce;
    }

    static void poseSun(ModelPart root, SetPieceRenderer.State s) {
        ModelPart disk = root.getChild("disk");
        float t = Math.max(0, s.age - SetPieceEntity.SUN_FALL);
        disk.xRot = 0.3f;
        disk.zRot = 0.1f * Mth.sin(t * 0.8f) * (float) Math.exp(-t * 0.06);
    }
}
