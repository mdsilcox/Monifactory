package dev.monifork.forkres.client.render.starlifter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The convection cells darken the star's own surface: soft patches that never black it out, never reach past their
 * edge, and fade in well inside the rim so none pops into view.
 */
class StarLifterCellsTest {

    private static final float EDGE = (float) Math.cos(0.3);

    @Test
    void aCellIsDarkestAtItsCenterAndGoneAtItsEdge() {
        assertEquals(1f, StarLifterCells.weight(1f, EDGE), 1e-6f);
        assertEquals(0f, StarLifterCells.weight(EDGE, EDGE), 1e-6f);
        assertEquals(0f, StarLifterCells.weight(0.5f, EDGE), 1e-6f);
        assertEquals(0f, StarLifterCells.weight(-1f, EDGE), 1e-6f);
    }

    @Test
    void aCellFallsOffSmoothlyFromCenterToEdge() {
        float last = StarLifterCells.weight(1f, EDGE);
        for (int i = 1; i <= 100; i++) {
            float dot = 1 - (1 - EDGE) * i / 100f;
            float w = StarLifterCells.weight(dot, EDGE);
            assertTrue(w >= 0 && w <= last, "weight rose or went negative at dot " + dot + ": " + w);
            last = w;
        }
    }

    @Test
    void cellsShowOnlyOnTheFaceAndFadeInBeforeTheRim() {
        assertEquals(0f, StarLifterCells.facingFade(0f), 1e-6f);
        assertEquals(0f, StarLifterCells.facingFade(0.45f), 1e-6f);
        assertEquals(1f, StarLifterCells.facingFade(1f), 1e-6f);
        float last = 0;
        for (int i = 0; i <= 100; i++) {
            float f = StarLifterCells.facingFade(i / 100f);
            assertTrue(f >= last, "fade fell at facing " + i / 100f);
            assertTrue(f - last <= 0.1f, "fade jumped at facing " + i / 100f);
            last = f;
        }
    }

    @Test
    void cellsDarkenTheSurfaceButNeverBlackItOut() {
        assertTrue(StarLifterCells.MAX_DARKEN > 0.2f && StarLifterCells.MAX_DARKEN <= 0.6f,
                "darkening of " + StarLifterCells.MAX_DARKEN);
    }
}
