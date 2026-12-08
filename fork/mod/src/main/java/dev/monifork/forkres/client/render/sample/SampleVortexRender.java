package dev.monifork.forkres.client.render.sample;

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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The foundation's sample effect, proving the pipeline from a KubeJS multiblock to a Java render: a glowing core
 * inside tilted rings that spin at different rates, with motes spiraling up through it in the colors of what the
 * machine is making. Higher tiers add rings and motes. It is a test piece, not one of the three systems' looks.
 */
public class SampleVortexRender extends ForkRender<SampleVortexRender> {

    public static final Codec<SampleVortexRender> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 4).optionalFieldOf("tier", 1).forGetter(r -> r.tier),
            ExtraCodecs.VECTOR3F.optionalFieldOf("anchor", new Vector3f(0, 0, 2)).forGetter(r -> r.anchor),
            Codec.floatRange(0.25f, 16f).optionalFieldOf("scale", 1f).forGetter(r -> r.scale))
            .apply(i, SampleVortexRender::new));
    public static final DynamicRenderType<IMachineFeature, SampleVortexRender> TYPE = new DynamicRenderType<>(CODEC);

    private static final int[] FALLBACK = { 0x7FD4FF, 0xC48CFF, 0xFFD27F };

    private final int tier;
    private final Vector3f anchor;
    private final float scale;

    public SampleVortexRender(int tier, Vector3f anchor, float scale) {
        this.tier = tier;
        this.anchor = new Vector3f(anchor);
        this.scale = scale;
    }

    @Override
    public @NotNull DynamicRenderType<IMachineFeature, SampleVortexRender> getType() {
        return TYPE;
    }

    @Override
    protected Vector3f anchor() {
        return anchor;
    }

    @Override
    protected float reach() {
        return scale * (2.5f + 0.5f * tier);
    }

    @Override
    protected int[] fallbackColors() {
        return FALLBACK;
    }

    @Override
    protected void draw(RenderContext ctx) {
        VertexConsumer vc = ctx.buffers().getBuffer(ForkRenderTypes.GLOW);
        // Every motion is a loop of whole ticks through ctx.phase(), so it stays smooth in old worlds.
        float fade = ctx.fade();
        float s = scale;
        int main = ctx.color(0);

        // Core: three nested glows that breathe, brighter as the recipe nears completion.
        float pulse = 1 + 0.12f * Mth.sin(ctx.phase(42) * Mth.TWO_PI) + 0.25f * ctx.progress() * ctx.progress();
        int coreSeg = ctx.byLod(20, 12, 8);
        RenderKit.glow(ctx, vc, 0, 0, 0, 1.6f * s * pulse, main, 0.35f * fade, coreSeg);
        RenderKit.glow(ctx, vc, 0, 0, 0, 0.9f * s * pulse, RenderKit.brighten(main, 0.4f), 0.6f * fade, coreSeg);
        RenderKit.glow(ctx, vc, 0, 0, 0, 0.4f * s * pulse, 0xFFFFFF, 0.9f * fade, coreSeg);

        // Rings: one more per tier, each on its own tilted axis and speed.
        int ringSeg = ctx.byLod(72, 40, 20);
        int rings = 1 + tier;
        for (int i = 0; i < rings; i++) {
            float tilt = 0.35f + 0.5f * i;
            long turn = Math.round(Mth.TWO_PI / (0.02f + 0.011f * i)); // ticks per turn: 314, 203, 150, ...
            Quaternionf rot = new Quaternionf()
                    .rotateY(ctx.phase(turn) * Mth.TWO_PI * (i % 2 == 0 ? 1 : -1))
                    .rotateX(tilt)
                    .rotateZ(0.7f * i);
            float radius = s * (1.3f + 0.45f * i);
            RenderKit.ring(ctx, vc, rot, radius, s * 0.22f, ctx.color(i), 0.55f * fade, ringSeg);
        }

        // Motes and the axis beam only up close: they are what you stop to look at.
        if (ctx.lod() < 2) {
            float height = s * (2.4f + 0.4f * tier);
            RenderKit.beam(ctx, vc, new Vector3f(0, -height, 0), new Vector3f(0, height, 0), 0.25f * s,
                    main, ctx.color(1), 0.25f * fade, 0.05f * fade);
            int motes = ctx.byLod(10, 4, 0) * (tier + 1);
            float rise = ctx.phase(84);   // a mote climbs the beam in 84 ticks
            float swirl = ctx.phase(105); // and the cloud turns once in 105
            for (int i = 0; i < motes; i++) {
                float phase = (rise + i * 0.6180339f) % 1f; // golden-ratio spacing
                float y = Mth.lerp(phase, -height, height);
                float radius = s * (1.9f - 1.4f * phase);
                float angle = i * 2.39996f + swirl * Mth.TWO_PI + phase * 5f;
                float alpha = Mth.sin(phase * Mth.PI) * 0.9f * fade;
                RenderKit.glow(ctx, vc, Mth.cos(angle) * radius, y, Mth.sin(angle) * radius, 0.16f * s,
                        ctx.color(i), alpha, 6);
            }
        }
    }
}
