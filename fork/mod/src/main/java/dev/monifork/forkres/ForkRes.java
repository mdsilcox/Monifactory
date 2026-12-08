package dev.monifork.forkres;

import dev.monifork.forkres.client.ForkResClient;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;

/**
 * Companion mod for the fork's optional resource systems. The machines, recipes and deposits live in KubeJS
 * (kubejs/startup_scripts/fork_resources and kubejs/server_scripts/fork_resources); this mod only holds what
 * KubeJS can't do: in-world dynamic renders for GregTech multiblocks.
 */
@Mod(ForkRes.MOD_ID)
public final class ForkRes {

    public static final String MOD_ID = "forkres";

    public ForkRes() {
        // Render types must be registered before GregTech parses machine models, so do it while mods construct.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ForkResClient::init);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
