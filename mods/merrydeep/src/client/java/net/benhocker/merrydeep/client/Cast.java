package net.benhocker.merrydeep.client;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.client.PuppetRenderer.State;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;

/** Everyone from the other three errands. The boxes and texture offsets match tools/make_assets.py. */
public enum Cast {
    COCO(Merrydeep.COCO, "coco_plume", 0.5f, 128, 48, Cast::coco, Cast::poseCoco),
    THIMBLE(Merrydeep.THIMBLE, "mr_thimble", 0.35f, 64, 48, Cast::thimble, Cast::poseThimble),
    GALE(Merrydeep.GALE, "gale_flatly", 0.6f, 128, 40, Cast::gale, Cast::poseGale),
    CUSTOMER(Merrydeep.CUSTOMER, "customer", 0.5f, 128, 64, Cast::customer, Cast::poseCustomer),
    CLOCK(Merrydeep.RUNAWAY_CLOCK, "runaway_clock", 0.35f, 64, 32, Cast::clock, Cast::poseClock),
    LAST_CARRIER(Merrydeep.LAST_CARRIER, "last_carrier", 0.5f, 64, 64, Cast::carrier, Cast::poseCarrier),
    ROPE_THING(Merrydeep.ROPE_THING, "rope_thing", 0f, 64, 64, Cast::ropeThing, Cast::poseRopeThing),
    WICK(Merrydeep.WICK, "wick", 0.5f, 128, 64, Cast::wick, Cast::poseWick);

    /** Has a second face, for afterwards. */
    final boolean smiles;
    final EntityType<PuppetEntity> type;
    final String id;
    final float shadow;
    final ModelLayerLocation layer;
    final BiConsumer<ModelPart, State> pose;
    private final int width, height;
    private final Consumer<PartDefinition> parts;

    Cast(EntityType<PuppetEntity> type, String id, float shadow, int width, int height, Consumer<PartDefinition> parts, BiConsumer<ModelPart, State> pose) {
        this.type = type;
        this.smiles = type == Merrydeep.COCO || type == Merrydeep.THIMBLE || type == Merrydeep.GALE;
        this.id = id;
        this.shadow = shadow;
        this.layer = new ModelLayerLocation(Merrydeep.id(id), "main");
        this.width = width;
        this.height = height;
        this.parts = parts;
        this.pose = pose;
    }

    LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        parts.accept(mesh.getRoot());
        return LayerDefinition.create(mesh, width, height);
    }

    private static CubeListBuilder box(int u, int v, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d);
    }

    private static void look(ModelPart head, State s, float how) {
        head.yRot = s.yRot * Mth.DEG_TO_RAD * how;
        head.xRot = s.xRot * Mth.DEG_TO_RAD * how;
    }

    // ---------------------------------------------------------------- Coco Plume: a feather-duster worm in a striped tube

    private static final int PLUMES = 10;

    private static void coco(PartDefinition root) {
        root.addOrReplaceChild("tube", box(0, 0, -5, 0, -5, 10, 16, 10).texOffs(40, 0).addBox(-6, -1.5f, -6, 12, 2, 12), PartPose.offset(0, 8, 0));
        PartDefinition body = root.addOrReplaceChild("body", box(88, 0, -2.5f, -8, -2.5f, 5, 10, 5), PartPose.offset(0, 8, 0));
        PartDefinition head = body.addOrReplaceChild("head", box(0, 26, -4, -8, -4, 8, 8, 8), PartPose.offset(0, -7, 0));
        for (int i = 0; i < PLUMES; i++) {
            float a = Mth.TWO_PI * i / PLUMES;
            head.addOrReplaceChild("plume" + i, box(i % 2 == 0 ? 32 : 44, 26, -2.5f, -14, -0.5f, 5, 14, 1),
                    PartPose.offsetAndRotation(3 * Mth.sin(a), -6.5f, 3 * Mth.cos(a), 0, a, 0));
        }
        body.addOrReplaceChild("right_arm", box(56, 26, -1, 0, -1, 2, 9, 2).texOffs(64, 26).addBox(-0.5f, 8, -5, 1, 2, 5), PartPose.offset(-3.5f, -5, 0));
        body.addOrReplaceChild("left_arm", box(56, 26, -1, 0, -1, 2, 9, 2).texOffs(76, 26).addBox(-0.5f, 7, -4, 1, 4, 4), PartPose.offset(3.5f, -5, 0));
    }

    private static void poseCoco(ModelPart root, State s) {
        float t = s.ageInTicks;
        ModelPart body = root.getChild("body"), head = body.getChild("head");
        body.y = 8 + 0.6f * Mth.sin(t * 0.14f);
        body.zRot = 0.06f * Mth.sin(t * 0.11f);
        look(head, s, 1);
        head.zRot = 0.12f * Mth.sin(t * 0.17f);            // she never stops talking
        head.xRot += 0.06f * Mth.sin(t * 0.7f);
        for (int i = 0; i < PLUMES; i++) {
            ModelPart plume = head.getChild("plume" + i);
            plume.xRot = -(0.62f + 0.1f * Mth.sin(t * 0.12f + i * 1.3f));
        }
        body.getChild("right_arm").xRot = -1.1f + 0.35f * Mth.sin(t * 0.5f);     // snipping
        body.getChild("right_arm").zRot = 0.3f;
        body.getChild("left_arm").xRot = -0.9f + 0.25f * Mth.sin(t * 0.23f);
        body.getChild("left_arm").zRot = -0.4f;
    }

    // ---------------------------------------------------------------- Mr. Thimble: a mantis shrimp, all fists

    private static void thimble(PartDefinition root) {
        PartDefinition body = root.addOrReplaceChild("body", box(0, 0, -3, -6, -2.5f, 6, 6, 5), PartPose.offset(0, 20.5f, 0));
        PartDefinition head = body.addOrReplaceChild("head", box(22, 0, -3, -4, -2.5f, 6, 4, 5).texOffs(24, 24).addBox(-2, -8, -2, 4, 4, 4), PartPose.offset(0, -6, 0));
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "right" : "left";
            head.addOrReplaceChild(name + "_eye", box(56, 0, -0.5f, -2, -0.5f, 1, 2, 1).texOffs(44, 0).addBox(-1.5f, -5, -1.5f, 3, 3, 3), PartPose.offset(side * 3f, -2.5f, -1));
            PartDefinition arm = body.addOrReplaceChild(name + "_arm", box(0, 11, -1, 0, -1, 2, 5, 2), PartPose.offset(side * 4, -5, -1));
            arm.addOrReplaceChild("fist", box(8, 11, -2, -2, -2, 4, 4, 4), PartPose.offset(0, 5.5f, 0));
            for (int i = 0; i < 2; i++) root.addOrReplaceChild(name + "_leg" + i, box(48, 11, -0.5f, 0, -0.5f, 1, 4, 1), PartPose.offset(side * 2, 20, i * 3 - 1.5f));
        }
        PartDefinition tail = body.addOrReplaceChild("tail", box(24, 11, -2.5f, -1.5f, 0, 5, 3, 7), PartPose.offset(0, -2, 2));
        tail.addOrReplaceChild("fan", box(0, 24, -3.5f, -0.5f, 0, 7, 1, 4), PartPose.offset(0, 0, 6.5f));
    }

    private static void poseThimble(ModelPart root, State s) {
        float t = s.ageInTicks;
        ModelPart body = root.getChild("body"), head = body.getChild("head"), tail = body.getChild("tail");
        look(head, s, 1);
        float rage = Math.max(0, Mth.sin(t * 0.05f));      // comes over him in waves
        body.y = 20.5f - Math.abs(Mth.sin(t * 0.55f)) * 1.6f * rage;
        head.zRot = 0.1f * rage * Mth.sin(t * 1.9f);
        head.getChild("right_eye").zRot = -0.35f + 0.25f * Mth.sin(t * 0.21f);   // each on its own business
        head.getChild("left_eye").zRot = 0.35f + 0.25f * Mth.sin(t * 0.33f + 2);
        for (int side = 0; side < 2; side++) {
            float punch = Math.max(0, Mth.sin(t * 0.55f + side * Mth.PI));
            body.getChild(side == 0 ? "right_arm" : "left_arm").xRot = -0.9f - (0.4f + rage) * punch;
        }
        tail.xRot = -0.35f + 0.15f * Mth.sin(t * 0.15f);
        tail.getChild("fan").xRot = 0.5f + 0.2f * Mth.sin(t * 0.3f);
    }

    // ---------------------------------------------------------------- Gale Flatly: a flounder in half a suit

    private static void gale(PartDefinition root) {
        PartDefinition body = root.addOrReplaceChild("body", box(0, 0, -10, -18, -2, 20, 18, 4), PartPose.offset(0, 21, 0));
        body.addOrReplaceChild("hair", box(20, 24, -5, -2.5f, -2.5f, 10, 3, 5), PartPose.offsetAndRotation(1, -18, 0, 0, 0, 0.08f));
        body.addOrReplaceChild("big_eye", box(48, 0, -2.5f, -2.5f, -2, 5, 5, 2), PartPose.offset(-4.5f, -13.5f, -2));
        body.addOrReplaceChild("small_eye", box(62, 0, -2, -2, -1.5f, 4, 4, 2), PartPose.offset(1.5f, -15, -2));
        body.addOrReplaceChild("tie", box(0, 24, -1.5f, 0, -1, 3, 7, 1), PartPose.offset(0, -6.5f, -2.1f));
        PartDefinition right = body.addOrReplaceChild("right_fin", box(48, 8, -5, -1, -0.5f, 5, 8, 1), PartPose.offset(-9.5f, -9, 0));
        right.addOrReplaceChild("pointer", box(84, 8, -0.5f, -11, -0.5f, 1, 12, 1), PartPose.offset(-4, 5, -0.8f));
        body.addOrReplaceChild("left_fin", CubeListBuilder.create().texOffs(48, 8).mirror().addBox(0, -1, -0.5f, 5, 8, 1), PartPose.offset(9.5f, -9, 0));
        for (int side = -1; side <= 1; side += 2) root.addOrReplaceChild(side < 0 ? "right_leg" : "left_leg", box(8, 24, -1.5f, 0, -1.5f, 3, 4, 3), PartPose.offset(side * 4, 20, 0));
    }

    private static void poseGale(ModelPart root, State s) {
        float t = s.ageInTicks;
        ModelPart body = root.getChild("body");
        body.yRot = s.yRot * Mth.DEG_TO_RAD * 0.5f;        // no neck to turn
        body.zRot = 0.05f * Mth.sin(t * 0.09f);
        body.getChild("right_fin").zRot = 1.5f + 0.35f * Mth.sin(t * 0.13f);     // up at the map
        body.getChild("right_fin").getChild("pointer").zRot = -0.4f;
        body.getChild("left_fin").zRot = -0.35f - 0.15f * Mth.sin(t * 0.2f);
        body.getChild("hair").zRot = 0.08f + 0.05f * Mth.sin(t * 0.3f);
        body.getChild("tie").zRot = 0.08f * Mth.sin(t * 0.11f);
        body.getChild("big_eye").xScale = body.getChild("big_eye").yScale = 1 + 0.05f * Mth.sin(t * 0.07f);
    }

    // ---------------------------------------------------------------- the ladies under the dryers

    private static void customer(PartDefinition root) {
        PartDefinition body = root.addOrReplaceChild("body", box(0, 0, -6, -11, -5, 12, 11, 10), PartPose.offset(0, 24, 0));
        body.addOrReplaceChild("stuffing", box(76, 0, -3, -2, -3, 6, 2, 6), PartPose.offset(0, -10.8f, 0));
        for (int side = -1; side <= 1; side += 2) body.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", box(100, 0, -1.5f, 0, -1.5f, 3, 7, 3), PartPose.offset(side * 6.8f, -8, -1));
        PartDefinition head = body.addOrReplaceChild("head", box(44, 0, -4, -8, -4, 8, 8, 8), PartPose.offset(0, -11, 0));
        head.addOrReplaceChild("wig0", box(0, 21, -4.5f, -4, -4.5f, 9, 5, 9).texOffs(36, 21).addBox(-3, -9, -3, 6, 5, 6).texOffs(60, 21).addBox(-2, -14, -2, 4, 5, 4), PartPose.offset(0, -7, 0));
        head.addOrReplaceChild("wig1", box(0, 36, -5.5f, -3, -5.5f, 11, 4, 11).texOffs(44, 36).addBox(-5.6f, 0, -5.8f, 4, 7, 2).texOffs(44, 45).addBox(1.5f, 0, -5.9f, 3, 4, 2).texOffs(44, 36).addBox(1.8f, 0, 4, 4, 7, 2),
                PartPose.offset(0, -7, 0));
        head.addOrReplaceChild("wig2", box(56, 36, -5, -4, -5, 10, 5, 10).texOffs(96, 21).addBox(-3.5f, -8, -3.5f, 7, 4, 7).texOffs(0, 51).addBox(-2, -12, -2, 4, 4, 4), PartPose.offset(0, -7, 0));
    }

    private static void poseCustomer(ModelPart root, State s) {
        ModelPart body = root.getChild("body"), head = body.getChild("head");
        boolean empty = (s.mood & PuppetEntity.EMPTY) != 0, wig = (s.mood & PuppetEntity.WIG) != 0;
        for (int i = 0; i < 3; i++) head.getChild("wig" + i).visible = wig && s.variant == i;
        body.getChild("stuffing").visible = empty;
        // They only seem to nod while you can believe there's someone in there.
        head.zRot = empty ? 0.42f - 0.3f * s.variant : 0.05f * Mth.sin(s.ageInTicks * 0.05f + s.variant * 2);
        head.xRot = empty ? 0.12f : 0.03f * Mth.sin(s.ageInTicks * 0.08f + s.variant);
        head.y = empty ? -11.6f : -11;
        body.getChild("right_arm").zRot = 0.12f;
        body.getChild("left_arm").zRot = -0.12f;
    }

    // ---------------------------------------------------------------- the runaway clocks

    private static void clock(PartDefinition root) {
        PartDefinition body = root.addOrReplaceChild("body", box(0, 0, -5, -10, -2, 10, 10, 4), PartPose.offset(0, 20, 0));
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "right" : "left";
            body.addOrReplaceChild(name + "_bell", box(28, 0, -2, -3, -2, 4, 3, 4), PartPose.offsetAndRotation(side * 3.2f, -9.6f, 0, 0, 0, side * 0.45f));
            body.addOrReplaceChild(name + "_arm", box(50, 8, -0.5f, 0, -0.5f, 1, 4, 1), PartPose.offset(side * 5.3f, -6, 0));
            root.addOrReplaceChild(name + "_leg", box(28, 8, -1, 0, -1, 2, 4, 2).texOffs(36, 8).addBox(-1.5f, 3, -3, 3, 1, 4), PartPose.offset(side * 2.4f, 20, 0));
        }
        body.addOrReplaceChild("hammer", box(44, 0, -0.5f, -3, -0.5f, 1, 3, 1), PartPose.offset(0, -10, 0));
    }

    private static void poseClock(ModelPart root, State s) {
        float t = s.ageInTicks, quick = s.mood == 1 ? 1.9f : 1.0f;
        ModelPart body = root.getChild("body");
        root.getChild("right_leg").xRot = 1.0f * Mth.sin(t * quick);
        root.getChild("left_leg").xRot = -1.0f * Mth.sin(t * quick);
        body.y = 20 - Math.abs(Mth.sin(t * quick)) * 1.2f;
        body.zRot = 0.12f * Mth.sin(t * quick);
        body.getChild("hammer").zRot = 0.9f * Mth.sin(t * 2.7f);
        body.getChild("right_arm").zRot = 1.9f + 0.5f * Mth.sin(t * quick);      // flapping
        body.getChild("left_arm").zRot = -1.9f + 0.5f * Mth.sin(t * quick);
    }

    // ---------------------------------------------------------------- the one before you

    private static void carrier(PartDefinition root) {
        PartDefinition coat = root.addOrReplaceChild("coat", box(0, 20, -4.5f, -15, -2.5f, 9, 15, 5).texOffs(0, 42).addBox(3.5f, -4, -3, 3, 7, 6), PartPose.offset(0, 13.5f, 0));
        coat.addOrReplaceChild("head", box(0, 0, -3.5f, -8, -3.5f, 7, 8, 7).texOffs(28, 0).addBox(-4, -10, -4, 8, 3, 8).texOffs(0, 15).addBox(-4, -7.8f, -7, 8, 1, 3), PartPose.offset(0, -15, 0));
        for (int side = -1; side <= 1; side += 2) {
            coat.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", box(28, 20, -1.5f, -1, -1.5f, 3, 17, 3), PartPose.offset(side * 6, -13.5f, 0));
            root.addOrReplaceChild(side < 0 ? "right_leg" : "left_leg", box(40, 20, -2, 0, -2, 4, 11, 4), PartPose.offset(side * 2.3f, 13, 0));
        }
    }

    private static void poseCarrier(ModelPart root, State s) {
        float t = s.ageInTicks;
        ModelPart coat = root.getChild("coat"), head = coat.getChild("head");
        // One leg does the walking and the other comes along.
        root.getChild("right_leg").xRot = 0.55f * Mth.sin(t * 0.22f);
        root.getChild("left_leg").xRot = -0.2f - 0.15f * Mth.sin(t * 0.22f);
        coat.xRot = 0.16f;
        coat.zRot = 0.08f * Mth.sin(t * 0.22f);
        head.zRot = 0.45f;                                 // sewn on not quite straight
        head.xRot = 0.1f;
        coat.getChild("right_arm").xRot = -1.35f + 0.05f * Mth.sin(t * 0.3f);    // holding something out to you
        coat.getChild("left_arm").xRot = -0.16f;
        coat.getChild("left_arm").zRot = -0.06f;
    }

    // ---------------------------------------------------------------- what's on the ropes, wearing the sun's smile

    private static final int ARMS = 8;

    private static void ropeThing(PartDefinition root) {
        root.addOrReplaceChild("rope", box(60, 0, -0.5f, -60, -0.5f, 1, 60, 1), PartPose.offset(0, -15, 1));
        PartDefinition body = root.addOrReplaceChild("body", box(32, 0, -2.5f, -14, -1, 5, 14, 4), PartPose.offset(0, -1.5f, 0));
        root.addOrReplaceChild("face", box(0, 0, -7, -7, -2, 14, 14, 2), PartPose.offset(0, 4.5f, -1));
        for (int i = 0; i < ARMS; i++) {
            boolean left = i % 2 == 0;
            PartDefinition arm = body.addOrReplaceChild("arm" + i, box(0, 24, left ? 0 : -12, -1, -1, 12, 2, 2), PartPose.offset(left ? 2 : -2, -3 - i / 2 * 3, 1));
            PartDefinition fore = arm.addOrReplaceChild("fore", box(0, 24, left ? 0 : -12, -1, -1, 12, 2, 2), PartPose.offset(left ? 12 : -12, 0, 0));
            fore.addOrReplaceChild("hand", box(0, 18, left ? 0 : -3, -1.5f, -0.5f, 3, 3, 1), PartPose.offset(left ? 12 : -12, 0, 0));
        }
    }

    private static void poseRopeThing(ModelPart root, State s) {
        float t = s.ageInTicks;
        boolean here = s.mood == 1;
        root.getChild("face").zRot = 0.1f * Mth.sin(t * (here ? 1.1f : 0.1f));
        for (int i = 0; i < ARMS; i++) {
            ModelPart arm = root.getChild("body").getChild("arm" + i);
            int side = i % 2 == 0 ? 1 : -1;
            float step = Mth.sin(t * 0.35f + i * 1.9f);    // hand over hand
            arm.zRot = side * (here ? 0.35f + i / 2 * -0.45f : -0.5f - i / 2 * 0.12f + 0.35f * step);
            arm.yRot = side * (here ? 0.7f : 0.2f);
            arm.getChild("fore").zRot = side * (here ? 0.3f : -0.9f - 0.5f * step);
            arm.getChild("fore").yRot = side * (here ? 0.9f + 0.08f * Mth.sin(t * 1.7f + i) : 0.3f);
        }
    }

    // ---------------------------------------------------------------- Wick: an anglerfish electrician, in a hard hat and wellingtons

    private static void wick(PartDefinition root) {
        PartDefinition body = root.addOrReplaceChild("body", box(0, 0, -7, -12, -6, 14, 12, 12).texOffs(48, 37).addBox(-7.5f, -3, -6.5f, 15, 2, 13), PartPose.offset(0, 20, 0));
        PartDefinition jaw = body.addOrReplaceChild("jaw", box(0, 24, -6.5f, -2, -9, 13, 4, 9), PartPose.offset(0, -4, -1));
        for (int i = 0; i < 4; i++) jaw.addOrReplaceChild("tooth" + i, box(44, 24, -0.5f, -2, 0, 1, 2, 1), PartPose.offset(i * 3.4f - 5.1f, -2, -8.8f));
        body.addOrReplaceChild("hat", box(52, 0, -5, -4, -5, 10, 4, 10).texOffs(52, 14).addBox(-6, 0, -6, 12, 1, 12), PartPose.offset(0, -12.6f, 0.5f));
        PartDefinition stalk = body.addOrReplaceChild("stalk", box(92, 0, -0.5f, -9, -0.5f, 1, 9, 1), PartPose.offset(0, -16, -3));
        PartDefinition over = stalk.addOrReplaceChild("over", box(92, 0, -0.5f, -9, -0.5f, 1, 9, 1), PartPose.offset(0, -8.7f, 0));
        over.addOrReplaceChild("bulb", box(96, 9, -1.5f, 0, -1.5f, 3, 1, 3).texOffs(96, 0).addBox(-2, 1, -2, 4, 5, 4), PartPose.offset(0, -9, 0));
        for (int side = -1; side <= 1; side += 2) {
            body.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", box(0, 37, -1, 0, -2, 2, 8, 4), PartPose.offset(side * 7.6f, -8, -1));
            root.addOrReplaceChild(side < 0 ? "right_leg" : "left_leg", box(30, 37, -2, 0, -3, 4, 3, 5), PartPose.offset(side * 3.5f, 21, 0));
        }
        body.addOrReplaceChild("spanner", box(30, 45, -0.5f, 0, -1, 1, 5, 2), PartPose.offset(7.9f, -2, 3));
        body.addOrReplaceChild("tail", box(12, 37, -1, -4.5f, 0, 2, 9, 7), PartPose.offset(0, -6, 5.5f));
    }

    private static void poseWick(ModelPart root, State s) {
        float t = s.ageInTicks;
        boolean shy = s.mood == 1, holding = s.mood == 2;
        ModelPart body = root.getChild("body"), stalk = body.getChild("stalk"), over = stalk.getChild("over"), right = body.getChild("right_arm"), left = body.getChild("left_arm");
        body.y = 20 + 0.4f * Mth.sin(t * 0.12f) + (shy ? 1 : 0);
        body.xRot = shy ? 0.12f : 0;
        body.zRot = shy ? 0.03f * Mth.sin(t * 1.3f) : 0.04f * Mth.sin(t * 0.09f);
        body.getChild("jaw").xRot = shy ? -0.1f : 0.08f + 0.06f * Mth.sin(t * 0.16f);
        body.getChild("tail").yRot = 0.35f * Mth.sin(t * 0.2f);
        // The lamp hangs out in front, over the eyes, and swings after the rest.
        stalk.xRot = 0.35f + 0.06f * Mth.sin(t * 0.12f - 1);
        over.xRot = 1.05f + 0.08f * Mth.sin(t * 0.12f - 2);
        over.getChild("bulb").xRot = -(stalk.xRot + over.xRot + body.xRot);
        right.xRot = shy ? -2.2f : holding ? -1.5f + 0.4f * Mth.sin(t * 0.7f) : -0.2f + 0.1f * Mth.sin(t * 0.12f);
        left.xRot = shy ? -2.2f : -0.2f - 0.1f * Mth.sin(t * 0.12f);
        right.yRot = shy ? -0.7f : 0;                      // over the eyes, but not quite
        left.yRot = shy ? 0.7f : 0;
        right.zRot = shy ? 0 : 0.25f;
        left.zRot = shy ? 0 : holding ? -1.7f : -0.25f;    // against the door
    }
}
