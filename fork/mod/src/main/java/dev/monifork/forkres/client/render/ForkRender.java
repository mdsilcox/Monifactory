package dev.monifork.forkres.client.render;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineFeature;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.client.renderer.machine.DynamicRender;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Base for every resource system render. It owns the rules all three systems share, so a subclass only draws:
 * <ul>
 * <li>Draws only while the multiblock is formed and its recipe logic is working, with a short fade in and out
 * ({@link #fadeTicks()}). An idle or unpowered machine draws nothing.</li>
 * <li>Culled by the game's frustum through {@link #getRenderBoundingBox}, never drawn off-screen, and dropped
 * beyond {@link #viewDistance()}.</li>
 * <li>Level of detail from camera distance: {@link #lodNear()} and {@link #lodMid()} split near, mid and far.</li>
 * <li>Draws in the machine's own frame (see {@link RenderContext}), so it turns with the controller.</li>
 * </ul>
 * One instance can serve many machines: per-machine state is kept by machine, never in fields.
 */
public abstract class ForkRender<S extends ForkRender<S>> extends DynamicRender<IMachineFeature, S> {

    private final Map<MetaMachine, float[]> fades = new WeakHashMap<>();

    /** The effect's anchor relative to the controller: x across, y up, z back into the structure, in blocks. */
    protected abstract Vector3f anchor();

    /** How far the effect reaches from its anchor, in blocks. Sizes the culling box. */
    protected abstract float reach();

    /** Colors when the running recipe gives none. */
    protected abstract int[] fallbackColors();

    /** Draws one frame. Called only when there is something to draw. */
    protected abstract void draw(RenderContext ctx);

    protected int viewDistance() {
        return 160;
    }

    protected double lodNear() {
        return 32;
    }

    protected double lodMid() {
        return 80;
    }

    protected float fadeTicks() {
        return 30;
    }

    @Override
    public int getViewDistance() {
        return viewDistance();
    }

    @Override
    public boolean shouldRenderOffScreen(IMachineFeature machine) {
        return false;
    }

    @Override
    public boolean shouldRender(IMachineFeature feature, @NotNull Vec3 cameraPos) {
        MetaMachine machine = feature.self();
        if (!(machine instanceof IMultiController controller) || !controller.isFormed()) return false;
        if (!isWorking(machine) && fade(machine) <= 0) return false;
        double max = viewDistance();
        return anchorWorld(machine).distanceToSqr(cameraPos) < max * max;
    }

    @Override
    public AABB getRenderBoundingBox(IMachineFeature feature) {
        Vec3 c = anchorWorld(feature.self());
        double r = reach();
        return new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
    }

    @Override
    public void render(IMachineFeature feature, float partialTick, @NotNull PoseStack poseStack,
                       @NotNull MultiBufferSource buffers, int packedLight, int packedOverlay) {
        MetaMachine machine = feature.self();
        if (machine.getLevel() == null) return;
        float fade = stepFade(machine);
        if (fade <= 0) return;

        Matrix3f basis = basis(machine);
        Vector3f a = anchor();
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 anchorWorld = anchorWorld(machine);
        double distance = camera.getPosition().distanceTo(anchorWorld);
        int lod = distance < lodNear() ? 0 : distance < lodMid() ? 1 : 2;

        // World to local is the transpose of the (orthonormal) basis.
        Matrix3f toLocal = new Matrix3f(basis).transpose();
        Vector3f right = toLocal.transform(new Vector3f(camera.getLeftVector()).negate());
        Vector3f up = toLocal.transform(new Vector3f(camera.getUpVector()));
        Vector3f view = toLocal.transform(new Vector3f(
                (float) (anchorWorld.x - camera.getPosition().x),
                (float) (anchorWorld.y - camera.getPosition().y),
                (float) (anchorWorld.z - camera.getPosition().z)));
        if (view.lengthSquared() > 1e-6f) view.normalize();

        RecipeLogic logic = machine instanceof IRecipeLogicMachine rlm ? rlm.getRecipeLogic() : null;
        float progress = logic == null || logic.getMaxProgress() <= 0 ? 0 :
                Mth.clamp((logic.getProgress() + partialTick) / logic.getMaxProgress(), 0, 1);
        var recipe = logic == null ? null : logic.getLastRecipe();
        long gameTime = machine.getLevel().getGameTime();
        float time = RenderTime.time(gameTime, partialTick);

        poseStack.pushPose();
        // The pose stack starts at the controller block's corner.
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPoseMatrix(new org.joml.Matrix4f().set(basis));
        poseStack.last().normal().mul(basis);
        poseStack.translate(a.x, a.y, a.z);
        draw(new RenderContext(machine, poseStack, buffers, time, fade, lod, distance, progress, recipe,
                RecipeColors.of(recipe, fallbackColors()), right, up, view, gameTime, partialTick));
        poseStack.popPose();
    }

    /** True while the machine's recipe logic is running a recipe. */
    protected boolean isWorking(MetaMachine machine) {
        return machine instanceof IRecipeLogicMachine rlm && rlm.getRecipeLogic().isWorking();
    }

    /** The anchor's world position (block centers). */
    protected Vec3 anchorWorld(MetaMachine machine) {
        Vector3f off = basis(machine).transform(new Vector3f(anchor()));
        return Vec3.atCenterOf(machine.getPos()).add(off.x, off.y, off.z);
    }

    /** Columns are the local axes in world space: x = up cross back, y = up, z = back. */
    protected static Matrix3f basis(MetaMachine machine) {
        Direction front = machine.getFrontFacing();
        boolean flipped = machine instanceof MultiblockControllerMachine controller && controller.isFlipped();
        Direction upDir = RelativeDirection.UP.getRelative(front, machine.getUpwardsFacing(), flipped);
        Vector3f back = new Vector3f(front.getOpposite().step());
        Vector3f up = new Vector3f(upDir.step());
        Vector3f x = new Vector3f(up).cross(back);
        return new Matrix3f(x, up, back);
    }

    private float fade(MetaMachine machine) {
        float[] f = fades.get(machine);
        return f == null ? 0 : f[0];
    }

    private float stepFade(MetaMachine machine) {
        float[] f = fades.computeIfAbsent(machine, m -> new float[1]);
        float step = Minecraft.getInstance().getDeltaFrameTime() / fadeTicks();
        f[0] = Mth.clamp(f[0] + (isWorking(machine) ? step : -step), 0, 1);
        return f[0];
    }
}
