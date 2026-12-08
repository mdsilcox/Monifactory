package dev.monifork.forkres.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Render time must keep advancing every frame however old the world is. */
class RenderTimeTest {

    private static final long OLD_WORLD = 2_000_000_000L; // about 3.2 real years of ticks
    private static final float[] FRAMES = {0f, 0.25f, 0.5f, 0.75f};

    @Test
    void theOldFloatTimeLosesThePartialTick() {
        // The bug being fixed: as a float, 2e9 + 0.25 is 2e9 again, so the animation froze between ticks.
        float before = OLD_WORLD + 0f;
        float after = OLD_WORLD + 0.25f;
        assertEquals(before, after);
    }

    @Test
    void phaseAdvancesEveryFrameInAnOldWorld() {
        long period = 40;
        float last = -1;
        for (float pt : FRAMES) {
            float p = RenderTime.phase(OLD_WORLD, pt, period);
            assertTrue(p > last, "phase must rise within a tick: " + p + " after " + last);
            assertEquals(((OLD_WORLD % period) + pt) / period, p, 1e-6f);
            last = p;
        }
    }

    @Test
    void phaseIsSeamlessAcrossTheLoop() {
        long period = 105;
        long end = OLD_WORLD - Math.floorMod(OLD_WORLD, period) + period - 1; // the loop's last tick
        float lastFrame = RenderTime.phase(end, 0.999f, period);
        float nextTick = RenderTime.phase(end + 1, 0f, period);
        assertEquals(1f, lastFrame, 1e-4f);
        assertEquals(0f, nextTick);
        // And the step between frames is the same one-frame step as anywhere else in the loop.
        float step = RenderTime.phase(end + 1, 0.25f, period) - nextTick;
        assertEquals(0.25f / period, step, 1e-6f);
    }

    @Test
    void phaseStaysBelowOne() {
        for (long period : new long[] {1, 2, 3, 7, 40, 72_000, 1_000_003}) {
            for (long t : new long[] {0, period - 1, OLD_WORLD, Long.MAX_VALUE, -1, Long.MIN_VALUE}) {
                float p = RenderTime.phase(t, Math.nextDown(1f), period);
                assertTrue(p >= 0f && p < 1f, "phase " + p + " for period " + period + " at " + t);
            }
        }
    }

    @Test
    void phaseRejectsNonPositivePeriods() {
        assertThrows(IllegalArgumentException.class, () -> RenderTime.phase(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> RenderTime.phase(0, 0, -5));
    }

    @Test
    void timeIsWrappedAndStillAdvancesEveryFrame() {
        float last = -1;
        for (float pt : FRAMES) {
            float t = RenderTime.time(OLD_WORLD, pt);
            assertTrue(t > last, "time must rise within a tick: " + t + " after " + last);
            assertEquals(OLD_WORLD % RenderTime.TIME_WRAP + pt, t, 1e-3f);
            assertTrue(t < RenderTime.TIME_WRAP + 1);
            last = t;
        }
    }

    @Test
    void timeMatchesTheOldValueInANewWorld() {
        // Below the wrap nothing changes for effects that already use ctx.time().
        assertEquals(1234.5f, RenderTime.time(1234, 0.5f));
    }
}
