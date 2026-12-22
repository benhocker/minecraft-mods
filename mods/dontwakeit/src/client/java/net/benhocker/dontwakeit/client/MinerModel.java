package net.benhocker.dontwakeit.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.benhocker.dontwakeit.client.Tube.Patch;
import net.benhocker.dontwakeit.entity.MinerEntity.Mode;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;

/**
 * The lost miner: nearly three blocks of him, black as the seam and thin as a prop, with a pale face that grins too far up one
 * side, in what's left of his work clothes and his hat. Under anything low he folds up, knees out and back flat, until he
 * fits. The parts here are only bones, and draw nothing; the {@link Tube}s on them are drawn by the renderer. Their pictures
 * match tools/make_assets.py.
 */
public class MinerModel extends EntityModel<MinerRenderer.State> {
    private static final Patch FACE = new Patch(0, 0, 512, 384), GAPE = new Patch(512, 0, 512, 384), SHIRT = new Patch(0, 384, 512, 256), SEAT = new Patch(512, 384, 256, 128),
            THIGH = new Patch(768, 384, 256, 128), SHIN = new Patch(512, 512, 256, 128), SKIN = new Patch(768, 512, 256, 128), SLEEVE = new Patch(0, 640, 256, 128),
            HAT = new Patch(256, 640, 256, 128), BRIM = new Patch(512, 640, 256, 128), LAMP = new Patch(768, 640, 128, 64), GLASS = new Patch(896, 640, 64, 64),
            EYE = new Patch(960, 640, 64, 64), WOOD = new Patch(768, 704, 64, 64), IRON = new Patch(832, 704, 64, 64), BOOT = new Patch(896, 704, 128, 64);

    private static final float LEG = 9.5f, GROUND = 24;

    /** A part, what's hung on it, and what's drawn on it. */
    private static final class Bone {
        final ModelPart part;
        final Map<String, Bone> kids = new LinkedHashMap<>();
        final List<Tube> tubes = new ArrayList<>();

        Bone(float x, float y, float z) {
            part = new ModelPart(List.of(), Map.of());
            part.setInitialPose(PartPose.offset(x, y, z));
            part.resetPose();
        }

        Bone add(String name, float x, float y, float z, Tube... drawn) {
            Bone bone = new Bone(x, y, z);
            bone.tubes.addAll(List.of(drawn));
            kids.put(name, bone);
            return bone;
        }

        void each(java.util.function.Consumer<Bone> what) {
            what.accept(this);
            kids.values().forEach(kid -> kid.each(what));
        }
    }

    /** One arm: right (-1) or left (1). */
    private static final class Arm {
        final int side;
        final Bone upper, fore, hand;
        final Bone[][] fingers = new Bone[5][];

        Arm(Bone body, int side) {
            this.side = side;
            upper = body.add("arm" + side, side * 3.1f, -11.1f, 0, Tube.round(SKIN, 10, -0.6f, 0.4f, 0, 0.95f, 4, 0.75f, 9, 0.62f, 10.4f, 0.75f, 11, 0.2f),
                    Tube.round(SLEEVE, 14, -1.1f, 0.5f, -0.5f, 1.4f, 3, 1.4f, 8, 1.35f, 10.6f, 1.6f));
            fore = upper.add("fore", 0, 10.2f, 0, Tube.round(SKIN, 10, -0.7f, 0.3f, 0, 0.78f, 3, 0.72f, 9, 0.5f, 11.4f, 0.5f), Tube.round(SLEEVE, 14, -1, 1.2f, 0.5f, 1.45f, 2.6f, 1.6f));
            hand = fore.add("hand", 0, 11, 0, new Tube(SKIN, 10, 2, null, new float[] {-0.4f, 0.4f, 0.4f, 0, 0}, new float[] {0.8f, 0.9f, 0.45f, 0, 0}, new float[] {2.4f, 1.5f, 0.5f, 0, 0}, new float[] {3.4f, 0.9f, 0.2f, 0, 0}));
            for (int i = 0; i < 5; i++) {
                boolean thumb = i == 4;
                float x = thumb ? -side * 0.8f : side * (i - 1.5f) * 0.75f, long_ = thumb ? 2.6f : new float[] {3.7f, 4.3f, 4.2f, 3.5f}[i];
                Bone a = hand.add("finger" + i, x, thumb ? 1 : 2.9f, 0, joint(long_, 0.36f, 0.3f, false));
                Bone b = a.add("b", 0, long_, 0, joint(long_, 0.32f, 0.24f, false)), c = b.add("c", 0, long_, 0, joint(long_ * 0.85f, 0.26f, 0.05f, true));
                fingers[i] = new Bone[] {a, b, c};
            }
        }

