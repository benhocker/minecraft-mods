package net.benhocker.dontwakeit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;

/**
 * A smooth tube along the y axis, for shapes boxes can't make: an egg, a wrist, the brim of a hat. Its texture goes once round,
 * with the middle of the picture at the front (-z), and from the first ring to the last. Sizes are model pixels.
 */
final class Tube {
    /** How far out the skin is at a place, as a share of the plain tube: u and v as in the picture, 0 to 1. */
    interface Shape {
        float at(float u, float v);
    }

    /** Where a picture is in miner.png, in pixels. */
    record Patch(int x, int y, int w, int h) {}

    private static final float WIDTH = 1024, HEIGHT = 768;
    private final int across, along;
    private final Vector3f[][] at, out;
    private final Patch patch;

    /** @param rings from one end to the other: y, x radius, z radius, and how far the middle is off to the side (x, z) */
    Tube(Patch patch, int across, int smooth, Shape shape, float[]... rings) {
        this.patch = patch;
        this.across = across;
        this.along = (rings.length - 1) * smooth;
        at = new Vector3f[along + 1][across + 1];
        out = new Vector3f[along + 1][across + 1];
        for (int j = 0; j <= along; j++) {
            float[] ring = between(rings, (float) j / smooth);
            for (int i = 0; i <= across; i++) {
                float u = (float) i / across, grow = shape == null ? 1 : shape.at(u, (float) j / along);
                double angle = u * Math.TAU;
                at[j][i] = new Vector3f(ring[3] - (float) Math.sin(angle) * ring[1] * grow, ring[0], ring[4] + (float) Math.cos(angle) * ring[2] * grow);
            }
        }
        for (int j = 0; j <= along; j++) for (int i = 0; i <= across; i++) {
            Vector3f round = new Vector3f(at[j][(i + 1) % across]).sub(at[j][(i + across - 1) % across]);
            Vector3f down = new Vector3f(at[Math.min(along, j + 1)][i]).sub(at[Math.max(0, j - 1)][i]);
            Vector3f normal = round.cross(down);
            if (normal.lengthSquared() < 1e-8f) normal.set(0, j == 0 ? at[0][0].y - at[along][0].y : at[along][0].y - at[0][0].y, 0);      // the point at an end
            normal.normalize();
            double angle = (double) i / across * Math.TAU;
            if (normal.x * -Math.sin(angle) + normal.z * Math.cos(angle) < 0) normal.negate();
            out[j][i] = normal;
        }
    }

    /** A plain one, straight, with the same width both ways. Pairs of y and radius. */
    static Tube round(Patch patch, int across, float... pairs) {
        float[][] rings = new float[pairs.length / 2][];
        for (int i = 0; i < rings.length; i++) rings[i] = new float[] {pairs[2 * i], pairs[2 * i + 1], pairs[2 * i + 1], 0, 0};
        return new Tube(patch, across, 2, null, rings);
    }

    /** A smooth curve through the rings. */
    private static float[] between(float[][] rings, float t) {
        int i = Math.min((int) t, rings.length - 2);
        float f = t - i;
        float[] a = rings[Math.max(0, i - 1)], b = rings[i], c = rings[i + 1], d = rings[Math.min(rings.length - 1, i + 2)], ring = new float[5];
        for (int k = 0; k < 5; k++) {
            ring[k] = 0.5f * (2 * b[k] + (c[k] - a[k]) * f + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * f * f + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * f * f * f);
        }
        ring[1] = Math.max(0, ring[1]);
        ring[2] = Math.max(0, ring[2]);
        return ring;
    }

    void draw(PoseStack.Pose pose, VertexConsumer buffer, int light) {
        for (int j = 0; j < along; j++) for (int i = 0; i < across; i++) {
            corner(pose, buffer, light, j, i);
            corner(pose, buffer, light, j + 1, i);
            corner(pose, buffer, light, j + 1, i + 1);
            corner(pose, buffer, light, j, i + 1);
        }
    }

    private void corner(PoseStack.Pose pose, VertexConsumer buffer, int light, int j, int i) {
        Vector3f p = at[j][i], n = out[j][i];
        // Half a pixel in from the edge of the picture, so nothing from its neighbor shows.
        float u = (patch.x + 0.5f + (patch.w - 1f) * i / across) / WIDTH, v = (patch.y + 0.5f + (patch.h - 1f) * j / along) / HEIGHT;
        buffer.addVertex(pose, p.x / 16, p.y / 16, p.z / 16).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }
}
