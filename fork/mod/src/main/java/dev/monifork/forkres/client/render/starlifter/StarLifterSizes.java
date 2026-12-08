package dev.monifork.forkres.client.render.starlifter;

/** The star's sizes, in blocks. Plain math, so the culling rule (nothing past reach) is unit tested. */
final class StarLifterSizes {

    /** The middle layer swells the star by this much; the pulse adds up to this much more. */
    static final float MIDDLE_SWELL = 1.08f, MAX_PULSE = 1.05f;

    private StarLifterSizes() {}

    /** The star's resting radius: it fills the hollow inside the rings, bigger on the Mk II. */
    static float starRadius(int tier) {
        return tier >= 2 ? 2.1f : 1.5f;
    }

    /** The largest the star ever draws: swollen on the middle layer at the top of its pulse. */
    static float largestStar(int tier) {
        return starRadius(tier) * MIDDLE_SWELL * MAX_PULSE;
    }

    /** The culling box's half size round the star. */
    static float reach(float ringRadius) {
        return ringRadius + 2f;
    }

    /** The outer corona's radius for a star of radius {@code s}. */
    static float coronaRadius(float s) {
        return s * 3.4f;
    }

    /**
     * A glare ray's length: {@code h} (0 to 1) varies it per ray, {@code wave} (-1 to 1) breathes it. Clamped short
     * of {@code reach} so its tip never pops in at the culling box's edge.
     */
    static float rayLength(float s, float h, float wave, float reach) {
        return Math.min(reach - 0.3f, s * (2.4f + 1.1f * h + 0.4f * wave));
    }
}