        /** A bone of a finger, with a knuckle at the top of it. */
        private static Tube joint(float length, float top, float end, boolean tip) {
            return Tube.round(SKIN, 8, -0.35f, 0.1f, 0, top * 1.35f, 0.8f, top, length * 0.6f, end * 1.05f, length, tip ? 0.02f : end);
        }

        /** Curl is 0 for flat, 1 for a claw. They never quite keep still. */
        void curl(float curl, float spread, float t) {
            for (int i = 0; i < 5; i++) {
                float own = curl + 0.12f * Mth.sin(t * 0.13f + i * 1.7f + side);
                fingers[i][0].part.zRot = i == 4 ? side * 0.9f : -side * (i - 1.5f) * spread;
                fingers[i][0].part.xRot = 0.35f - 1.0f * own;
                fingers[i][1].part.xRot = -0.75f * own;
                fingers[i][2].part.xRot = -0.6f * own;
            }
        }
    }

    /** One leg, the same way. */
    private static final class Leg {
        final int side;
        final Bone thigh, shin, foot;

        Leg(Bone root, int side) {
            this.side = side;
            thigh = root.add("leg" + side, side * 1.5f, GROUND - 2 * LEG, 0, Tube.round(THIGH, 14, -0.8f, 1.2f, 0, 1.75f, 5, 1.45f, 9.4f, 1.35f, 10.2f, 0.9f));
            shin = thigh.add("shin", 0, LEG, 0, Tube.round(SKIN, 10, -0.6f, 0.4f, 0, 0.95f, 4, 0.75f, 9, 0.6f), Tube.round(SHIN, 14, -0.8f, 1.1f, 0, 1.4f, 2, 1.5f, 4.2f, 1.8f));
            foot = shin.add("foot", 0, LEG - 1.2f, 0, new Tube(BOOT, 14, 2, null, new float[] {-1.8f, 1.05f, 1.05f, 0, 0}, new float[] {-0.2f, 1.1f, 1.3f, 0, 0}, new float[] {0.7f, 1.3f, 2.5f, 0, -1.2f},
                    new float[] {1.2f, 1.3f, 2.6f, 0, -1.3f}, new float[] {1.2f, 0, 0, 0, -1.3f}));
        }

        /** Bends the knee so the foot stays under the hip. */
        void fold(float bend) {
            thigh.part.xRot -= bend;
            shin.part.xRot += 2 * bend;
            foot.part.xRot -= bend;
        }
    }

    private final Bone bones, body, neck, head, calm, gape;
    private final Arm right, left;
    private final Leg rightLeg, leftLeg;

