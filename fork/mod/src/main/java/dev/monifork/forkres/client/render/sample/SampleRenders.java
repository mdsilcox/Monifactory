package dev.monifork.forkres.client.render.sample;

import dev.monifork.forkres.ForkRes;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRender;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

import org.joml.Vector3f;

/**
 * The pattern every system follows: register types in {@link #register()} (called while mods construct) and expose
 * static factories for KubeJS. Factories take only plain numbers, so KubeJS can load this class on a dedicated
 * server too (where the render classes themselves are never used).
 *
 * <pre>{@code
 * const SampleRenders = Java.loadClass("dev.monifork.forkres.client.render.sample.SampleRenders")
 * builder.model(GTMachineModels.createWorkableCasingMachineModel(casingTexture, overlay)
 *     ["andThen(java.util.function.Consumer)"](b => b.addDynamicRenderer(() => SampleRenders.vortex(2, 0, 2, 3, 1))))
 * }</pre>
 */
public final class SampleRenders {

    private SampleRenders() {}

    public static void register() {
        DynamicRenderManager.register(ForkRes.id("sample_vortex"), SampleVortexRender.TYPE);
    }

    /**
     * @param tier  1 to 4: more rings and motes
     * @param x     anchor offset across the controller, in blocks
     * @param y     anchor offset up
     * @param z     anchor offset back into the structure
     * @param scale overall size (1 fits a 5 by 5 hollow)
     */
    public static DynamicRender<?, ?> vortex(int tier, float x, float y, float z, float scale) {
        return new SampleVortexRender(tier, new Vector3f(x, y, z), scale);
    }
}
