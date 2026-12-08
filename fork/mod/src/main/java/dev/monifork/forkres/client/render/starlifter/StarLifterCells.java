package dev.monifork.forkres.client.render.starlifter;

/**
 * How the convection cells darken the star's surface. They are shaded into the body's own vertex colors rather than
 * drawn as caps over it: a cap in the same translucent pass can be sorted ahead of the face behind it, write depth
 * there, and leave a hole through which the far side shows. Plain math, so it is unit tested.
 */
final class StarLifterCells {

    /** How far a cell darkens the surface toward its dark color, at its center and full facing. */
    static final float MAX_DARKEN = 0.45f;
    /** The facing (1 toward the camera, 0 at the rim) at which cells start to show, and are fully shown. */
    static final float FROM = 0.5f, FULL = 0.7f;

    private StarLifterCells() {}

    /**
     * A cell's weight at a surface point: 1 at its center, falling off smoothly to 0 at its edge. {@code dot} is the
     * cosine between the point and the cell's center, {@code edgeCos} the cosine of the cell's angular radius.
     */
    static float weight(float dot, float edgeCos) {
        if (dot <= edgeCos) return 0;
        float t = Math.min(1, (dot - edgeCos) / (1 - edgeCos));
        return t * t * (3 - 2 * t);
    }

    /** How strongly a cell centered at this facing shows: none past the rim side of FROM, all from FULL on. */
    static float facingFade(float facing) {
        float t = Math.max(0, Math.min(1, (facing - FROM) / (FULL - FROM)));
        return t * t * (3 - 2 * t);
    }
}