    public MinerModel() {
        super(new ModelPart(List.of(), Map.of()));
        bones = new Bone(0, 0, 0);
        body = bones.add("body", 0, GROUND - 2 * LEG, 0,
                // What's under the clothes, and shows at the neck.
                new Tube(SKIN, 14, 3, null, new float[] {-12.6f, 0.9f, 0.9f, 0, 0}, new float[] {-11.6f, 2.4f, 1.2f, 0, 0}, new float[] {-6, 1.9f, 1.2f, 0, 0}, new float[] {0, 1.5f, 1.1f, 0, 0}),
                new Tube(SHIRT, 28, 4, null, new float[] {-12.3f, 1.35f, 1.3f, 0, 0}, new float[] {-11.4f, 3.3f, 1.75f, 0, 0}, new float[] {-8.5f, 3.25f, 2, 0, -0.1f}, new float[] {-4, 2.35f, 1.65f, 0, 0},
                        new float[] {0, 2.3f, 1.7f, 0, 0}),
                new Tube(SEAT, 20, 3, null, new float[] {-2.4f, 2.45f, 1.85f, 0, 0}, new float[] {0, 2.95f, 1.95f, 0, 0}, new float[] {1.6f, 3.1f, 1.8f, 0, 0}));
        neck = body.add("neck", 0, -12, 0, Tube.round(SKIN, 12, 0.6f, 1.5f, -0.4f, 0.95f, -3, 0.78f, -5.4f, 0.95f));
        head = neck.add("head", 0, -4.6f, 0);
        calm = head.add("calm", 0, 0, 0, egg(FACE, 1));
        gape = head.add("gape", 0, 0, 0, egg(GAPE, 1.22f));
        for (int side : new int[] {-1, 1}) head.add("eye" + side, side * 1.5f, -4, -2.72f, new Tube(EYE, 14, 2, null, new float[] {-0.95f, 0, 0, 0, 0}, new float[] {-0.66f, 0.68f, 0.68f, 0, 0},
                new float[] {0, 0.95f, 0.95f, 0, 0}, new float[] {0.66f, 0.68f, 0.68f, 0, 0}, new float[] {0.95f, 0, 0, 0, 0}));
        Bone hat = head.add("hat", 0, -6.6f, 0.2f, new Tube(HAT, 24, 3, null, new float[] {-3.6f, 0, 0, 0, 0}, new float[] {-3.3f, 1.9f, 2.1f, 0, 0}, new float[] {-2, 3.5f, 3.8f, 0, 0}, new float[] {0.2f, 3.95f, 4.3f, 0, 0}),
                new Tube(BRIM, 24, 2, (u, v) -> 1 + 0.03f * Mth.sin(u * 40), new float[] {-0.2f, 3.8f, 4.1f, 0, 0}, new float[] {0.25f, 4.4f, 5.1f, 0, -0.3f}, new float[] {0.5f, 4.6f, 5.6f, 0, -0.5f}, new float[] {0.6f, 3.6f, 3.9f, 0, 0}));
        hat.part.setInitialPose(PartPose.offsetAndRotation(0, -6.6f, 0.2f, -0.06f, 0, -0.1f));
        Bone lamp = hat.add("lamp", 0, -1.5f, -3.6f, Tube.round(LAMP, 14, 0.4f, 0.8f, -0.4f, 1.15f, -1.5f, 1.25f, -1.7f, 1.1f), Tube.round(GLASS, 14, -1.45f, 1.1f, -1.75f, 0.8f, -1.85f, 0));
        lamp.part.setInitialPose(PartPose.offsetAndRotation(0, -1.5f, -3.6f, 1.45f, 0, 0));          // a tube on its back, looking forward
        // The pick rides on his back, so his hands are free.
        Bone pick = body.add("pick", 1, -6, 2.5f, Tube.round(WOOD, 8, -9, 0.4f, 8, 0.45f));
        pick.part.setInitialPose(PartPose.offsetAndRotation(0.5f, -6, 2.6f, 0, 0, 0.62f));
        Bone iron = pick.add("iron", 0, -8.4f, 0, new Tube(IRON, 8, 4, null, new float[] {-7, 0.05f, 0.05f, 0, 0}, new float[] {-3.5f, 0.42f, 0.4f, 1.1f, 0}, new float[] {0, 0.7f, 0.55f, 1.7f, 0},
                new float[] {3.5f, 0.42f, 0.4f, 1.1f, 0}, new float[] {7, 0.05f, 0.05f, 0, 0}));
        iron.part.setInitialPose(PartPose.offsetAndRotation(0, -7, 0, 0, 0, Mth.HALF_PI));
        right = new Arm(body, -1);
        left = new Arm(body, 1);
        rightLeg = new Leg(bones, -1);
        leftLeg = new Leg(bones, 1);
    }

