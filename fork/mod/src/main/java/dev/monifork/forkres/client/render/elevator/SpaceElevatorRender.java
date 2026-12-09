package dev.monifork.forkres.client.render.elevator;

import dev.monifork.forkres.client.render.ForkRender;
import dev.monifork.forkres.client.render.ForkRenderTypes;
import dev.monifork.forkres.client.render.RenderContext;
import dev.monifork.forkres.client.render.RenderKit;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineFeature;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderType;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The space elevator: a Zenithium tether rising from the station's column into the sky, with blinking navigation
 * lights and waystation rings along it, so a built elevator looks finished even while idle. While it runs, climber
 * pods ride the tether (up empty, down glowing with their cargo's colors) and the running module's ring in the
 * station pad lights up and turns: amber for planetary freight, pale blue for the space pump. Mk II has a thicker
 * tether, a second waystation, more pods and a third ring.
 *
 * <p>Local space (see {@link RenderContext}): the anchor is the foot of the tether in the middle of the pad, level
 * with the controller. The structure's tether column ends {@code columnTop} blocks above it; the render takes over
 * from there.
 */
public class SpaceElevatorRender extends ForkRender<SpaceElevatorRender> {

    public static final Codec<SpaceElevatorRender> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 2).optionalFieldOf("tier", 1).forGetter(r -> r.tier),
            ExtraCodecs.VECTOR3F.optionalFieldOf("anchor", new Vector3f(0, 0, 6)).forGetter(r -> r.anchor),
            Codec.FLOAT.optionalFieldOf("column_top", 16.5f).forGetter(r -> r.columnTop))
            .apply(i, SpaceElevatorRender::new));
    public static final DynamicRenderType<IMachineFeature, SpaceElevatorRender> TYPE = new DynamicRenderType<>(CODEC);

    /** How far above the world's build limit the drawn tether ends (it fades out on the way). */
    static final float ABOVE_BUILD_LIMIT = 256;
    /** Pods climb from the column to this height above the anchor, fading out as they leave. */
    static final float POD_CEILING = 150;

    /** Animation periods, in ticks. */
    static final long PULSE_PERIOD = 440, BLINK_PERIOD = 60, WAYSTATION_PERIOD = 1600, RING_PERIOD = 200,
            POD_PERIOD = 400;

    static final int TETHER = 0xE4E8EC;      // Zenithium (silver white since the Lunar Gantry look)
    static final int TETHER_GLOW = 0xFFE6A0; // warm light, after the gantry's gold foil
    static final int NAV_LIGHT = 0xFF3B30;
    static final int POD_HULL = 0xCFCBC0;  // regolith ceramic, like the station
    static final int[] MODULE_COLORS = { 0xFFB347, 0x8FC8FF }; // freight, pump
    private static final int[] FALLBACK = { 0xFFB347, 0xC2643A, 0x9CD3EA };

    private final int tier;
    private final Vector3f anchor;
    /** Top face of the structure's tether column above the anchor (geometry.js columnTop): the drawn tether starts here. */
    private final float columnTop;
    /**
     * Per machine: {run fade 0 to 1, waystation turns, pad ring turns, tether pulse climb (0 to 1 of a cycle)}.
     * The turns and the climb advance by the run fade each frame, so they ease to a stop when the machine goes idle
     * and start again where they left off, never jumping.
     */
    private final Map<MetaMachine, float[]> states = new WeakHashMap<>();

    public SpaceElevatorRender(int tier, Vector3f anchor, float columnTop) {
        this.columnTop = columnTop;
        this.tier = tier;
        this.anchor = new Vector3f(anchor);
    }

    @Override
    public @NotNull DynamicRenderType<IMachineFeature, SpaceElevatorRender> getType() {
        return TYPE;
    }

    @Override
    protected Vector3f anchor() {
        return anchor;
    }

    @Override
    protected float reach() {
        return tier >= 2 ? 9 : 7; // the pad's radius plus one
    }

    @Override
    protected int[] fallbackColors() {
        return FALLBACK;
    }

    @Override
    protected int viewDistance() {
        return 192;
    }

    /** The tether is part of the building: it shows whenever the structure is formed, running or not. */
    @Override
    protected boolean isWorking(MetaMachine machine) {
        return machine instanceof IMultiController controller && controller.isFormed();
    }

    /**
     * Draw even when the controller's own chunk section is off screen, like a beacon: otherwise the tether vanishes
     * as soon as you look up along it. Formation and distance are still checked by shouldRender, and the frustum
     * check still uses the tall box below.
     */
    @Override
    public boolean shouldRenderOffScreen(IMachineFeature machine) {
        return true;
    }

    /** A tall box: the station plus the whole tether, so it isn't culled while you look up at it. */
    @Override
    public AABB getRenderBoundingBox(IMachineFeature feature) {
        MetaMachine machine = feature.self();
        Vec3 c = anchorWorld(machine);
        double top = topWorldY(machine);
        double r = reach() + 2 * tier; // waystation rings reach a little wider than the pad
        return new AABB(c.x - r, c.y - 2, c.z - r, c.x + r, Math.max(top, c.y + POD_CEILING), c.z + r);
    }

    private double topWorldY(MetaMachine machine) {
        return machine.getLevel() == null ? 512 : machine.getLevel().getMaxBuildHeight() + ABOVE_BUILD_LIMIT;
    }

    @Override
    protected void draw(RenderContext ctx) {
        MetaMachine machine = ctx.machine();
        float[] state = step(machine);
        float run = state[0];
        float topLocal = (float) (topWorldY(machine) - anchorWorld(machine).y);
        int module = moduleOf(ctx);

        // All solid geometry first, then all light: fetching a buffer can flush the other one, so never write to
        // a buffer fetched before the last switch.
        VertexConsumer tint = ctx.buffers().getBuffer(ForkRenderTypes.TINT);
        drawTether(ctx, tint, topLocal);
        drawPods(ctx, tint, run, module);
        drawWaystationHulls(ctx, tint);

        VertexConsumer glow = ctx.buffers().getBuffer(ForkRenderTypes.GLOW);
        drawTetherGlow(ctx, glow, topLocal, run, state[3]);
        drawNavLights(ctx, glow, topLocal);
        drawWaystations(ctx, glow, run, module, state[1]);
        drawStationRings(ctx, glow, run, module, state[2]);
        drawPodLights(ctx, glow, run, module);
    }

    /** 0 freight, 1 pump, -1 none: from the running (or last) recipe's "forkres_module" data. */
    private static int moduleOf(RenderContext ctx) {
        if (ctx.recipe() == null || !ctx.recipe().data.contains("forkres_module")) return -1;
        return Mth.clamp(ctx.recipe().data.getInt("forkres_module"), 0, MODULE_COLORS.length - 1);
    }

    /**
     * Fades the running effects in and out separately from the always-on tether, and advances the animations that
     * only move while the machine runs.
     */
    private float[] step(MetaMachine machine) {
        float[] f = states.computeIfAbsent(machine, m -> new float[4]);
        boolean running = machine instanceof IRecipeLogicMachine rlm && rlm.getRecipeLogic().isWorking();
        float dt = Minecraft.getInstance().getDeltaFrameTime();
        f[0] = Mth.clamp(f[0] + (running ? dt : -dt) / fadeTicks(), 0, 1);
        float moving = dt * f[0];
        f[1] = (f[1] + moving / WAYSTATION_PERIOD) % 1f;
        f[2] = (f[2] + moving / RING_PERIOD) % 1f;
        f[3] = (f[3] + moving / PULSE_PERIOD) % 1f;
        return f;
    }

    private float tetherHalfWidth() {
        return tier >= 2 ? 0.28f : 0.2f;
    }

    // The cable: a solid dark strip facing the camera, fading out high in the sky.
    private void drawTether(RenderContext ctx, VertexConsumer vc, float topLocal) {
        int segments = ctx.byLod(24, 12, 6);
        float w = tetherHalfWidth() * (ctx.lod() == 2 ? 1.6f : 1f); // stays visible as a line from afar
        for (int i = 0; i < segments; i++) {
            float y0 = Mth.lerp((float) i / segments, columnTop, topLocal);
            float y1 = Mth.lerp((float) (i + 1) / segments, columnTop, topLocal);
            float a0 = 0.95f * (1 - (float) i / segments);
            float a1 = 0.95f * (1 - (float) (i + 1) / segments);
            strip(ctx, vc, y0, y1, w, TETHER, a0, a1);
        }
    }

    // A faint core of light along the tether, brighter while running, with light pulses climbing it while it runs.
    // Idle, only the steady core stays.
    private void drawTetherGlow(RenderContext ctx, VertexConsumer vc, float topLocal, float run, float pulseCycle) {
        float core = 0.10f + 0.25f * run;
        Vector3f from = new Vector3f(0, 1.5f, 0); // from the anchor pad, up through the tether column
        Vector3f to = new Vector3f(0, Math.min(topLocal, 260), 0);
        RenderKit.beam(ctx, vc, from, to, tetherHalfWidth() * 2.2f, TETHER_GLOW, TETHER_GLOW, core, 0);
        if (run <= 0) return;
        int pulses = ctx.byLod(10, 6, 3);
        // 220 blocks a cycle at full speed; the climb eases in and out with the run fade (see step).
        float climb = pulseCycle * 220f;
        for (int i = 0; i < pulses; i++) {
            float y = columnTop + ((climb + i * 37f) % 220f);
            float a = 0.7f * run * (1 - y / 240f);
            RenderKit.glow(ctx, vc, 0, y, 0, 0.6f + 0.3f * tier, TETHER_GLOW, a, 8);
        }
    }

    // Blinking red lights every 24 blocks up the tether, like a radio mast: they make it read as built by day.
    private void drawNavLights(RenderContext ctx, VertexConsumer vc, float topLocal) {
        float blink = phase(ctx, BLINK_PERIOD) < 0.4f ? 1 : 0.15f;
        int count = ctx.byLod(10, 7, 5);
        for (int i = 0; i < count; i++) {
            float y = columnTop + 1 + i * 24f;
            if (y > topLocal) break;
            RenderKit.glow(ctx, vc, 0, y, 0, 0.9f, NAV_LIGHT, 0.85f * blink, 8);
        }
    }

    private static float waystationY(int s) {
        return 48 + 48 * s;
    }

    // Waystation hubs: solid boxes on the tether, one on Mk I, two on Mk II.
    private void drawWaystationHulls(RenderContext ctx, VertexConsumer tint) {
        for (int s = 0; s < tier; s++) {
            box(ctx, tint, 0, waystationY(s), 0, 1.1f, 0.6f, 1.1f, POD_HULL, 1);
        }
    }

    // Waystation lights: a ring of light around each hub, with spokes. They turn only while the machine runs.
    private void drawWaystations(RenderContext ctx, VertexConsumer glow, float run, int module, float turns) {
        int ringSeg = ctx.byLod(64, 40, 24);
        for (int s = 0; s < tier; s++) {
            float y = waystationY(s);
            float radius = 3.5f + 1.5f * tier - s;
            int color = module < 0 ? TETHER_GLOW : MODULE_COLORS[module];
            float turn = turns * Mth.TWO_PI * (s % 2 == 0 ? 1 : -1);
            Quaternionf spin = new Quaternionf().rotateY(turn);
            Matrix4f pose = new Matrix4f(ctx.pose()).translate(0, y, 0);
            ringAt(ctx, glow, pose, spin, radius, 0.6f, RenderKit.mix(TETHER_GLOW, color, run),
                    0.30f + 0.35f * run, ringSeg);
            // Spokes: four beams from the hub to the ring.
            for (int k = 0; k < 4; k++) {
                float a = k * Mth.HALF_PI + turn;
                RenderKit.beam(ctx, glow, new Vector3f(0, y, 0),
                        new Vector3f(Mth.cos(a) * radius, y, Mth.sin(a) * radius), 0.12f,
                        TETHER_GLOW, TETHER_GLOW, 0.25f, 0.1f);
            }
        }
    }

    // Station rings on the pad: one per module set (and a third outer ring on Mk II). Idle they are faint;
    // the running module's ring brightens, turns and carries a light per tier.
    private void drawStationRings(RenderContext ctx, VertexConsumer vc, float run, int module, float turns) {
        int seg = ctx.byLod(56, 32, 16);
        int rings = tier >= 2 ? 3 : 2;
        for (int i = 0; i < rings; i++) {
            boolean active = i == module || (i == 2 && module >= 0);
            int color = i < MODULE_COLORS.length ? MODULE_COLORS[i] : TETHER_GLOW;
            float level = active ? run : 0;
            float radius = 2.5f + 0.75f * i; // clears the 3x3 anchor column (corners at 2.12)
            float y = i == 2 ? 9.4f : 0.5f; // Mk II's third ring floats just under the first halo
            // Only the running module's ring turns, and only while the machine runs (see step).
            float turn = active ? turns * Mth.TWO_PI * (i % 2 == 0 ? 1 : -1) : 0;
            Quaternionf spin = new Quaternionf().rotateY(turn);
            Matrix4f pose = new Matrix4f(ctx.pose()).translate(0, y, 0);
            ringAt(ctx, vc, pose, spin, radius, 0.35f, color, 0.08f + 0.5f * level, seg);
            if (level > 0 && ctx.lod() < 2) {
                int lights = 2 + 2 * tier;
                for (int k = 0; k < lights; k++) {
                    float a = k * Mth.TWO_PI / lights + turn;
                    RenderKit.glow(ctx, vc, Mth.cos(a) * radius, y, Mth.sin(a) * radius, 0.3f, color,
                            0.7f * level, 6);
                }
            }
        }
    }

    // Climber pods: hulls on the tether, half going up and half coming down, spread along it.
    private void drawPods(RenderContext ctx, VertexConsumer vc, float run, int module) {
        if (run <= 0) return;
        int pods = podCount(ctx);
        for (int i = 0; i < pods; i++) {
            float[] p = pod(ctx, i, pods);
            float alpha = run * p[1];
            if (alpha <= 0.02f) continue;
            float h = 0.45f + 0.1f * tier;
            box(ctx, vc, 0, p[0], 0, h, h * 1.6f, h, POD_HULL, alpha);
        }
    }

    // Pod lights: descending pods glow with their cargo (the running recipe's colors), climbing pods show a
    // small white light.
    private void drawPodLights(RenderContext ctx, VertexConsumer vc, float run, int module) {
        if (run <= 0) return;
        int pods = podCount(ctx);
        for (int i = 0; i < pods; i++) {
            float[] p = pod(ctx, i, pods);
            float alpha = run * p[1];
            if (alpha <= 0.02f) continue;
            boolean down = p[2] < 0;
            int cargo = module == 1 ? RenderKit.mix(MODULE_COLORS[1], ctx.color(i), 0.4f) : ctx.color(i);
            int color = down ? cargo : 0xFFFFFF;
            float size = down ? 1.3f + 0.3f * tier : 0.6f;
            RenderKit.glow(ctx, vc, 0, p[0], 0, size, color, (down ? 0.8f : 0.5f) * alpha, ctx.byLod(10, 8, 6));
            if (down && ctx.lod() < 2) {
                RenderKit.beam(ctx, vc, new Vector3f(0, p[0], 0), new Vector3f(0, p[0] + 4, 0), 0.35f,
                        color, color, 0.35f * alpha, 0);
            }
        }
    }

    private int podCount(RenderContext ctx) {
        return ctx.byLod(2 + 3 * tier, 2 + 2 * tier, 1 + tier);
    }

    /** Pod i: {height, visibility 0 to 1, direction (+1 up, -1 down)}. Each runs a triangle wave on the tether. */
    private float[] pod(RenderContext ctx, int i, int pods) {
        float phase = (phase(ctx, POD_PERIOD) + (float) i / pods) % 1f;
        boolean up = phase < 0.5f;
        float f = up ? phase * 2 : (1 - phase) * 2; // 0 at the column, 1 at the ceiling
        float eased = f * f * (3 - 2 * f);
        float y = Mth.lerp(eased, columnTop + 1, POD_CEILING);
        float visible = Mth.clamp((1 - f) * 4, 0, 1) * Mth.clamp(f * 20 + 0.3f, 0, 1);
        return new float[] { y, visible, up ? 1 : -1 };
    }

    /** 0 to 1 through a cycle of {@code periodTicks}: the render base's exact phase, for every animation here. */
    private static float phase(RenderContext ctx, long periodTicks) {
        return ctx.phase(periodTicks);
    }

    private static void ringAt(RenderContext ctx, VertexConsumer vc, Matrix4f pose, Quaternionf rotation,
                               float radius, float width, int rgb, float alpha, int segments) {
        if (alpha <= 0.002f) return;
        Matrix4f m = new Matrix4f(pose).rotate(rotation);
        float inner = radius - width / 2, outer = radius + width / 2;
        float step = Mth.TWO_PI / segments;
        for (int i = 0; i < segments; i++) {
            float a0 = i * step, a1 = a0 + step;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            RenderKit.vertex(vc, m, c0 * inner, 0, s0 * inner, rgb, 0);
            RenderKit.vertex(vc, m, c0 * radius, 0, s0 * radius, rgb, alpha);
            RenderKit.vertex(vc, m, c1 * radius, 0, s1 * radius, rgb, alpha);
            RenderKit.vertex(vc, m, c1 * inner, 0, s1 * inner, rgb, 0);
            RenderKit.vertex(vc, m, c0 * radius, 0, s0 * radius, rgb, alpha);
            RenderKit.vertex(vc, m, c0 * outer, 0, s0 * outer, rgb, 0);
            RenderKit.vertex(vc, m, c1 * outer, 0, s1 * outer, rgb, 0);
            RenderKit.vertex(vc, m, c1 * radius, 0, s1 * radius, rgb, alpha);
        }
    }

    /** A vertical strip facing the camera along the local Y axis, with alpha from y0 to y1. */
    private static void strip(RenderContext ctx, VertexConsumer vc, float y0, float y1, float halfWidth, int rgb,
                              float alpha0, float alpha1) {
        Vector3f side = new Vector3f(0, 1, 0).cross(ctx.viewDir());
        if (side.lengthSquared() < 1e-6f) side.set(ctx.billboardRight());
        side.normalize().mul(halfWidth);
        Matrix4f pose = ctx.pose();
        RenderKit.vertex(vc, pose, -side.x, y0, -side.z, rgb, alpha0);
        RenderKit.vertex(vc, pose, side.x, y0, side.z, rgb, alpha0);
        RenderKit.vertex(vc, pose, side.x, y1, side.z, rgb, alpha1);
        RenderKit.vertex(vc, pose, -side.x, y1, -side.z, rgb, alpha1);
    }

    /** A shaded box (lighter on top, darker below), for pod hulls and waystation hubs. */
    private static void box(RenderContext ctx, VertexConsumer vc, float cx, float cy, float cz, float hx, float hy,
                            float hz, int rgb, float alpha) {
        Matrix4f m = ctx.pose();
        float x0 = cx - hx, x1 = cx + hx, y0 = cy - hy, y1 = cy + hy, z0 = cz - hz, z1 = cz + hz;
        int top = RenderKit.brighten(rgb, 0.25f), side = rgb, side2 = RenderKit.mix(rgb, 0, 0.2f);
        int bottom = RenderKit.mix(rgb, 0, 0.45f);
        quad(vc, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, top, alpha);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, bottom, alpha);
        quad(vc, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, side, alpha);
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, side, alpha);
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, side2, alpha);
        quad(vc, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, side2, alpha);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float ax, float ay, float az, float bx, float by,
                             float bz, float cx, float cy, float cz, float dx, float dy, float dz, int rgb,
                             float alpha) {
        RenderKit.vertex(vc, m, ax, ay, az, rgb, alpha);
        RenderKit.vertex(vc, m, bx, by, bz, rgb, alpha);
        RenderKit.vertex(vc, m, cx, cy, cz, rgb, alpha);
        RenderKit.vertex(vc, m, dx, dy, dz, rgb, alpha);
    }
}
