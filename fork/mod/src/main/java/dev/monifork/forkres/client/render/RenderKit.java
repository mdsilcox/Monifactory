package dev.monifork.forkres.client.render;

import net.minecraft.util.Mth;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Drawing primitives for the effects, all in the effect's local space (see {@link RenderContext}). Every shape
 * fades to zero alpha at its soft edges, so with {@link ForkRenderTypes#GLOW} they read as light, not geometry.
 * Colors are 0xRRGGBB; alpha is 0 to 1.
 */
public final class RenderKit {

    private RenderKit() {}

    /** A camera-facing disc of light: full alpha at the center, zero at the rim. */
    public static void glow(RenderContext ctx, VertexConsumer vc, float x, float y, float z, float radius, int rgb,
                            float alpha, int segments) {
        if (alpha <= 0.002f || radius <= 0) return;
        Matrix4f pose = ctx.pose();
        Vector3f r = ctx.billboardRight();
        Vector3f u = ctx.billboardUp();
        float step = Mth.TWO_PI / segments;
        for (int i = 0; i < segments; i++) {
            float a0 = i * step, a1 = a0 + step;
            float c0 = Mth.cos(a0) * radius, s0 = Mth.sin(a0) * radius;
            float c1 = Mth.cos(a1) * radius, s1 = Mth.sin(a1) * radius;
            // A fan triangle drawn as a quad with a repeated center vertex.
            vertex(vc, pose, x, y, z, rgb, alpha);
            vertex(vc, pose, x, y, z, rgb, alpha);
            vertex(vc, pose, x + r.x * c0 + u.x * s0, y + r.y * c0 + u.y * s0, z + r.z * c0 + u.z * s0, rgb, 0);
            vertex(vc, pose, x + r.x * c1 + u.x * s1, y + r.y * c1 + u.y * s1, z + r.z * c1 + u.z * s1, rgb, 0);
        }
    }

    /**
     * A flat ring of light around the origin: a band from {@code radius - width/2} to {@code radius + width/2},
     * brightest along its middle. The ring lies in the XZ plane, then {@code rotation} turns it.
     */
    public static void ring(RenderContext ctx, VertexConsumer vc, Quaternionf rotation, float radius, float width,
                            int rgb, float alpha, int segments) {
        if (alpha <= 0.002f) return;
        Matrix4f pose = new Matrix4f(ctx.pose()).rotate(rotation);
        float inner = radius - width / 2, outer = radius + width / 2;
        float step = Mth.TWO_PI / segments;
        for (int i = 0; i < segments; i++) {
            float a0 = i * step, a1 = a0 + step;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            // Inner half: transparent inner edge to bright middle.
            vertex(vc, pose, c0 * inner, 0, s0 * inner, rgb, 0);
            vertex(vc, pose, c0 * radius, 0, s0 * radius, rgb, alpha);
            vertex(vc, pose, c1 * radius, 0, s1 * radius, rgb, alpha);
            vertex(vc, pose, c1 * inner, 0, s1 * inner, rgb, 0);
            // Outer half: bright middle to transparent outer edge.
            vertex(vc, pose, c0 * radius, 0, s0 * radius, rgb, alpha);
            vertex(vc, pose, c0 * outer, 0, s0 * outer, rgb, 0);
            vertex(vc, pose, c1 * outer, 0, s1 * outer, rgb, 0);
            vertex(vc, pose, c1 * radius, 0, s1 * radius, rgb, alpha);
        }
    }

    /**
     * A beam of light between two points, drawn as a camera-facing strip that is brightest along its axis.
     * Colors may differ at the two ends.
     */
    public static void beam(RenderContext ctx, VertexConsumer vc, Vector3f from, Vector3f to, float halfWidth,
                            int rgbFrom, int rgbTo, float alphaFrom, float alphaTo) {
        if (Math.max(alphaFrom, alphaTo) <= 0.002f) return;
        Vector3f axis = new Vector3f(to).sub(from);
        if (axis.lengthSquared() < 1e-6f) return;
        // Sideways direction: perpendicular to the beam and to the view direction.
        Vector3f side = new Vector3f(axis).cross(ctx.viewDir());
        if (side.lengthSquared() < 1e-6f) side.set(ctx.billboardRight());
        side.normalize().mul(halfWidth);
        Matrix4f pose = ctx.pose();
        vertex(vc, pose, from.x - side.x, from.y - side.y, from.z - side.z, rgbFrom, 0);
        vertex(vc, pose, from.x, from.y, from.z, rgbFrom, alphaFrom);
        vertex(vc, pose, to.x, to.y, to.z, rgbTo, alphaTo);
        vertex(vc, pose, to.x - side.x, to.y - side.y, to.z - side.z, rgbTo, 0);
        vertex(vc, pose, from.x, from.y, from.z, rgbFrom, alphaFrom);
        vertex(vc, pose, from.x + side.x, from.y + side.y, from.z + side.z, rgbFrom, 0);
        vertex(vc, pose, to.x + side.x, to.y + side.y, to.z + side.z, rgbTo, 0);
        vertex(vc, pose, to.x, to.y, to.z, rgbTo, alphaTo);
    }

    /**
     * A sphere shell centered on the origin. With {@link ForkRenderTypes#GLOW} its edges look brighter than its
     * middle (the shell is seen edge-on there), which reads as a glowing atmosphere.
     */
    public static void sphere(RenderContext ctx, VertexConsumer vc, float radius, int rgb, float alpha, int latSegments,
                              int lonSegments) {
        if (alpha <= 0.002f) return;
        Matrix4f pose = ctx.pose();
        for (int i = 0; i < latSegments; i++) {
            float t0 = Mth.PI * i / latSegments - Mth.HALF_PI, t1 = Mth.PI * (i + 1) / latSegments - Mth.HALF_PI;
            float y0 = Mth.sin(t0) * radius, y1 = Mth.sin(t1) * radius;
            float r0 = Mth.cos(t0) * radius, r1 = Mth.cos(t1) * radius;
            for (int j = 0; j < lonSegments; j++) {
                float p0 = Mth.TWO_PI * j / lonSegments, p1 = Mth.TWO_PI * (j + 1) / lonSegments;
                float c0 = Mth.cos(p0), s0 = Mth.sin(p0), c1 = Mth.cos(p1), s1 = Mth.sin(p1);
                vertex(vc, pose, c0 * r0, y0, s0 * r0, rgb, alpha);
                vertex(vc, pose, c1 * r0, y0, s1 * r0, rgb, alpha);
                vertex(vc, pose, c1 * r1, y1, s1 * r1, rgb, alpha);
                vertex(vc, pose, c0 * r1, y1, s0 * r1, rgb, alpha);
            }
        }
    }

    public static void vertex(VertexConsumer vc, Matrix4f pose, float x, float y, float z, int rgb, float alpha) {
        vc.vertex(pose, x, y, z)
                .color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, (int) (Mth.clamp(alpha, 0, 1) * 255))
                .endVertex();
    }

    /** Mixes two 0xRRGGBB colors; {@code t} = 0 gives {@code a}, 1 gives {@code b}. */
    public static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = (int) Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF);
        int g = (int) Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF);
        int bl = (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
        return (r << 16) | (g << 8) | bl;
    }

    /** Raises a color toward white by {@code t}, for hot cores. */
    public static int brighten(int rgb, float t) {
        return mix(rgb, 0xFFFFFF, t);
    }
}
