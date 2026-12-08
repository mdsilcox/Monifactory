package dev.monifork.forkres.client.render.starlifter;

import dev.monifork.forkres.client.render.ForkRender;
import dev.monifork.forkres.client.render.ForkRenderTypes;
import dev.monifork.forkres.client.render.RenderContext;
import dev.monifork.forkres.client.render.RenderKit;

import com.gregtechceu.gtceu.api.machine.feature.IMachineFeature;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderType;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The star lifter's showpiece: a miniature star held in the middle of the containment gyroscope, with plasma
 * streams drawn off its surface into the omnic matrix coil nodes of the ring.
 *
 * <ul>
 * <li>The star: a solid body with a boiling surface (granules that flicker and drift), a bright limb, a layered
 * corona with slow glare rays, and prominence loops that rise and fall.</li>
 * <li>Plasma streams: one per coil node (4 on the Mk I; 8 plus a polar jet on the Mk II), each a twisting tube of
 * light that is thick where it leaves the star and narrows into its node, with packets of plasma riding out
 * along it and a magnetic sheath spiraling round it.</li>
 * <li>Containment fields: glowing bands inside the physical rings with charge running round them, and fast inner
 * rings around the star, one more on the Mk II.</li>
 * </ul>
 *
 * <p>The depth setting (recipe data {@code forkres_depth}) changes the star and the streams: shallow is a calm
 * yellow-white star with thin, fast streams of pale gas; middle an orange star with more prominences and green and
 * red streams; deep a contracted blue-white star with thick, slow gold streams pulled from vortices in its
 * surface. Colors come from the recipe ({@code forkres_colors}: star, corona, then the stream colors).
 *
 * <p>Detail drops with distance (granules, prominences, sheaths and most packets go first); the base class culls,
 * fades and stops drawing when the machine idles.
 */
public class StarLifterRender extends ForkRender<StarLifterRender> {

