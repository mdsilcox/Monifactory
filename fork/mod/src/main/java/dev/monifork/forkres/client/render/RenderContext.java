package dev.monifork.forkres.client.render;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import net.minecraft.client.renderer.MultiBufferSource;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Everything an effect needs for one frame, in the effect's local space.
 *
 * <p>Local space: the origin is the effect's anchor (the machine's controller offset by
 * {@link ForkRender#anchor()}), +Y is the machine's up, +Z points from the controller's front face into the
 * structure ("back"), and +X completes a right-handed frame. One unit is one block. So an effect drawn here turns
 * with the machine, whatever way it faces.
 *
 * @param machine        the controller
 * @param poseStack      already moved and turned into local space
 * @param buffers        the frame's buffers; draw glows into {@code buffers.getBuffer(ForkRenderTypes.GLOW)}
 * <p>For animation prefer {@link #phase(long)}: it is exact at any game time and loops with no jump.
 *
 * @param time           game time in ticks, wrapped every {@link RenderTime#TIME_WRAP} ticks (one real hour),
 *                       plus the partial tick. Kept for older effects; anything not periodic in a divisor of
 *                       the wrap jumps once an hour
 * @param fade           0 to 1: ramps up when the machine starts and down after it stops; multiply alphas by it
 * @param lod            level of detail by camera distance: 0 near, 1 mid, 2 far (see {@link ForkRender})
 * @param cameraDistance blocks from the camera to the anchor
 * @param progress       0 to 1 through the current recipe
 * @param recipe         the running recipe, or null
 * @param colors         colors for the effect (see {@link RecipeColors}); never empty
 * @param billboardRight camera right, in local space, for camera-facing quads
 * @param billboardUp    camera up, in local space
 * @param viewDir        direction from the camera to the anchor, in local space
 * @param gameTime       the level's game time in whole ticks, unwrapped
 * @param partialTick    0 to 1: how far this frame is between {@code gameTime} and the next tick
 */
public record RenderContext(MetaMachine machine, PoseStack poseStack, MultiBufferSource buffers, float time,
                            float fade, int lod, double cameraDistance, float progress, GTRecipe recipe, int[] colors,
                            Vector3f billboardRight, Vector3f billboardUp, Vector3f viewDir, long gameTime,
                            float partialTick) {

    /**
     * Where this frame is in a loop of {@code periodTicks} ticks, from 0 up to (not including) 1, exact at any
     * game time. For a spin: {@code rotateY(ctx.phase(200) * Mth.TWO_PI)} turns once every 10 seconds; for a
     * pulse: {@code Mth.sin(ctx.phase(40) * Mth.TWO_PI)}.
     */
    public float phase(long periodTicks) {
        return RenderTime.phase(gameTime, partialTick, periodTicks);
    }

    public Matrix4f pose() {
        return poseStack.last().pose();
    }

    /** Color {@code i} of {@link #colors}, cycling. */
    public int color(int i) {
        return colors[Math.floorMod(i, colors.length)];
    }

    /** Picks a value by level of detail. */
    public int byLod(int near, int mid, int far) {
        return lod == 0 ? near : lod == 1 ? mid : far;
    }
}
