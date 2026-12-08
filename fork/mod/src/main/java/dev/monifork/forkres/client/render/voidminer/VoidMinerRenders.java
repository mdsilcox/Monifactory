package dev.monifork.forkres.client.render.voidminer;

import dev.monifork.forkres.ForkRes;

import com.gregtechceu.gtceu.client.renderer.machine.DynamicRender;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRenderManager;

import org.joml.Vector3f;

/**
 * Void miner renders (lane E1). The KubeJS multiblock (kubejs/startup_scripts/fork_resources/void_miner) attaches
 * the rift with {@link #rift}; the numbers come from its shape generator, so the effect always fits the chamber and
 * shaft it is drawn in. Factories take only plain numbers, so the class loads safely on a dedicated server.
 */
public final class VoidMinerRenders {

    private VoidMinerRenders() {}

    public static void register() {
        DynamicRenderManager.register(ForkRes.id("void_rift"), VoidRiftRender.TYPE);
    }

    /**
     * @param mk            1 to 4: the Mk, which sets how grand the effect is
     * @param x             chamber center across the controller, in blocks
     * @param y             chamber center height above the controller
     * @param z             chamber center behind the controller
     * @param radius        half width of the chamber's hollow
     * @param chamberHeight height of the chamber's hollow, in blocks
     * @param shaftTop      height of the shaft's cap block above the controller
     * @param shaftRadius   the shaft's glass ring half width (its hollow is 2 * shaftRadius - 1 wide)
     */
    public static DynamicRender<?, ?> rift(int mk, float x, float y, float z, float radius, float chamberHeight,
                                           float shaftTop, float shaftRadius) {
        return new VoidRiftRender(mk, new Vector3f(x, y, z), radius, chamberHeight, shaftTop, shaftRadius);
    }
}