    /** The head: an egg, narrow end down, pressed in where the eyes go. */
    private static Tube egg(Patch patch, float stretch) {
        float[][] rings = new float[13][];
        for (int i = 0; i < rings.length; i++) {
            double way = Math.PI * i / (rings.length - 1), wide = Math.sin(way) * (1 + 0.13 * Math.cos(way));
            float y = -4 - 5 * (float) Math.cos(way);
            if (y > -4) y = -4 + (y + 4) * stretch;
            rings[i] = new float[] {y, 3.55f * (float) wide, 3.75f * (float) wide, 0, 0};
        }
        return new Tube(patch, 36, 2, (u, v) -> {
            float dents = 0;
            for (float eye : new float[] {0.432f, 0.568f}) dents += Math.exp(-(sq((u - eye) / 0.045f) + sq((v - 0.5f) / 0.075f)));
            float cheeks = (float) Math.exp(-(sq((Math.abs(u - 0.5f) - 0.12f) / 0.05f) + sq((v - 0.66f) / 0.06f)));
            float nose = (float) Math.exp(-(sq((u - 0.5f) / 0.02f) + sq((v - 0.57f) / 0.04f)));
            return 1 - 0.13f * dents + 0.04f * cheeks + 0.05f * nose;
        }, rings);
    }

    private static float sq(float x) {
        return x * x;
    }

    /** Hands every tube to whoever's drawing, with where it is just now. */
    void draw(PoseStack pose, BiConsumer<PoseStack, Tube> drawer) {
        draw(bones, pose, drawer);
    }

    private static void draw(Bone bone, PoseStack pose, BiConsumer<PoseStack, Tube> drawer) {
        if (!bone.part.visible) return;
        pose.pushPose();
        bone.part.translateAndRotate(pose);
        bone.tubes.forEach(tube -> drawer.accept(pose, tube));
        bone.kids.values().forEach(kid -> draw(kid, pose, drawer));
        pose.popPose();
    }

