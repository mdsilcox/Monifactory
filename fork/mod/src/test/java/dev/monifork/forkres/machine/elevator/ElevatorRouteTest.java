package dev.monifork.forkres.machine.elevator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The controller page's pure helpers: which route a recipe is, where the pod is, and short counts. */
class ElevatorRouteTest {

    @Test
    void readsTheRouteFromTheRecipeId() {
        ElevatorRoute mars = ElevatorRoute.parse("fork_resources/space_elevator/freight_mars");
        assertEquals(ElevatorRoute.Kind.FREIGHT, mars.kind());
        assertEquals("mars", mars.key());
        assertEquals(ElevatorRoute.Kind.PUMP, ElevatorRoute.parse("fork_resources/space_elevator/pump_noble").kind());
        ElevatorRoute venus = ElevatorRoute.parse("fork_resources/space_elevator/siphon_venus");
        assertEquals(ElevatorRoute.Kind.SIPHON, venus.kind());
        assertEquals("venus", venus.key());
    }

    @Test
    void anythingElseIsNoRoute() {
        assertNull(ElevatorRoute.parse(null));
        assertNull(ElevatorRoute.parse(""));
        assertNull(ElevatorRoute.parse("fork_resources/space_elevator/controller"));
        assertNull(ElevatorRoute.parse("gtceu:macerator/whatever"));
    }

    @Test
    void planetRoutesShowAPlanetAndOrbitRoutesDoNot() {
        assertEquals("ad_astra:textures/environment/glacio.png",
                ElevatorRoute.parse("x/freight_glacio").planetTexture());
        assertEquals("ad_astra:textures/environment/mercury.png",
                ElevatorRoute.parse("x/siphon_mercury").planetTexture());
        assertNull(ElevatorRoute.parse("x/pump_helium").planetTexture());
    }

    @Test
    void thePodClimbsForHalfTheTripAndComesBackDown() {
        assertEquals(0f, ElevatorRoute.podClimb(0f), 1e-6);
        assertEquals(0.5f, ElevatorRoute.podClimb(0.25f), 1e-6);
        assertEquals(1f, ElevatorRoute.podClimb(0.5f), 1e-6);
        assertEquals(0.5f, ElevatorRoute.podClimb(0.75f), 1e-6);
        assertEquals(0f, ElevatorRoute.podClimb(1f), 1e-6);
        assertEquals(0f, ElevatorRoute.podClimb(-3f), 1e-6);
        assertEquals(0f, ElevatorRoute.podClimb(7f), 1e-6);
    }

    @Test
    void countsFitASlot() {
        assertEquals("0", ElevatorRoute.compact(0));
        assertEquals("192", ElevatorRoute.compact(192));
        assertEquals("999", ElevatorRoute.compact(999));
        assertEquals("1.5k", ElevatorRoute.compact(1500));
        assertEquals("6k", ElevatorRoute.compact(6000));
        assertEquals("19k", ElevatorRoute.compact(19_200));
        assertEquals("192k", ElevatorRoute.compact(192_000));
        assertEquals("1.2M", ElevatorRoute.compact(1_200_000));
        for (long n : new long[] { 7, 64, 999, 1001, 9999, 99_999, 999_999, 25_000_000, 3_000_000_000L }) {
            assertTrue(ElevatorRoute.compact(n).length() <= 4, n + " -> " + ElevatorRoute.compact(n));
        }
    }
}
