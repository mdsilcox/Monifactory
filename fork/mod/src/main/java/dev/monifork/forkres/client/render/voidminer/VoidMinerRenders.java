package dev.monifork.forkres.client.render.voidminer;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

/**
 * Void miner renders (lane E1). Register each render type here with
 * {@link DynamicRenderManager#register}, using an id from {@code ForkRes.id(...)}, and add static factory methods
 * that the KubeJS multiblock calls from {@code addDynamicRenderer}. See SampleRenders for the pattern.
 */
public final class VoidMinerRenders {

    private VoidMinerRenders() {}

    public static void register() {
        // E1 registers its render types here.
    }
}
