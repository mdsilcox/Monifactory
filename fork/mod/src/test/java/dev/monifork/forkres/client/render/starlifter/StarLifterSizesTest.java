package dev.monifork.forkres.client.render.starlifter;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Nothing the star draws may reach past the culling box, or it pops in and out at the box's edge. */
class StarLifterSizesTest {

    /** Ring radius per tier, as geometry.js builds it. */
    private static final float[] RING_RADIUS = { 0, 5, 7 };

    @Test
    void glareRaysStayInsideTheCullingBoxOnBothTiers() {
        for (int tier = 1; tier <= 2; tier++) {
            float reach = StarLifterSizes.reach(RING_RADIUS[tier]);
            float s = StarLifterSizes.largestStar(tier);
            for (int h = 0; h <= 10; h++) {
                for (int w = -10; w <= 10; w++) {
                    float ray = StarLifterSizes.rayLength(s, h / 10f, w / 10f, reach);
                    assertTrue(ray <= reach, "tier " + tier + ": a ray of " + ray + " past reach " + reach);
                }
            }
        }
    }

    @Test
    void theCoronaStaysInsideTheCullingBoxOnBothTiers() {
        for (int tier = 1; tier <= 2; tier++) {
            float reach = StarLifterSizes.reach(RING_RADIUS[tier]);
            float corona = StarLifterSizes.coronaRadius(StarLifterSizes.largestStar(tier));
            assertTrue(corona <= reach, "tier " + tier + ": corona " + corona + " past reach " + reach);
        }
    }

    @Test
    void raysStillReachWellPastTheStarSoItReadsAsAStar() {
        float s = StarLifterSizes.largestStar(2);
        float ray = StarLifterSizes.rayLength(s, 1, 1, StarLifterSizes.reach(RING_RADIUS[2]));
        assertTrue(ray >= 3 * s, "rays clamped too short: " + ray + " for a star of " + s);
    }
}