    public static final Codec<StarLifterRender> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 2).optionalFieldOf("tier", 1).forGetter(r -> r.tier),
            ExtraCodecs.VECTOR3F.optionalFieldOf("anchor", new Vector3f(0, 6, 5)).forGetter(r -> r.anchor),
            Codec.floatRange(2f, 32f).optionalFieldOf("ring_radius", 5f).forGetter(r -> r.ringRadius))
            .apply(i, StarLifterRender::new));
    public static final DynamicRenderType<IMachineFeature, StarLifterRender> TYPE = new DynamicRenderType<>(CODEC);

    /** Shallow-layer colors, for a recipe that carries none: star, corona, streams. */
    private static final int[] FALLBACK = { 0xFFE9A8, 0xFFB347, 0xBFE3FF, 0xFFF4D6, 0x9FD0FF };
    private static final int GRANULES = 96;

    private final int tier;
    private final Vector3f anchor;
    private final float ringRadius;
    /** Unit directions from the star to each coil node (the same rule as geometry.js). */
    private final List<Vector3f> nodes = new ArrayList<>();
    /** Points spread evenly over the unit sphere, for the boiling surface. */
    private final Vector3f[] granules = new Vector3f[GRANULES];

    public StarLifterRender(int tier, Vector3f anchor, float ringRadius) {
        this.tier = tier;
        this.anchor = new Vector3f(anchor);
        this.ringRadius = ringRadius;
        nodes.add(new Vector3f(1, 0, 0));
        nodes.add(new Vector3f(-1, 0, 0));
        nodes.add(new Vector3f(0, 0, 1));
        nodes.add(new Vector3f(0, 0, -1));
        if (tier >= 2) {
            float d = Mth.SQRT_OF_TWO / 2;
            nodes.add(new Vector3f(d, 0, d));
            nodes.add(new Vector3f(-d, 0, d));
            nodes.add(new Vector3f(d, 0, -d));
            nodes.add(new Vector3f(-d, 0, -d));
            nodes.add(new Vector3f(0, 1, 0));
        }
        float golden = Mth.PI * (3 - Mth.sqrt(5));
        for (int i = 0; i < GRANULES; i++) {
            float y = 1 - 2 * (i + 0.5f) / GRANULES;
            float r = Mth.sqrt(1 - y * y);
            granules[i] = new Vector3f(Mth.cos(golden * i) * r, y, Mth.sin(golden * i) * r);
        }
    }

    @Override
    public @NotNull DynamicRenderType<IMachineFeature, StarLifterRender> getType() {
        return TYPE;
    }

    @Override
    protected Vector3f anchor() {
        return anchor;
    }

    @Override
    protected float reach() {
        return ringRadius + 1.5f;
    }

    @Override
    protected int[] fallbackColors() {
        return FALLBACK;
    }

    @Override
    protected int viewDistance() {
        return 192;
    }

    /** Star radius in blocks: it fills the hollow inside the rings, bigger on the Mk II. */
    private float starRadius() {
        return tier >= 2 ? 2.1f : 1.5f;
    }

    private static int depthOf(GTRecipe recipe) {
        if (recipe == null || recipe.data == null || !recipe.data.contains("forkres_depth")) return 1;
        return Mth.clamp(recipe.data.getInt("forkres_depth"), 1, 3);
    }

    /** Ticks after which the animation clock wraps (100 minutes); one frame jumps when it does. */
    private static final long ANIM_PERIOD = 120_000L;

    /**
     * Animation clock kept small. Mth.sin stops changing once its argument passes about 2e5 radians, and a float
     * world time loses the partial tick in old worlds, so the phase is taken from the long game time modulo a
     * period, plus the frame's partial tick.
     */
    private static float animTime(RenderContext ctx) {
        long gameTime = ctx.machine().getLevel() == null ? 0 : ctx.machine().getLevel().getGameTime();
        return (gameTime % ANIM_PERIOD) + Minecraft.getInstance().getFrameTime();
    }

    /** Fixed pseudo-random 0..1 per index, so every machine flickers the same way without state. */
    private static float hash(int i) {
        float x = Mth.sin(i * 12.9898f + 78.233f) * 43758.547f;
        return x - Mth.floor(x);
    }

    @Override
    protected void draw(RenderContext ctx) {
        int depth = depthOf(ctx.recipe());
        float t = animTime(ctx);
        // Deep: the star contracts and runs hotter; middle: it swells.
        float s = starRadius() * (depth == 3 ? 0.85f : depth == 2 ? 1.08f : 1f)
                * (1 + 0.035f * Mth.sin(t * 0.08f) + 0.015f * Mth.sin(t * 0.23f));

        // The body first: a solid ball, so the star has a surface and hides the far side of its streams. Asking
        // the buffer source for another render type ends this one's batch, so no consumer is kept across types.
        VertexConsumer tint = ctx.buffers().getBuffer(ForkRenderTypes.TINT);
        drawBody(ctx, tint, s * 0.98f, ctx.byLod(18, 12, 8), ctx.byLod(28, 18, 12));

        VertexConsumer glow = ctx.buffers().getBuffer(ForkRenderTypes.GLOW);
        drawStar(ctx, glow, s, depth);
        drawFields(ctx, glow, s);
        for (int i = 0; i < nodes.size(); i++) {
            drawStream(ctx, glow, i, s, depth);
        }
        if (ctx.lod() < 2) drawProminences(ctx, glow, s, depth);
    }

    /**
     * The star's surface with limb darkening: hot and pale where it faces the camera, deeper and redder toward the
     * edge, so it reads as a ball rather than a flat disc.
     */
    private static void drawBody(RenderContext ctx, VertexConsumer vc, float radius, int latSegments,
                                 int lonSegments) {
        float alpha = 0.97f * ctx.fade();
        if (alpha <= 0.002f) return;
        int core = RenderKit.brighten(ctx.color(0), 0.45f);
        int limb = RenderKit.mix(ctx.color(1), 0x000000, 0.2f);
        Vector3f view = ctx.viewDir();
        Matrix4f pose = ctx.pose();
        Vector3f[] quad = new Vector3f[4];
        for (int i = 0; i < latSegments; i++) {
            float t0 = Mth.PI * i / latSegments - Mth.HALF_PI, t1 = Mth.PI * (i + 1) / latSegments - Mth.HALF_PI;
            for (int j = 0; j < lonSegments; j++) {
                float p0 = Mth.TWO_PI * j / lonSegments, p1 = Mth.TWO_PI * (j + 1) / lonSegments;
                quad[0] = unit(t0, p0);
                quad[1] = unit(t0, p1);
                quad[2] = unit(t1, p1);
                quad[3] = unit(t1, p0);
                for (Vector3f n : quad) {
                    float mu = Math.max(0, -n.dot(view));
                    int c = RenderKit.mix(limb, core, (float) Math.sqrt(mu));
                    RenderKit.vertex(vc, pose, n.x * radius, n.y * radius, n.z * radius, c, alpha);
                }
            }
        }
    }

    private static Vector3f unit(float lat, float lon) {
        float r = Mth.cos(lat);
        return new Vector3f(Mth.cos(lon) * r, Mth.sin(lat), Mth.sin(lon) * r);
    }

    private void drawStar(RenderContext ctx, VertexConsumer glow, float s, int depth) {
        float t = animTime(ctx);
        float fade = ctx.fade();
        int star = ctx.color(0);
        int corona = ctx.color(1);

        // The bright limb and the glow round it.
        int lat = ctx.byLod(18, 12, 8), lon = ctx.byLod(28, 18, 12);
        RenderKit.sphere(ctx, glow, s * 1.04f, star, 0.16f * fade, lat, lon);
        int seg = ctx.byLod(32, 20, 12);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 1.55f, RenderKit.brighten(star, 0.35f), 0.32f * fade, seg);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 2.3f, corona, 0.38f * fade, seg);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 3.4f, corona, 0.16f * fade * (0.85f + 0.15f * Mth.sin(t * 0.05f)), seg);

        // Glare rays: long soft spikes turning slowly in the view plane, so it reads as a star from far off.
        Vector3f r = ctx.billboardRight(), u = ctx.billboardUp();
        int rays = ctx.byLod(10, 8, 4);
        for (int i = 0; i < rays; i++) {
            float a = i * Mth.TWO_PI / rays + t * 0.004f * (i % 2 == 0 ? 1 : -1);
            float len = s * (2.4f + 1.1f * hash(i) + 0.4f * Mth.sin(t * 0.03f + i));
            Vector3f dir = new Vector3f(r).mul(Mth.cos(a)).add(new Vector3f(u).mul(Mth.sin(a)));
            RenderKit.beam(ctx, glow, new Vector3f(dir).mul(s * 0.6f), new Vector3f(dir).mul(len), s * 0.22f,
                    RenderKit.brighten(star, 0.4f), corona, 0.35f * fade, 0);
        }

        // The boiling surface: granules on the side facing the camera, drifting with the star's spin.
        if (ctx.lod() == 0 || ctx.lod() == 1) {
            int count = ctx.byLod(GRANULES, GRANULES / 2, 0);
            float spin = t * 0.004f;
            float cs = Mth.cos(spin), sn = Mth.sin(spin);
            Vector3f view = ctx.viewDir();
            for (int i = 0; i < count; i++) {
                Vector3f g = granules[i * GRANULES / count];
                float x = g.x * cs - g.z * sn, z = g.x * sn + g.z * cs, y = g.y;
                float facing = -(x * view.x + y * view.y + z * view.z);
                if (facing < 0.15f) continue;
                float flicker = 0.5f + 0.5f * Mth.sin(t * (0.07f + 0.09f * hash(i)) + hash(i + 97) * 40);
                int c = RenderKit.mix(star, depth == 3 ? 0xFFFFFF : corona, hash(i + 31) * 0.6f);
                RenderKit.glow(ctx, glow, x * s * 1.01f, y * s * 1.01f,
                        z * s * 1.01f, s * (0.2f + 0.12f * hash(i + 7)), RenderKit.brighten(c, 0.3f * flicker),
                        0.45f * flicker * facing * fade, 8);
            }
        }
    }

    /** Glowing bands inside the physical rings, and fast inner rings around the star. */
    private void drawFields(RenderContext ctx, VertexConsumer glow, float s) {
        float t = animTime(ctx);
        float fade = ctx.fade();
        int seg = ctx.byLod(96, 56, 32);
        float band = ringRadius - 0.6f;
        List<Quaternionf> planes = new ArrayList<>();
        planes.add(new Quaternionf()); // equator (XZ)
        planes.add(new Quaternionf().rotateX(Mth.HALF_PI)); // meridian across the front (XY)
        if (tier >= 2) planes.add(new Quaternionf().rotateZ(Mth.HALF_PI)); // second meridian (YZ)
        for (int p = 0; p < planes.size(); p++) {
            int c = ctx.color(2 + p);
            float pulse = 0.75f + 0.25f * Mth.sin(t * 0.12f + p * 2.1f);
            RenderKit.ring(ctx, glow, planes.get(p), band, 0.45f, c, 0.38f * pulse * fade, seg);
            if (ctx.lod() < 2) {
                // Charge running round the band.
                int sparks = ctx.byLod(10, 5, 0) * (1 + tier);
                for (int k = 0; k < sparks; k++) {
                    float a = t * (0.035f + 0.01f * p) * (p % 2 == 0 ? 1 : -1) + k * Mth.TWO_PI / sparks;
                    Vector3f pos = planes.get(p).transform(new Vector3f(Mth.cos(a) * band, 0, Mth.sin(a) * band));
                    RenderKit.glow(ctx, glow, pos.x, pos.y, pos.z, 0.28f, RenderKit.brighten(c, 0.5f), 0.7f * fade, 8);
                }
            }
        }
        // The inner magnetic bottle: rings tilted on their own axes, spinning fast round the star.
        int inner = 2 + tier - 1;
        for (int i = 0; i < inner; i++) {
            Quaternionf rot = new Quaternionf()
                    .rotateY(t * (0.05f + 0.02f * i) * (i % 2 == 0 ? 1 : -1))
                    .rotateX(0.5f + 0.9f * i)
                    .rotateZ(0.4f * i);
            RenderKit.ring(ctx, glow, rot, s * (1.7f + 0.3f * i), s * 0.12f, ctx.color(1 + i), 0.4f * fade, seg / 2);
        }
    }

    /** One plasma stream from the star's surface out to coil node {@code i}. */
    private void drawStream(RenderContext ctx, VertexConsumer glow, int i, float s, int depth) {
        float t = animTime(ctx);
        float fade = ctx.fade();
        Vector3f d = nodes.get(i);
        int c = ctx.color(2 + i % 3);
        int hot = RenderKit.brighten(ctx.color(0), 0.3f);
        // Deeper layers come up in thicker, slower streams from further down.
        float root = depth == 3 ? 0.75f : 0.95f;
        float width = s * (depth == 3 ? 0.5f : depth == 2 ? 0.38f : 0.26f);
        float speed = depth == 3 ? 0.008f : depth == 2 ? 0.012f : 0.018f;
        float end = ringRadius - 0.55f;

        Vector3f p1 = new Vector3f(d).cross(Math.abs(d.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize();
        Vector3f p2 = new Vector3f(d).cross(p1).normalize();
        float swayA = t * 0.03f + i * 1.7f;

        int segs = ctx.byLod(18, 10, 5);
        Vector3f prev = path(d, p1, p2, s * root, end, 0, swayA);
        for (int k = 1; k <= segs; k++) {
            float u = (float) k / segs;
            Vector3f next = path(d, p1, p2, s * root, end, u, swayA);
            float u0 = (float) (k - 1) / segs;
            float w = Mth.lerp((u0 + u) / 2, width, 0.14f);
            RenderKit.beam(ctx, glow, prev, next, w, RenderKit.mix(hot, c, u0), RenderKit.mix(hot, c, u),
                    0.7f * fade, 0.7f * fade);
            // A bright thin core along the middle of the tube.
            RenderKit.beam(ctx, glow, prev, next, w * 0.3f, 0xFFFFFF, RenderKit.brighten(c, 0.6f),
                    0.45f * fade, 0.3f * fade);
            if (ctx.lod() == 0) {
                // The magnetic sheath: two strands spiraling round the tube.
                for (int strand = 0; strand < 2; strand++) {
                    Vector3f a0 = sheath(prev, p1, p2, u0, w * 1.6f, t, strand);
                    Vector3f a1 = sheath(next, p1, p2, u, w * 1.6f, t, strand);
                    RenderKit.beam(ctx, glow, a0, a1, 0.05f, c, c, 0.4f * fade, 0.4f * fade);
                }
            }
            prev = next;
        }

        // Where the plasma leaves the star: a hot spot, and on the deep layer a vortex drilling into the surface.
        Vector3f base = new Vector3f(d).mul(s * 1.02f);
        RenderKit.glow(ctx, glow, base.x, base.y, base.z, width * 2.2f, hot, 0.55f * fade, 12);
        if (depth == 3 && ctx.lod() < 2) {
            for (int v = 0; v < 4; v++) {
                float a = t * 0.15f + v * Mth.HALF_PI;
                Vector3f o = new Vector3f(p1).mul(Mth.cos(a) * width * 1.4f).add(new Vector3f(p2).mul(Mth.sin(a) * width * 1.4f)).add(base);
                RenderKit.glow(ctx, glow, o.x, o.y, o.z, width * 0.6f, 0xE8F0FF, 0.6f * fade, 8);
            }
        }

        // Packets of plasma riding out to the node.
        int packets = ctx.byLod(7, 4, 2);
        for (int k = 0; k < packets; k++) {
            float u = (t * speed + (float) k / packets + hash(i)) % 1f;
            Vector3f pos = path(d, p1, p2, s * root, end, u, swayA);
            float a = Mth.sin(u * Mth.PI);
            RenderKit.glow(ctx, glow, pos.x, pos.y, pos.z, width * (1.3f - 0.8f * u) + 0.12f,
                    RenderKit.brighten(c, 0.55f), 0.85f * a * fade, 10);
        }

        // The node: it brightens as the run fills it.
        Vector3f n = new Vector3f(d).mul(end);
        float charge = 0.55f + 0.45f * ctx.progress();
        RenderKit.glow(ctx, glow, n.x, n.y, n.z, 0.95f, c, 0.55f * charge * fade, 16);
        RenderKit.glow(ctx, glow, n.x, n.y, n.z, 0.38f, 0xFFFFFF, 0.8f * charge * fade, 12);
    }

    /** A point on stream {@code d} at {@code u} (0 at the star, 1 at the node), swaying side to side mid-way. */
    private static Vector3f path(Vector3f d, Vector3f p1, Vector3f p2, float from, float to, float u, float swayA) {
        float along = Mth.lerp(u, from, to);
        float sway = Mth.sin(u * Mth.PI) * 0.45f;
        float twist = swayA + u * 2.5f;
        return new Vector3f(d).mul(along)
                .add(new Vector3f(p1).mul(Mth.cos(twist) * sway))
                .add(new Vector3f(p2).mul(Mth.sin(twist) * sway));
    }

    private static Vector3f sheath(Vector3f center, Vector3f p1, Vector3f p2, float u, float radius, float t, int strand) {
        float a = u * 14 + t * 0.25f + strand * Mth.PI;
        return new Vector3f(center).add(new Vector3f(p1).mul(Mth.cos(a) * radius)).add(new Vector3f(p2).mul(Mth.sin(a) * radius));
    }

    /** Loops of plasma that rise off the surface and fall back, more of them on the middle layer. */
    private void drawProminences(RenderContext ctx, VertexConsumer glow, float s, int depth) {
        float t = animTime(ctx);
        float fade = ctx.fade();
        int count = (depth == 2 ? 5 : 3) + tier;
        int segs = ctx.byLod(14, 8, 0);
        if (segs == 0) return;
        int c = RenderKit.brighten(ctx.color(1), 0.25f);
        for (int i = 0; i < count; i++) {
            float life = (t * 0.006f + hash(i + 11)) % 1f;
            float height = s * (0.45f + 0.5f * hash(i + 3)) * Mth.sin(life * Mth.PI);
            float alpha = Mth.sin(life * Mth.PI) * 0.6f * fade;
            Vector3f a = granules[(int) (hash(i + 5) * GRANULES) % GRANULES];
            Vector3f side = new Vector3f(a).cross(new Vector3f(0, 1, 0));
            if (side.lengthSquared() < 1e-4f) side.set(1, 0, 0);
            side.normalize();
            Vector3f b = new Vector3f(a).add(new Vector3f(side).mul(0.45f)).normalize();
            Vector3f prev = null;
            for (int k = 0; k <= segs; k++) {
                float u = (float) k / segs;
                Vector3f dir = new Vector3f(a).lerp(b, u).normalize();
                Vector3f pt = dir.mul(s + height * Mth.sin(u * Mth.PI));
                if (prev != null) RenderKit.beam(ctx, glow, prev, pt, s * 0.09f, c, c, alpha, alpha);
                prev = pt;
            }
        }
    }
}
