package dev.monifork.forkres.client.render.elevator;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

/**
 * Space elevator renders (lane E2). Register each render type here with
 * {@link DynamicRenderManager#register}, using an id from {@code ForkRes.id(...)}, and add static factory methods
 * that the KubeJS multiblock calls from {@code addDynamicRenderer}. See SampleRenders for the pattern.
 */
public final class SpaceElevatorRenders {

    private SpaceElevatorRenders() {}

    public static void register() {
        // E2 registers its render types here.
    }
}
