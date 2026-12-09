package dev.monifork.forkres.machine.starlifter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Containment;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Gauge;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Kind;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.State;
import dev.monifork.forkres.machine.starlifter.StarLifterScreenModel.Status;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * The rules of the star lifter's controller screen (owner feedback round 1, item 4): what the status line and the
 * containment tile say, and where the depth gauge draws. Rules, not one layout: every state has a word, colors
 * differ per kind, and nothing is drawn outside the strip.
 */
class StarLifterScreenModelTest {

    private static State state() {
        State s = new State();
        s.inOrbit = true;
        s.formed = true;
        s.tier = 1;
        s.circuit = 1;
        s.containmentMb = 10_000;
        return s;
    }

    @Test
    void everyStatusKindHasItsOwnColorAndEveryStatusAWord() {
        Set<Integer> colors = new HashSet<>();
        for (Kind k : Kind.values()) colors.add(k.color);
        assertEquals(Kind.values().length, colors.size(), "a distinct color per kind");
        State s = state();
        s.working = true;
        Status running = StarLifterScreenModel.status(s);
        assertEquals(Kind.RUNNING, running.kind());
        assertFalse(running.key().isEmpty());
    }

    @Test
    void aWorkingLifterIsRunning() {
        State s = state();
        s.working = true;
        assertEquals(Kind.RUNNING, StarLifterScreenModel.status(s).kind());
    }

    @Test
    void outsideMercuryOrbitItIsBlockedAndSaysWhy() {
        State s = state();
        s.inOrbit = false;
        s.formed = false;
        Status st = StarLifterScreenModel.status(s);
        assertEquals(Kind.BLOCKED, st.kind());
        assertTrue(st.key().endsWith("not_in_orbit"), st.key());
    }

    @Test
    void anUnformedLifterIsBlocked() {
        State s = state();
        s.formed = false;
        assertEquals(Kind.BLOCKED, StarLifterScreenModel.status(s).kind());
    }

    @Test
    void theCoreOnAMkIIsBlockedWithTheReasonButAMkIIRunsIt() {
        State s = state();
        s.circuit = 3;
        Status st = StarLifterScreenModel.status(s);
        assertEquals(Kind.BLOCKED, st.kind());
        assertTrue(st.key().endsWith("needs_mk2"), st.key());
        s.tier = 2;
        s.working = true;
        assertEquals(Kind.RUNNING, StarLifterScreenModel.status(s).kind());
    }

    @Test
    void waitingOnPowerOrContainmentIsAmberWithTheReason() {
        State s = state();
        s.waiting = true;
        Status power = StarLifterScreenModel.status(s);
        assertEquals(Kind.WAITING, power.kind());
        s.waiting = false;
        s.containmentMb = 0;
        Status fluid = StarLifterScreenModel.status(s);
        assertEquals(Kind.WAITING, fluid.kind());
        assertNotEquals(power.key(), fluid.key());
    }

    @Test
    void withoutACircuitOrWorkItIsIdle() {
        State s = state();
        assertEquals(Kind.IDLE, StarLifterScreenModel.status(s).kind());
        s.circuit = 0;
        Status none = StarLifterScreenModel.status(s);
        assertEquals(Kind.IDLE, none.kind());
        assertTrue(none.key().endsWith("no_circuit"), none.key());
    }

    @Test
    void containmentIsEmptyLowOrStableWithItsOwnWordAndColor() {
        assertEquals(Containment.EMPTY, StarLifterScreenModel.containment(0, 600));
        assertEquals(Containment.LOW, StarLifterScreenModel.containment(599, 600), "under a minute left");
        assertEquals(Containment.STABLE, StarLifterScreenModel.containment(600, 600));
        assertEquals(Containment.STABLE, StarLifterScreenModel.containment(50, 0), "an idle lifter burns nothing");
        Set<Integer> colors = new HashSet<>();
        Set<String> words = new HashSet<>();
        for (Containment c : Containment.values()) {
            colors.add(c.color);
            words.add(c.key);
        }
        assertEquals(Containment.values().length, colors.size());
        assertEquals(Containment.values().length, words.size());
    }

    @Test
    void theBurnRateIsPerMinuteFromTheRun() {
        assertEquals(600, StarLifterScreenModel.perMinute(20, 40));
        assertEquals(0, StarLifterScreenModel.perMinute(20, 0), "no run, no rate");
    }

    @Test
    void theGaugeBandsFitTheStripAndDoNotOverlap() {
        for (int height = 40; height <= 140; height += 7) {
            Gauge g = StarLifterScreenModel.gauge(height);
            int prevEnd = 0;
            for (int band = 0; band < 3; band++) {
                assertTrue(g.bandTop(band) >= prevEnd, "band " + band + " at height " + height);
                assertTrue(g.bandHeight() >= 4);
                prevEnd = g.bandTop(band) + g.bandHeight();
            }
            assertTrue(prevEnd <= height, "the core band ends inside the strip at height " + height);
        }
    }

    @Test
    void theProbeReachesTheChosenBandButNeverALockedOne() {
        Gauge g = StarLifterScreenModel.gauge(70);
        for (int depth = 1; depth <= 3; depth++) {
            int y = g.probeEnd(depth, 2);
            int band = depth - 1;
            assertTrue(y >= g.bandTop(band) && y < g.bandTop(band) + g.bandHeight(), "depth " + depth + ": " + y);
        }
        int blocked = g.probeEnd(3, 1);
        assertTrue(blocked < g.bandTop(2), "a Mk I's probe stops above the core: " + blocked);
        assertTrue(g.probeEnd(0, 2) <= g.bandTop(0), "no depth chosen: the probe stays at the surface");
    }

    @Test
    void amountsReadInMillibucketsThenBuckets() {
        assertEquals("950 mB", StarLifterScreenModel.amount(950));
        assertEquals("8,000 mB", StarLifterScreenModel.amount(8_000));
        assertEquals("240 B", StarLifterScreenModel.amount(240_000));
        assertEquals("1,250 B", StarLifterScreenModel.amount(1_250_000));
    }
}
