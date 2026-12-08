package dev.monifork.forkres.client.render.elevator;

import dev.monifork.forkres.ForkRes;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRender;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

import org.joml.Vector3f;

/**
 * Space elevator renders (lane E2). The KubeJS multiblock attaches the render with the static factory below. The
 * factory takes only plain numbers, so KubeJS can load this class on a dedicated server too.
 *
 * <pre>{@code
 * const Renders = Java.loadClass("dev.monifork.forkres.client.render.elevator.SpaceElevatorRenders")
 * b.addDynamicRenderer(() => Renders.elevator(tier, 0, 0, 4))
 * }</pre>
 */
public final class SpaceElevatorRenders {

    private SpaceElevatorRenders() {}

    public static void register() {
        DynamicRenderManager.register(ForkRes.id("space_elevator"), SpaceElevatorRender.TYPE);
    }

    /**
     * @param tier 1 (Mk I) or 2 (Mk II): a thicker tether, a second waystation, more pods and a third ring
     * @param x    the tether's foot, across the controller, in blocks
     * @param y    the tether's foot, up from the controller
     * @param z    the tether's foot, back into the structure from the controller
     */
    public static DynamicRender<?, ?> elevator(int tier, float x, float y, float z) {
        return new SpaceElevatorRender(tier, new Vector3f(x, y, z));
    }
}
