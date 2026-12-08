package dev.monifork.forkres.client.render.starlifter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A formed star lifter always looks finished: a banked, dormant star while idle, the live star while running. */
class StarLifterIdleTest {

    private static final float FADE_TICKS = 30;

    @Test
    void anIdleLifterShowsTheDormantStar() {
        assertEquals(1f, StarLifterIdle.dormant(0f), 1e-6f);
        assertEquals(0f, StarLifterIdle.active(0f), 1e-6f);
    }

    @Test
    void aRunningLifterShowsOnlyTheLiveStar() {
        assertEquals(0f, StarLifterIdle.dormant(1f), 1e-6f);
        assertEquals(1f, StarLifterIdle.active(1f), 1e-6f);
    }

    @Test
    void theStarNeverGoesBlankWhileSwitching() {
        for (int i = 0; i <= 20; i++) {
            float run = i / 20f;
            assertEquals(1f, StarLifterIdle.dormant(run) + StarLifterIdle.active(run), 1e-6f, "at " + run);
        }
    }

    @Test
    void theSwitchTakesTheFadeTimeEachWay() {
        float run = 0;
        for (int tick = 0; tick < FADE_TICKS - 1; tick++) run = StarLifterIdle.step(run, true, 1, FADE_TICKS);
        assertTrue(run < 1, "not fully lit before the fade time: " + run);
        run = StarLifterIdle.step(run, true, 1, FADE_TICKS);
        assertEquals(1f, run, 1e-5f);
        assertEquals(1f, StarLifterIdle.step(run, true, 5, FADE_TICKS), 1e-6f, "stays clamped at 1");
        for (int tick = 0; tick < FADE_TICKS; tick++) run = StarLifterIdle.step(run, false, 1, FADE_TICKS);
        assertEquals(0f, run, 1e-5f);
        assertEquals(0f, StarLifterIdle.step(run, false, 5, FADE_TICKS), 1e-6f, "stays clamped at 0");
    }
}
