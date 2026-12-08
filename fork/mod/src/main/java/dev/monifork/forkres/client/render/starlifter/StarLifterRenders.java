package dev.monifork.forkres.client.render.starlifter;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

/**
 * Star lifter renders (lane E3). Register each render type here with
 * {@link DynamicRenderManager#register}, using an id from {@code ForkRes.id(...)}, and add static factory methods
 * that the KubeJS multiblock calls from {@code addDynamicRenderer}. See SampleRenders for the pattern.
 */
public final class StarLifterRenders {

    private StarLifterRenders() {}

    public static void register() {
        // E3 registers its render types here.
    }
}
