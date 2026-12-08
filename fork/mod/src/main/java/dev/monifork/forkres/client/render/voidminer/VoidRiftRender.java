package dev.monifork.forkres.client.render.voidminer;

import dev.monifork.forkres.client.render.ForkRender;
import dev.monifork.forkres.client.render.ForkRenderTypes;
import dev.monifork.forkres.client.render.RenderContext;
import dev.monifork.forkres.client.render.RenderKit;

import com.gregtechceu.gtceu.api.machine.feature.IMachineFeature;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderType;

import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The void miner at work: a rift torn in the chamber floor, a drill beam driven down into it from the shaft's cap,
 * and the chunk's ore rising out of it as motes in the deposit's own colors, spiraling up the shaft. The colors come
 * from the running recipe (the modifier puts the deposit's ore colors in {@code forkres_colors}), so a player can
 * see which deposit is below from across the base.
 *
 * <p>Grows with the Mk: more spiral arms and motes, more energy pulses climbing the shaft; Mk II adds a flare on the
 * cap, Mk III gyroscope rings in the chamber and a halo around the deck, Mk IV a second halo and a beam into the sky.
 * Only the rift, beam, halos and sky beam draw at the far level of detail.
 *
 * <p>Local space (see {@link RenderContext}): the origin is the chamber's center, +Y up.
 */
public class VoidRiftRender extends ForkRender<VoidRiftRender> {

    public static final Codec<VoidRiftRender> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 4).optionalFieldOf("mk", 1).forGetter(r -> r.mk),
            ExtraCodecs.VECTOR3F.optionalFieldOf("anchor", new Vector3f(0, 1.5f, 2)).forGetter(r -> r.anchor),
            Codec.floatRange(0.5f, 16f).optionalFieldOf("radius", 1.5f).forGetter(r -> r.radius),
            Codec.floatRange(1f, 16f).optionalFieldOf("chamber_height", 2f).forGetter(r -> r.chamberHeight),
            Codec.floatRange(1f, 64f).optionalFieldOf("shaft_top", 7f).forGetter(r -> r.shaftTop),
            Codec.floatRange(1f, 8f).optionalFieldOf("shaft_radius", 1f).forGetter(r -> r.shaftRadius))
            .apply(i, VoidRiftRender::new));
    public static final DynamicRenderType<IMachineFeature, VoidRiftRender> TYPE = new DynamicRenderType<>(CODEC);

    /** Violet and cyan, for a run whose recipe carries no colors. */
    private static final int[] FALLBACK = { 0x9A5CFF, 0x4FE3FF, 0xFFB65C };
    /** The rift's dark heart: a near-black violet, so the glow around it reads even against daylight. */
    private static final int VOID = 0x07030F;
    private static final float SKY_BEAM = 9f;

    private final int mk;
    private final Vector3f anchor;
    private final float radius;
    private final float chamberHeight;
    private final float shaftTop;
    private final float shaftRadius;

    public VoidRiftRender(int mk, Vector3f anchor, float radius, float chamberHeight, float shaftTop,
                          float shaftRadius) {
        this.mk = mk;
        this.anchor = new Vector3f(anchor);
        this.radius = radius;
        this.chamberHeight = chamberHeight;
        this.shaftTop = shaftTop;
        this.shaftRadius = shaftRadius;
    }

    @Override
    public @NotNull DynamicRenderType<IMachineFeature, VoidRiftRender> getType() {
        return TYPE;
    }

    @Override
    protected Vector3f anchor() {
        return anchor;
    }

    @Override
    protected float reach() {
        float up = capY() + 1 + (mk >= 4 ? SKY_BEAM : 1);
        return Math.max(radius + 3f, up);
    }

    @Override
    protected int[] fallbackColors() {
        return FALLBACK;
    }

    /**
     * How far through a looping animation of the given period, in ticks, the render is: 0 to 1. Every animation
     * reads time through here, so moving to the base class's exact phase helper is a one-line change.
     */
    private static float phase(RenderContext ctx, int periodTicks) {
        return (ctx.time() % periodTicks) / periodTicks;
    }

    /** {@link #phase} as an angle, 0 to two pi: one full turn per period. */
    private static float spin(RenderContext ctx, int periodTicks) {
        return phase(ctx, periodTicks) * Mth.TWO_PI;
    }

    /** The cap block's underside, in local space. */
    private float capY() {
        return shaftTop - 0.5f - anchor.y;
    }

    @Override
    protected void draw(RenderContext ctx) {
        float fade = ctx.fade();
        float floor = -chamberHeight / 2f;
        float rift = floor + 0.04f;
        float deck = chamberHeight / 2f;
        float cap = capY();
        float hollow = shaftRadius - 0.5f;

        // 1. The rift: a dark disc in the floor ringed by a bright event horizon, with spiral arms of ore light
        // wheeling into it. TINT writes depth, so it goes first and the glows sit on top.
        float rr = radius * 0.86f;
        int discSeg = ctx.byLod(48, 32, 20);
        flatDisc(ctx, ctx.buffers().getBuffer(ForkRenderTypes.TINT), rift, rr, VOID, 0.92f * fade, discSeg);
        VertexConsumer vc = ctx.buffers().getBuffer(ForkRenderTypes.GLOW);
        int ringSeg = ctx.byLod(64, 40, 24);
        ctx.poseStack().pushPose();
        ctx.poseStack().translate(0, rift + 0.02f, 0);
        RenderKit.ring(ctx, vc, new Quaternionf(), rr, 0.28f, ctx.color(0), 0.75f * fade, ringSeg);
        RenderKit.ring(ctx, vc, new Quaternionf(), rr * 0.62f, 0.18f, RenderKit.brighten(ctx.color(1), 0.2f),
                0.35f * fade, ringSeg);
        ctx.poseStack().popPose();
        int arms = 2 + mk;
        int armSteps = ctx.byLod(16, 9, 5);
        for (int a = 0; a < arms; a++) {
            int color = ctx.color(a);
            for (int k = 0; k < armSteps; k++) {
                float s = (k + 0.5f) / armSteps;
                float r = rr * (0.12f + 0.84f * s);
                float angle = a * Mth.TWO_PI / arms + s * 2.6f - spin(ctx, 150 - 20 * mk);
                float size = radius * (0.26f - 0.12f * s);
                flatGlow(ctx, vc, Mth.cos(angle) * r, rift + 0.01f, Mth.sin(angle) * r, size, color,
                        (0.75f - 0.45f * s) * fade, 8);
            }
        }
        // The singularity at the center, breathing with the run's progress.
        float pulse = 1 + 0.15f * Mth.sin(spin(ctx, 32)) + 0.4f * ctx.progress();
        RenderKit.glow(ctx, vc, 0, rift + 0.15f, 0, 0.55f * pulse, ctx.color(0), 0.6f * fade, ctx.byLod(16, 10, 8));
        RenderKit.glow(ctx, vc, 0, rift + 0.15f, 0, 0.25f * pulse, 0xFFFFFF, 0.85f * fade, 8);

        // 2. The drill beam, from the cap down into the rift, with a spinning bit where it bites.
        float beamWidth = 0.14f + 0.05f * mk;
        RenderKit.beam(ctx, vc, new Vector3f(0, cap, 0), new Vector3f(0, rift + 0.1f, 0), beamWidth,
                0xFFFFFF, RenderKit.brighten(ctx.color(0), 0.5f), 0.55f * fade, 0.9f * fade);
        RenderKit.beam(ctx, vc, new Vector3f(0, cap, 0), new Vector3f(0, rift + 0.1f, 0), beamWidth * 3f,
                ctx.color(1), ctx.color(0), 0.12f * fade, 0.3f * fade);
        if (ctx.lod() < 2) {
            for (int i = 0; i < 3; i++) {
                Quaternionf bit = new Quaternionf().rotateY(spin(ctx, 12) + i * 2.1f).rotateX(0.5f + 0.25f * i);
                ctx.poseStack().pushPose();
                ctx.poseStack().translate(0, rift + 0.35f + 0.12f * i, 0);
                RenderKit.ring(ctx, vc, bit, 0.28f + 0.1f * i, 0.07f, RenderKit.brighten(ctx.color(i), 0.3f),
                        0.7f * fade, 20);
                ctx.poseStack().popPose();
            }
        }

        // 3. Ore rising: motes spiral up out of the rift, narrow into the shaft and climb to the cap.
        if (ctx.lod() < 2) {
            int motes = ctx.byLod(10, 4, 0) * (mk + 1) + 6;
            for (int i = 0; i < motes; i++) {
                float rise = (phase(ctx, 150 - 16 * mk) + i * 0.6180339f) % 1f;
                float y = Mth.lerp(rise, rift + 0.2f, cap - 0.2f);
                float inChamber = Mth.clamp((deck - y) / (deck - rift), 0, 1);
                float r = Mth.lerp(inChamber, hollow * 0.55f, rr * (0.35f + 0.5f * ((i * 0.37f) % 1f)));
                float angle = i * 2.39996f + spin(ctx, 80) + rise * 7f;
                float alpha = Mth.sin(rise * Mth.PI) * 0.95f * fade;
                RenderKit.glow(ctx, vc, Mth.cos(angle) * r, y, Mth.sin(angle) * r, 0.11f + 0.05f * inChamber,
                        ctx.color(i), alpha, 6);
            }
            // Energy pulses climbing the shaft, one more per Mk.
            for (int i = 0; i <= mk; i++) {
                float rise = (phase(ctx, 50) + i / (float) (mk + 1)) % 1f;
                float y = Mth.lerp(rise, deck + 0.5f, cap - 0.1f);
                translateRing(ctx, vc, y, Math.max(0.3f, hollow * 0.9f), ctx.color(i + 1),
                        Mth.sin(rise * Mth.PI) * 0.6f * fade);
            }
        }

        // 4. Grander per Mk.
        if (mk >= 2) {
            // A flare on top of the cap, where the drill's power comes in.
            float flare = 0.6f + 0.15f * mk + 0.1f * Mth.sin(spin(ctx, 20));
            RenderKit.glow(ctx, vc, 0, cap + 1.15f, 0, flare, ctx.color(0), 0.5f * fade, ctx.byLod(16, 10, 8));
            RenderKit.glow(ctx, vc, 0, cap + 1.15f, 0, flare * 0.4f, 0xFFFFFF, 0.7f * fade, 8);
        }
        if (mk >= 3) {
            // Gyroscope rings turning around the rift inside the chamber.
            int gyros = mk - 1;
            for (int i = 0; i < gyros; i++) {
                Quaternionf rot = new Quaternionf().rotateY(spin(ctx, 420 / (i + 1)) * (i % 2 == 0 ? 1 : -1))
                        .rotateX(0.9f + 0.45f * i).rotateZ(spin(ctx, 630));
                ctx.poseStack().pushPose();
                ctx.poseStack().translate(0, floor + chamberHeight * 0.45f, 0);
                RenderKit.ring(ctx, vc, rot, rr * (0.7f - 0.12f * i), 0.16f, ctx.color(i + 2), 0.5f * fade, ringSeg);
                ctx.poseStack().popPose();
            }
            // Halos around the deck, outside the structure: the miner's mark from across the base.
            int halos = mk - 2;
            for (int i = 0; i < halos; i++) {
                float hy = deck + 1.2f + 1.6f * i + 0.15f * Mth.sin(spin(ctx, 125) + i);
                ctx.poseStack().pushPose();
                ctx.poseStack().translate(0, hy, 0);
                RenderKit.ring(ctx, vc, new Quaternionf().rotateY(spin(ctx, 630)), radius + 1.4f + 0.6f * i,
                        0.35f, ctx.color(i), 0.55f * fade, ringSeg);
                ctx.poseStack().popPose();
            }
        }
        if (mk >= 4) {
            RenderKit.beam(ctx, vc, new Vector3f(0, cap + 1f, 0), new Vector3f(0, cap + 1f + SKY_BEAM, 0),
                    0.35f, RenderKit.brighten(ctx.color(0), 0.4f), ctx.color(1), 0.6f * fade, 0f);
        }
    }

    /** A flat ring of light at height {@code y}, lying in the XZ plane. */
    private static void translateRing(RenderContext ctx, VertexConsumer vc, float y, float r, int rgb, float alpha) {
        ctx.poseStack().pushPose();
        ctx.poseStack().translate(0, y, 0);
        RenderKit.ring(ctx, vc, new Quaternionf(), r, 0.2f, rgb, alpha, 24);
        ctx.poseStack().popPose();
    }

    /** A disc of light lying in the XZ plane at height {@code y}: bright center, transparent rim. */
    private static void flatGlow(RenderContext ctx, VertexConsumer vc, float x, float y, float z, float r, int rgb,
                                 float alpha, int segments) {
        if (alpha <= 0.002f || r <= 0) return;
        Matrix4f pose = ctx.pose();
        float step = Mth.TWO_PI / segments;
        for (int i = 0; i < segments; i++) {
            float a0 = i * step, a1 = a0 + step;
            RenderKit.vertex(vc, pose, x, y, z, rgb, alpha);
            RenderKit.vertex(vc, pose, x, y, z, rgb, alpha);
            RenderKit.vertex(vc, pose, x + Mth.cos(a0) * r, y, z + Mth.sin(a0) * r, rgb, 0);
            RenderKit.vertex(vc, pose, x + Mth.cos(a1) * r, y, z + Mth.sin(a1) * r, rgb, 0);
        }
    }

    /** A solid disc lying in the XZ plane, centered on the axis, fading to transparent over its outer fifth. */
    private static void flatDisc(RenderContext ctx, VertexConsumer vc, float y, float r, int rgb, float alpha,
                                 int segments) {
        if (alpha <= 0.002f) return;
        Matrix4f pose = ctx.pose();
        float step = Mth.TWO_PI / segments;
        float inner = r * 0.8f;
        for (int i = 0; i < segments; i++) {
            float a0 = i * step, a1 = a0 + step;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            RenderKit.vertex(vc, pose, 0, y, 0, rgb, alpha);
            RenderKit.vertex(vc, pose, 0, y, 0, rgb, alpha);
            RenderKit.vertex(vc, pose, c0 * inner, y, s0 * inner, rgb, alpha);
            RenderKit.vertex(vc, pose, c1 * inner, y, s1 * inner, rgb, alpha);
            RenderKit.vertex(vc, pose, c0 * inner, y, s0 * inner, rgb, alpha);
            RenderKit.vertex(vc, pose, c0 * r, y, s0 * r, rgb, 0);
            RenderKit.vertex(vc, pose, c1 * r, y, s1 * r, rgb, 0);
            RenderKit.vertex(vc, pose, c1 * inner, y, s1 * inner, rgb, alpha);
        }
    }
}
