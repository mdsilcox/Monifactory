package dev.monifork.forkres.client.render.starlifter;

import dev.monifork.forkres.client.render.ForkRender;
import dev.monifork.forkres.client.render.ForkRenderTypes;
import dev.monifork.forkres.client.render.RenderContext;
import dev.monifork.forkres.client.render.RenderKit;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineFeature;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The star lifter's showpiece: a miniature star held in the middle of the containment gyroscope, with plasma
 * streams drawn off its surface into the omnic matrix coil nodes of the ring.
 *
 * <ul>
 * <li>The star: a solid body, nearly white on the face turned to you and darkening to a deep limb, with a burning
 * edge of light; a boiling surface (dark convection cells and bright granules that flicker and drift); a layered
 * corona with slow glare rays; and prominence loops that rise and fall.</li>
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
 * <p>Idle but formed, the lifter shows its dormant look instead: the star banked down to a small, dark ember with
 * a faint halo, the containment bands holding a low steady glow and the coil nodes dimly lit. Nothing moves. The
 * two looks cross-fade over the base class's fade time ({@link StarLifterIdle}).
 *
 * <p>Detail drops with distance (granules, prominences, sheaths and most packets go first); the base class culls
 * and fades the whole render in when the structure forms and out when it breaks.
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
    /** The dormant look's colors: the banked star's face and limb, its halo, the held fields, the coil nodes. */
    private static final int EMBER_CORE = 0x8A3410, EMBER_LIMB = 0x220803, EMBER_HALO = 0xB8471C;
    private static final int HELD_FIELD = 0x4A6C8C, IDLE_NODE = 0x9A5A2E;

    /** Unit sphere vertices (x, y, z per vertex, 4 per quad) by resolution, built once. Render thread only. */
    private static final Map<Long, float[]> SPHERES = new HashMap<>();
    /**
     * The camera-facing disc used for the star beyond near detail: ring radii (0 center to 1 rim), the limb
     * darkening term at each (the sphere's mu, sqrt(1 - r^2), worked out once), and the segment directions.
     */
    private static final float[] DISC_R = { 0, 0.45f, 0.72f, 0.9f, 1f };
    private static final float[] DISC_MU = new float[DISC_R.length];
    private static final int DISC_SEGMENTS = 20;
    private static final float[] DISC_COS = new float[DISC_SEGMENTS + 1], DISC_SIN = new float[DISC_SEGMENTS + 1];
    /** How far toward the camera the disc sits, as a share of its radius: where the sphere's face would be. */
    private static final float DISC_FORWARD = 0.6f;
    /**
     * Convection cells: rim points per cap, floats per cell (center then rim, x y z each), and the facing at which a
     * cell starts to show and is fully shown. A cap fading in at facing 0.5 has its rim at facing 0.29 or more, so
     * it stays inside the body's silhouette.
     */
    private static final int CELL_RIM = 6, CELL_FLOATS = 3 * (1 + CELL_RIM);
    private static final float CELL_FROM = 0.5f, CELL_FULL = 0.7f;

    static {
        for (int i = 0; i < DISC_R.length; i++) DISC_MU[i] = (float) Math.sqrt(1 - DISC_R[i] * DISC_R[i]);
        for (int i = 0; i <= DISC_SEGMENTS; i++) {
            DISC_COS[i] = Mth.cos(Mth.TWO_PI * i / DISC_SEGMENTS);
            DISC_SIN[i] = Mth.sin(Mth.TWO_PI * i / DISC_SEGMENTS);
        }
    }

    private final int tier;
    private final Vector3f anchor;
    private final float ringRadius;
    /** Unit directions from the star to each coil node (the same rule as geometry.js). */
    private final List<Vector3f> nodes = new ArrayList<>();
    /** Points spread evenly over the unit sphere, for the boiling surface. */
    private final Vector3f[] granules = new Vector3f[GRANULES];
    /** The convection cells' caps on the unit sphere, one per even granule, built once (see CELL_FLOATS). */
    private final float[] cells = new float[GRANULES / 2 * CELL_FLOATS];
    /** Per machine: 0 idle to 1 running, for the cross-fade between the dormant and live looks. */
    private final Map<MetaMachine, float[]> runs = new WeakHashMap<>();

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
        // Each cell: a cap of angular radius 0.13 to 0.21 round an even granule, its rim on the unit sphere.
        for (int i = 0, c = 0; i < GRANULES; i += 2, c += CELL_FLOATS) {
            Vector3f g = granules[i];
            Vector3f t1 = new Vector3f(g).cross(Math.abs(g.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0))
                    .normalize();
            Vector3f t2 = new Vector3f(g).cross(t1).normalize();
            float size = 0.13f + 0.08f * hash(i + 7);
            float ca = Mth.cos(size), sa = Mth.sin(size);
            cells[c] = g.x;
            cells[c + 1] = g.y;
            cells[c + 2] = g.z;
            for (int k = 0; k < CELL_RIM; k++) {
                float th = Mth.TWO_PI * k / CELL_RIM;
                Vector3f p = new Vector3f(g).mul(ca)
                        .add(new Vector3f(t1).mul(Mth.cos(th) * sa)).add(new Vector3f(t2).mul(Mth.sin(th) * sa));
                cells[c + 3 + 3 * k] = p.x;
                cells[c + 4 + 3 * k] = p.y;
                cells[c + 5 + 3 * k] = p.z;
            }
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

    /** Everything stays inside this: glare rays are clamped to it, so nothing pops in at the culling box's edge. */
    @Override
    protected float reach() {
        return StarLifterSizes.reach(ringRadius);
    }

    @Override
    protected int[] fallbackColors() {
        return FALLBACK;
    }

    @Override
    protected int viewDistance() {
        return 192;
    }

    /** Full detail only up close: the star is a few blocks across, so past 16 blocks the fine detail is lost. */
    @Override
    protected double lodNear() {
        return 16;
    }

    @Override
    protected double lodMid() {
        return 48;
    }

    /** Star radius in blocks: it fills the hollow inside the rings, bigger on the Mk II. */
    private float starRadius() {
        return StarLifterSizes.starRadius(tier);
    }

    private static int depthOf(GTRecipe recipe) {
        if (recipe == null || recipe.data == null || !recipe.data.contains("forkres_depth")) return 1;
        return Mth.clamp(recipe.data.getInt("forkres_depth"), 1, 3);
    }

    /** Fixed pseudo-random 0..1 per index, so every machine flickers the same way without state. */
    private static float hash(int i) {
        float x = Mth.sin(i * 12.9898f + 78.233f) * 43758.547f;
        return x - Mth.floor(x);
    }

    /** The star is part of the build: it shows, dormant or live, whenever the structure is formed. */
    @Override
    protected boolean isWorking(MetaMachine machine) {
        return machine instanceof IMultiController controller && controller.isFormed();
    }

    @Override
    protected void draw(RenderContext ctx) {
        MetaMachine machine = ctx.machine();
        boolean lifting = machine instanceof IRecipeLogicMachine rlm && rlm.getRecipeLogic().isWorking();
        // First sight (joining, a chunk loading): start in the machine's current state, not cross-fading into it.
        float[] run = runs.computeIfAbsent(machine, m -> new float[] { lifting ? 1 : 0 });
        run[0] = StarLifterIdle.step(run[0], lifting, Minecraft.getInstance().getDeltaFrameTime(), fadeTicks());

        float dormant = StarLifterIdle.dormant(run[0]) * ctx.fade();
        float active = StarLifterIdle.active(run[0]) * ctx.fade();
        if (dormant > 0.002f) drawDormant(ctx, dormant);
        if (active > 0.002f) drawLive(withFade(ctx, active));
    }

    private static RenderContext withFade(RenderContext c, float fade) {
        return new RenderContext(c.machine(), c.poseStack(), c.buffers(), c.time(), fade, c.lod(),
                c.cameraDistance(), c.progress(), c.recipe(), c.colors(), c.billboardRight(), c.billboardUp(),
                c.viewDir(), c.gameTime(), c.partialTick());
    }

    /**
     * Idle: the star banked down to a dark ember with a faint halo, the containment bands holding a low glow and
     * the coil nodes dimly lit. Static on purpose: nothing turns or pulses while the lifter stands idle. Kept cheap
     * (a flat limb-darkened disc for the ember, a few glows and coarse rings): it is what a base full of idle
     * lifters draws.
     */
    private void drawDormant(RenderContext ctx, float alpha) {
        float s = starRadius() * 0.62f;
        VertexConsumer tint = ctx.buffers().getBuffer(ForkRenderTypes.TINT);
        drawDisc(ctx, tint, s, EMBER_CORE, EMBER_LIMB, 0.97f * alpha);

        VertexConsumer glow = ctx.buffers().getBuffer(ForkRenderTypes.GLOW);
        int seg = ctx.byLod(20, 14, 10);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 1.5f, EMBER_HALO, 0.28f * alpha, seg);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 2.6f, EMBER_HALO, 0.1f * alpha, seg);

        float band = ringRadius - 0.6f;
        int ringSeg = ctx.byLod(48, 32, 20);
        RenderKit.ring(ctx, glow, new Quaternionf(), band, 0.3f, HELD_FIELD, 0.16f * alpha, ringSeg);
        RenderKit.ring(ctx, glow, new Quaternionf().rotateX(Mth.HALF_PI), band, 0.3f, HELD_FIELD, 0.12f * alpha,
                ringSeg);
        if (tier >= 2) {
            RenderKit.ring(ctx, glow, new Quaternionf().rotateZ(Mth.HALF_PI), band, 0.3f, HELD_FIELD,
                    0.12f * alpha, ringSeg);
        }

        float end = ringRadius - 0.55f;
        for (Vector3f d : nodes) {
            RenderKit.glow(ctx, glow, d.x * end, d.y * end, d.z * end, 0.55f, IDLE_NODE, 0.3f * alpha, 8);
        }
    }

    /** Running: the live star, its fields and its plasma streams. */
    private void drawLive(RenderContext ctx) {
        int depth = depthOf(ctx.recipe());
        // Deep: the star contracts and runs hotter; middle: it swells.
        float s = starRadius() * (depth == 3 ? 0.85f : depth == 2 ? StarLifterSizes.MIDDLE_SWELL : 1f)
                * (1 + 0.035f * Mth.sin(turn(ctx, 79)) + 0.015f * Mth.sin(turn(ctx, 27)));

        // The body first: a solid ball, so the star has a surface and hides the far side of its streams. Hot and
        // nearly white where it faces the camera, falling off to a deep limb. Up close a sphere; beyond that a flat
        // disc shaded the same way, set forward toward the camera like the sphere's face so it hides the glows
        // behind it the same way, at a fraction of the cost. Dark convection cells lie on the sphere's surface,
        // still in the solid pass. Asking the buffer source for another render type ends this one's batch, so no
        // consumer is kept across types.
        int core = RenderKit.brighten(ctx.color(0), 0.82f);
        int limb = RenderKit.mix(ctx.color(1), 0x000000, 0.35f);
        float alpha = 0.97f * ctx.fade();
        VertexConsumer tint = ctx.buffers().getBuffer(ForkRenderTypes.TINT);
        if (ctx.lod() == 0) {
            drawSphere(ctx, tint, s * 0.98f, 16, 24, core, limb, alpha);
            drawCells(ctx, tint, s, limb);
        } else {
            drawDisc(ctx, tint, s * 0.98f, core, limb, alpha);
        }

        VertexConsumer glow = ctx.buffers().getBuffer(ForkRenderTypes.GLOW);
        drawLimb(ctx, glow, s, RenderKit.brighten(ctx.color(1), 0.2f), 0.75f * ctx.fade());
        drawStar(ctx, glow, s, depth);
        drawFields(ctx, glow, s);
        for (int i = 0; i < nodes.size(); i++) {
            drawStream(ctx, glow, i, s, depth);
        }
        if (ctx.lod() < 2) drawProminences(ctx, glow, s, depth);
    }

    /**
     * Limb darkening: how far from limb to core a point is, from mu (1 facing the camera, 0 at the edge). A cheap
     * stand-in for sqrt(mu) that keeps the face broad and hot and drops off at the edge.
     */
    private static float limbShade(float mu) {
        return mu * (2 - mu);
    }

    /**
     * The star's surface as a sphere with limb darkening, so it reads as a ball. The unit vertices are built once
     * per resolution; each frame only shades and places them.
     */
    private static void drawSphere(RenderContext ctx, VertexConsumer vc, float radius, int lat, int lon, int core,
                                   int limb, float alpha) {
        if (alpha <= 0.002f) return;
        float[] v = unitSphere(lat, lon);
        Vector3f view = ctx.viewDir();
        Matrix4f pose = ctx.pose();
        for (int k = 0; k < v.length; k += 3) {
            float x = v[k], y = v[k + 1], z = v[k + 2];
            float mu = Math.max(0, -(x * view.x + y * view.y + z * view.z));
            RenderKit.vertex(vc, pose, x * radius, y * radius, z * radius, RenderKit.mix(limb, core, limbShade(mu)),
                    alpha);
        }
    }

    /**
     * The same shading on a flat camera-facing disc: the body beyond near detail, and the dormant ember. It sits
     * {@code DISC_FORWARD} of its radius toward the camera, where the sphere's face would be, so glows drawn round
     * the star's center are hidden behind it as they are behind the sphere, instead of adding over its face.
     */
    private static void drawDisc(RenderContext ctx, VertexConsumer vc, float radius, int core, int limb, float alpha) {
        if (alpha <= 0.002f) return;
        Vector3f r = ctx.billboardRight(), u = ctx.billboardUp();
        Vector3f o = new Vector3f(ctx.viewDir()).mul(-DISC_FORWARD * radius);
        Matrix4f pose = ctx.pose();
        for (int ring = 0; ring < DISC_R.length - 1; ring++) {
            float r0 = DISC_R[ring] * radius, r1 = DISC_R[ring + 1] * radius;
            int c0 = RenderKit.mix(limb, core, limbShade(DISC_MU[ring]));
            int c1 = RenderKit.mix(limb, core, limbShade(DISC_MU[ring + 1]));
            for (int i = 0; i < DISC_SEGMENTS; i++) {
                discVertex(vc, pose, o, r, u, r0, i, c0, alpha);
                discVertex(vc, pose, o, r, u, r0, i + 1, c0, alpha);
                discVertex(vc, pose, o, r, u, r1, i + 1, c1, alpha);
                discVertex(vc, pose, o, r, u, r1, i, c1, alpha);
            }
        }
    }

    private static void discVertex(VertexConsumer vc, Matrix4f pose, Vector3f o, Vector3f r, Vector3f u, float radius,
                                   int i, int rgb, float alpha) {
        float a = DISC_COS[i] * radius, b = DISC_SIN[i] * radius;
        RenderKit.vertex(vc, pose, o.x + r.x * a + u.x * b, o.y + r.y * a + u.y * b, o.z + r.z * a + u.z * b, rgb,
                alpha);
    }

    /**
     * The glowing limb: light added round the star's edge, strongest at the rim and gone toward the middle, so the
     * hot face stays clean and the ball has a burning edge. Up close a shell that brightens where it is seen edge
     * on (its far half is hidden by the solid body); beyond that a soft ring just in front of the disc's rim.
     */
    private void drawLimb(RenderContext ctx, VertexConsumer glow, float s, int rgb, float alpha) {
        if (alpha <= 0.002f) return;
        Matrix4f pose = ctx.pose();
        if (ctx.lod() == 0) {
            float[] v = unitSphere(16, 24);
            Vector3f view = ctx.viewDir();
            float radius = s * 1.01f;
            for (int k = 0; k < v.length; k += 3) {
                float x = v[k], y = v[k + 1], z = v[k + 2];
                float edge = 1 - Math.abs(x * view.x + y * view.y + z * view.z);
                RenderKit.vertex(glow, pose, x * radius, y * radius, z * radius, rgb, alpha * edge * edge * edge);
            }
            return;
        }
        Vector3f r = ctx.billboardRight(), u = ctx.billboardUp();
        Vector3f o = new Vector3f(ctx.viewDir()).mul(-(DISC_FORWARD * s * 0.98f + 0.02f));
        float in = s * 0.72f, mid = s * 0.99f, out = s * 1.16f;
        for (int i = 0; i < DISC_SEGMENTS; i++) {
            discVertex(glow, pose, o, r, u, in, i, rgb, 0);
            discVertex(glow, pose, o, r, u, in, i + 1, rgb, 0);
            discVertex(glow, pose, o, r, u, mid, i + 1, rgb, alpha);
            discVertex(glow, pose, o, r, u, mid, i, rgb, alpha);
            discVertex(glow, pose, o, r, u, mid, i, rgb, alpha);
            discVertex(glow, pose, o, r, u, mid, i + 1, rgb, alpha);
            discVertex(glow, pose, o, r, u, out, i + 1, rgb, 0);
            discVertex(glow, pose, o, r, u, out, i, rgb, 0);
        }
    }

    /**
     * Convection cells: soft dark patches drifting with the star's spin over the face turned to the camera, drawn
     * in the solid pass so they darken the hot surface (light added on a near-white face would not show). Each is a
     * small cap lying on the sphere just above the body, so none sticks out past the edge or sinks into the ball.
     * They fade in and out well inside the rim, so they never pop. Near detail only.
     */
    private void drawCells(RenderContext ctx, VertexConsumer tint, float s, int limb) {
        float spin = turn(ctx, 1571);
        float cs = Mth.cos(spin), sn = Mth.sin(spin);
        Vector3f view = ctx.viewDir();
        Matrix4f pose = ctx.pose();
        int dark = RenderKit.mix(limb, 0x000000, 0.25f);
        float radius = s * 1.004f;
        for (int c = 0; c < cells.length; c += CELL_FLOATS) {
            float cx = cells[c] * cs - cells[c + 2] * sn, cz = cells[c] * sn + cells[c + 2] * cs, cy = cells[c + 1];
            float facing = -(cx * view.x + cy * view.y + cz * view.z);
            if (facing < CELL_FROM) continue;
            float alpha = 0.45f * Mth.clamp((facing - CELL_FROM) / (CELL_FULL - CELL_FROM), 0, 1) * ctx.fade();
            for (int k = 0; k < CELL_RIM; k++) {
                int a = c + 3 + 3 * k, b = c + 3 + 3 * ((k + 1) % CELL_RIM);
                RenderKit.vertex(tint, pose, cx * radius, cy * radius, cz * radius, dark, alpha);
                RenderKit.vertex(tint, pose, cx * radius, cy * radius, cz * radius, dark, alpha);
                RenderKit.vertex(tint, pose, (cells[a] * cs - cells[a + 2] * sn) * radius, cells[a + 1] * radius,
                        (cells[a] * sn + cells[a + 2] * cs) * radius, dark, 0);
                RenderKit.vertex(tint, pose, (cells[b] * cs - cells[b + 2] * sn) * radius, cells[b + 1] * radius,
                        (cells[b] * sn + cells[b + 2] * cs) * radius, dark, 0);
            }
        }
    }

    /** Unit sphere vertices for {@code lat} x {@code lon} quads, 4 vertices each, built on first use. */
    private static float[] unitSphere(int lat, int lon) {
        return SPHERES.computeIfAbsent(((long) lat << 32) | lon, key -> {
            float[] v = new float[lat * lon * 12];
            int k = 0;
            for (int i = 0; i < lat; i++) {
                float t0 = Mth.PI * i / lat - Mth.HALF_PI, t1 = Mth.PI * (i + 1) / lat - Mth.HALF_PI;
                for (int j = 0; j < lon; j++) {
                    float p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
                    float[][] quad = { { t0, p0 }, { t0, p1 }, { t1, p1 }, { t1, p0 } };
                    for (float[] q : quad) {
                        float c = Mth.cos(q[0]);
                        v[k++] = Mth.cos(q[1]) * c;
                        v[k++] = Mth.sin(q[0]);
                        v[k++] = Mth.sin(q[1]) * c;
                    }
                }
            }
            return v;
        });
    }

    /**
     * This frame's angle in a loop of {@code periodTicks} ticks, 0 to 2 pi. Every motion goes through
     * {@link RenderContext#phase(long)}, so it is exact in old worlds and never jumps.
     */
    private static float turn(RenderContext ctx, long periodTicks) {
        return ctx.phase(periodTicks) * Mth.TWO_PI;
    }

    /** The whole number of ticks for one turn at {@code radiansPerTick}, for rates that vary per element. */
    private static long periodOf(float radiansPerTick) {
        return Math.max(1, Math.round(Mth.TWO_PI / radiansPerTick));
    }

    private void drawStar(RenderContext ctx, VertexConsumer glow, float s, int depth) {
        float fade = ctx.fade();
        int star = ctx.color(0);
        int corona = ctx.color(1);

        // The glow round the ball (its burning edge is drawLimb).
        int seg = ctx.byLod(32, 20, 12);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 1.55f, RenderKit.brighten(star, 0.35f), 0.32f * fade, seg);
        RenderKit.glow(ctx, glow, 0, 0, 0, s * 2.3f, corona, 0.38f * fade, seg);
        float breathe = 0.85f + 0.15f * Mth.sin(turn(ctx, 126));
        RenderKit.glow(ctx, glow, 0, 0, 0, StarLifterSizes.coronaRadius(s), corona, 0.16f * fade * breathe, seg);

        // Glare rays: long soft spikes turning slowly in the view plane, so it reads as a star from far off. They
        // stop short of reach(), the culling box, so a ray tip never pops in or out at its edge.
        Vector3f r = ctx.billboardRight(), u = ctx.billboardUp();
        int rays = ctx.byLod(10, 8, 4);
        for (int i = 0; i < rays; i++) {
            float a = i * Mth.TWO_PI / rays + turn(ctx, 1571) * (i % 2 == 0 ? 1 : -1);
            float len = StarLifterSizes.rayLength(s, hash(i), Mth.sin(turn(ctx, 209) + i), reach());
            Vector3f dir = new Vector3f(r).mul(Mth.cos(a)).add(new Vector3f(u).mul(Mth.sin(a)));
            RenderKit.beam(ctx, glow, new Vector3f(dir).mul(s * 0.6f), new Vector3f(dir).mul(len), s * 0.22f,
                    RenderKit.brighten(star, 0.4f), corona, 0.35f * fade, 0);
        }

        // The boiling surface: bright granules between the dark cells (drawCells), flickering and drifting with the
        // star's spin. Near detail only: from further off they blur into the face.
        if (ctx.lod() == 0) {
            float spin = turn(ctx, 1571);
            float cs = Mth.cos(spin), sn = Mth.sin(spin);
            Vector3f view = ctx.viewDir();
            for (int i = 1; i < GRANULES; i += 2) {
                Vector3f g = granules[i];
                float x = g.x * cs - g.z * sn, z = g.x * sn + g.z * cs, y = g.y;
                float facing = -(x * view.x + y * view.y + z * view.z);
                if (facing < 0.15f) continue;
                float flicker = 0.5f + 0.5f * Mth.sin(turn(ctx, periodOf(0.07f + 0.09f * hash(i))) + hash(i + 97) * 40);
                int c = RenderKit.mix(star, depth == 3 ? 0xFFFFFF : corona, hash(i + 31) * 0.6f);
                RenderKit.glow(ctx, glow, x * s * 1.02f, y * s * 1.02f, z * s * 1.02f,
                        s * (0.12f + 0.08f * hash(i + 7)), RenderKit.brighten(c, 0.5f * flicker),
                        0.65f * flicker * facing * fade, 8);
            }
        }
    }

    /** Glowing bands inside the physical rings, and fast inner rings around the star. */
    private void drawFields(RenderContext ctx, VertexConsumer glow, float s) {
        float fade = ctx.fade();
        int seg = ctx.byLod(96, 56, 32);
        float band = ringRadius - 0.6f;
        List<Quaternionf> planes = new ArrayList<>();
        planes.add(new Quaternionf()); // equator (XZ)
        planes.add(new Quaternionf().rotateX(Mth.HALF_PI)); // meridian across the front (XY)
        if (tier >= 2) planes.add(new Quaternionf().rotateZ(Mth.HALF_PI)); // second meridian (YZ)
        for (int p = 0; p < planes.size(); p++) {
            int c = ctx.color(2 + p);
            float pulse = 0.75f + 0.25f * Mth.sin(turn(ctx, 52) + p * 2.1f);
            RenderKit.ring(ctx, glow, planes.get(p), band, 0.45f, c, 0.38f * pulse * fade, seg);
            if (ctx.lod() < 2) {
                // Charge running round the band.
                int sparks = ctx.byLod(10, 5, 0) * (1 + tier);
                for (int k = 0; k < sparks; k++) {
                    float a = turn(ctx, periodOf(0.035f + 0.01f * p)) * (p % 2 == 0 ? 1 : -1)
                            + k * Mth.TWO_PI / sparks;
                    Vector3f pos = planes.get(p).transform(new Vector3f(Mth.cos(a) * band, 0, Mth.sin(a) * band));
                    RenderKit.glow(ctx, glow, pos.x, pos.y, pos.z, 0.28f, RenderKit.brighten(c, 0.5f), 0.7f * fade, 8);
                }
            }
        }
        // The inner magnetic bottle: rings tilted on their own axes, spinning fast round the star.
        int inner = 2 + tier - 1;
        for (int i = 0; i < inner; i++) {
            Quaternionf rot = new Quaternionf()
                    .rotateY(turn(ctx, periodOf(0.05f + 0.02f * i)) * (i % 2 == 0 ? 1 : -1))
                    .rotateX(0.5f + 0.9f * i)
                    .rotateZ(0.4f * i);
            RenderKit.ring(ctx, glow, rot, s * (1.7f + 0.3f * i), s * 0.12f, ctx.color(1 + i), 0.4f * fade, seg / 2);
        }
    }

    /** One plasma stream from the star's surface out to coil node {@code i}. */
    private void drawStream(RenderContext ctx, VertexConsumer glow, int i, float s, int depth) {
        float fade = ctx.fade();
        Vector3f d = nodes.get(i);
        int c = ctx.color(2 + i % 3);
        int hot = RenderKit.brighten(ctx.color(0), 0.3f);
        // Deeper layers come up in thicker, slower streams from further down.
        float root = depth == 3 ? 0.75f : 0.95f;
        float width = s * (depth == 3 ? 0.5f : depth == 2 ? 0.38f : 0.26f);
        // Ticks for a packet to ride from the star to the node.
        long ride = depth == 3 ? 125 : depth == 2 ? 83 : 56;
        float end = ringRadius - 0.55f;

        Vector3f p1 = new Vector3f(d).cross(Math.abs(d.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize();
        Vector3f p2 = new Vector3f(d).cross(p1).normalize();
        float swayA = turn(ctx, 209) + i * 1.7f;
        float sheathSpin = turn(ctx, 25);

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
                    Vector3f a0 = sheath(prev, p1, p2, u0, w * 1.6f, sheathSpin, strand);
                    Vector3f a1 = sheath(next, p1, p2, u, w * 1.6f, sheathSpin, strand);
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
                float a = turn(ctx, 42) + v * Mth.HALF_PI;
                Vector3f o = new Vector3f(p1).mul(Mth.cos(a) * width * 1.4f).add(new Vector3f(p2).mul(Mth.sin(a) * width * 1.4f)).add(base);
                RenderKit.glow(ctx, glow, o.x, o.y, o.z, width * 0.6f, 0xE8F0FF, 0.6f * fade, 8);
            }
        }

        // Packets of plasma riding out to the node.
        int packets = ctx.byLod(7, 4, 2);
        for (int k = 0; k < packets; k++) {
            float u = (ctx.phase(ride) + (float) k / packets + hash(i)) % 1f;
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

    private static Vector3f sheath(Vector3f center, Vector3f p1, Vector3f p2, float u, float radius, float spin,
                                   int strand) {
        float a = u * 14 + spin + strand * Mth.PI;
        return new Vector3f(center).add(new Vector3f(p1).mul(Mth.cos(a) * radius)).add(new Vector3f(p2).mul(Mth.sin(a) * radius));
    }

    /** Loops of plasma that rise off the surface and fall back, more of them on the middle layer. */
    private void drawProminences(RenderContext ctx, VertexConsumer glow, float s, int depth) {
        float fade = ctx.fade();
        int count = (depth == 2 ? 5 : 3) + tier;
        int segs = ctx.byLod(14, 8, 0);
        if (segs == 0) return;
        int c = RenderKit.brighten(ctx.color(1), 0.25f);
        for (int i = 0; i < count; i++) {
            float life = (ctx.phase(167) + hash(i + 11)) % 1f;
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
