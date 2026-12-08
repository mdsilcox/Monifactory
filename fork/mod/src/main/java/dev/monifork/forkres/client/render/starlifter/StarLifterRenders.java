package dev.monifork.forkres.client.render.starlifter;

import dev.monifork.forkres.ForkRes;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRender;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

import org.joml.Vector3f;

/**
 * Star lifter renders (lane E3). The KubeJS controllers (kubejs/startup_scripts/fork_resources/star_lifter/
 * machines.js) attach {@link #star} with {@code addDynamicRenderer}. The factory takes only plain numbers, so the
 * class also loads on a dedicated server, where the render itself is never built.
 */
public final class StarLifterRenders {

    private StarLifterRenders() {}

    public static void register() {
        DynamicRenderManager.register(ForkRes.id("star_lifter"), StarLifterRender.TYPE);
    }

    /**
     * @param tier       1 (Mk I) or 2 (Mk II): star size, stream count, polar jet and field rings
     * @param x          star offset across the controller, in blocks
     * @param y          star offset up from the controller
     * @param z          star offset back into the structure
     * @param ringRadius radius of the containment ring, where the streams land on the coil nodes
     */
    public static DynamicRender<?, ?> star(int tier, float x, float y, float z, float ringRadius) {
        return new StarLifterRender(tier, new Vector3f(x, y, z), ringRadius);
    }
}