    @Override
    public void setupAnim(MinerRenderer.State state) {
        super.setupAnim(state);
        bones.each(bone -> bone.part.resetPose());
        float t = state.ageInTicks, walk = state.walkAnimationPos * 0.5f, stride = Math.min(1, state.walkAnimationSpeed);
        boolean hunting = state.mode == Mode.HUNT || state.mode == Mode.RUN, face = state.mode == Mode.FACE;
        calm.part.visible = !hunting && !face;
        gape.part.visible = !calm.part.visible;

        // How far folded, so the top of his hat is just under whatever's over him. Leaning into a run takes some of it anyway.
        float fold = face ? 0 : Mth.sqrt(state.stoop), lean = Math.max(1.2f * fold, hunting ? 0.3f : 0.07f);
        float hop = stride * Math.abs(Mth.cos(walk)) * 0.5f;
        body.part.xRot = lean;
        neck.part.xRot = 0.1f - 0.1f * fold;
        for (Leg leg : new Leg[] {rightLeg, leftLeg}) {
            float swing = Mth.cos(walk + (leg.side > 0 ? Mth.PI : 0)) * stride;
            leg.thigh.part.xRot = swing * 0.75f;
            leg.shin.part.xRot = Math.max(0, Mth.sin(walk + (leg.side > 0 ? Mth.PI : 0))) * stride * 0.9f;
            leg.thigh.part.zRot = -leg.side * 0.12f * fold;
            leg.fold(0.06f + 0.78f * fold);
        }
        float hip = GROUND - 2 * LEG * Mth.cos(0.06f + 0.78f * fold) - hop;
        body.part.y = rightLeg.thigh.part.y = leftLeg.thigh.part.y = hip;
        // Folded, he sits back, so his head isn't through the wall in front.
        body.part.z = rightLeg.thigh.part.z = leftLeg.thigh.part.z = 6 * fold;

        // He looks at you with the head only, and it goes over to one side. Once in a while it jerks.
        float jerk = Mth.sin(t * 0.071f) * Mth.sin(t * 0.113f) > 0.82f ? 0.12f * Mth.sin(t * 2.7f) : 0;
        head.part.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.part.xRot = state.xRot * Mth.DEG_TO_RAD - body.part.xRot - neck.part.xRot;
        head.part.zRot = 0.2f + 0.04f * Mth.sin(t * 0.05f) + jerk;

        for (Arm arm : new Arm[] {right, left}) {
            float swing = -Mth.cos(walk + (arm.side > 0 ? Mth.PI : 0)) * stride, sway = 0.04f * Mth.sin(t * 0.06f + arm.side);
            ModelPart upper = arm.upper.part, fore = arm.fore.part, hand = arm.hand.part;
            if (hunting) {
                // Out in front, one and then the other.
                upper.xRot = -1.25f + 0.45f * swing - lean;
                upper.zRot = -arm.side * 0.35f;
                fore.xRot = -0.55f - 0.25f * swing;
                hand.xRot = 0.5f;
                arm.curl(0.55f + 0.25f * Mth.sin(t * 0.5f + arm.side), 0.3f, t);
            } else {
                // Held out from his sides, elbows sharp, hands hanging.
                upper.zRot = -arm.side * (0.75f - 0.35f * fold) + sway;
                upper.xRot = 0.25f + 0.3f * swing - lean;
                fore.zRot = arm.side * (0.62f - 0.3f * fold);
                fore.xRot = -0.95f + 0.6f * fold + sway;
                hand.xRot = 0.55f - 0.4f * fold;
                arm.curl(0.42f, 0.2f, t);
            }
        }
        if (state.mode == Mode.KNEEL) kneel(t);
        if (face) {
            // Both hands coming round the sides of your head.
            float reach = Math.min(1, 0.55f + t / 8);
            for (Arm arm : new Arm[] {right, left}) {
                arm.upper.part.xRot = -lean;
                arm.upper.part.zRot = -arm.side * 1.2f;
                arm.fore.part.zRot = -arm.side * (1.6f + 0.6f * reach);         // up from the elbow, and forward
                arm.fore.part.xRot = -0.75f * reach;
                arm.hand.part.xRot = 0.25f;
                arm.curl(0.45f + 0.25f * Mth.sin(t * 1.1f), 0.3f, t);
            }
            head.part.zRot = 0.16f + 0.05f * Mth.sin(t * 2.6f);
            head.part.xRot = -body.part.xRot - neck.part.xRot;
            head.part.yRot = 0.05f * Mth.sin(t * 3.1f);
        }
    }

    /** Down on his knees over it, both hands round it, rocking. */
    private void kneel(float t) {
        float rock = 0.04f * Mth.sin(t * 0.35f), hip = GROUND - LEG - 0.9f;
        for (Leg leg : new Leg[] {rightLeg, leftLeg}) {
            leg.thigh.part.xRot = 0;
            leg.thigh.part.y = hip;
            leg.shin.part.xRot = 1.5f;
            leg.foot.part.xRot = 0.9f;
        }
        body.part.y = hip;
        body.part.xRot = 0.75f + rock;
        neck.part.xRot = 0.35f;
        head.part.xRot = 0.35f + rock * 2;
        head.part.yRot = 0;
        for (Arm arm : new Arm[] {right, left}) {
            arm.upper.part.xRot = -1.1f;
            arm.upper.part.zRot = -arm.side * 0.25f;
            arm.fore.part.xRot = -0.75f;
            arm.fore.part.zRot = arm.side * 0.4f;
            arm.hand.part.xRot = 0.2f;
            arm.curl(0.8f, 0.12f, t);
        }
    }
}
