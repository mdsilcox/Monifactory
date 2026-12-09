package dev.monifork.forkres.machine.voidminer;

import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.Kind;
import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.State;
import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.Status;
import dev.monifork.forkres.machine.voidminer.VoidMinerScreenModel.Tile;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The rules of the void miner's controller screen (owner feedback round 1, item 4): what the status line says, how
 * the booster and yield tiles read, and which way the next-deposit arrow points. Rules, not one layout: every state
 * has its own color and always a word, and nothing claims a state the machine is not in.
 */
class VoidMinerScreenModelTest {

    /** A formed Mk II on a Mk I deposit with everything it needs, not running yet, circuit 1. */
    private static State ready() {
        State s = new State();
        s.formed = true;
        s.machineMk = 2;
        s.hasDeposit = true;
        s.depositMk = 1;
        s.powerOk = true;
        s.circuit = 1;
        s.modeKnown = true;
        s.fluidNeedMb = 100;
        s.drillingFluidMb = 1000;
        s.yieldPercent = 75;
        return s;
    }

    @Test
    void everyKindHasItsOwnColor() {
        Set<Integer> colors = new HashSet<>();
        for (Kind k : Kind.values()) assertTrue(colors.add(k.color), k + " shares a color");
    }

    @Test
    void everyStatusCarriesWords() {
        State[] states = { ready(), notFormed(), noDeposit(false), noDeposit(true), needsMk(), running(), waiting() };
        for (State s : states) {
            Status st = VoidMinerScreenModel.status(s);
            assertNotNull(st.key());
            assertTrue(st.key().startsWith("forkres.void_miner.gui.status."), st.key());
        }
    }

    private static State notFormed() {
        State s = ready();
        s.formed = false;
        return s;
    }

    private static State noDeposit(boolean seam) {
        State s = ready();
        s.hasDeposit = false;
        s.seam = seam;
        return s;
    }

    private static State needsMk() {
        State s = ready();
        s.depositMk = 3;
        return s;
    }

    private static State running() {
        State s = ready();
        s.working = true;
        return s;
    }

    private static State waiting() {
        State s = ready();
        s.waiting = true;
        return s;
    }

    @Test
    void blockedWhenItCannotRunWhateverIsFed() {
        assertEquals(Kind.BLOCKED, VoidMinerScreenModel.status(notFormed()).kind());
        assertEquals(Kind.BLOCKED, VoidMinerScreenModel.status(noDeposit(false)).kind());
        assertEquals(Kind.BLOCKED, VoidMinerScreenModel.status(noDeposit(true)).kind());
        Status mk = VoidMinerScreenModel.status(needsMk());
        assertEquals(Kind.BLOCKED, mk.kind());
        assertEquals("III", mk.arg(), "names the Mk the deposit needs");
        State power = ready();
        power.powerOk = false;
        power.needsTier = "EV";
        Status hatch = VoidMinerScreenModel.status(power);
        assertEquals(Kind.BLOCKED, hatch.kind());
        assertEquals("EV", hatch.arg());
    }

    @Test
    void aSeamSaysSoAndOtherEmptyChunksDoNot() {
        assertNotEquals(VoidMinerScreenModel.status(noDeposit(true)).key(),
                VoidMinerScreenModel.status(noDeposit(false)).key());
    }

    @Test
    void runningOnlyWhileGregTechSaysItWorks() {
        assertEquals(Kind.RUNNING, VoidMinerScreenModel.status(running()).kind());
        assertNotEquals(Kind.RUNNING, VoidMinerScreenModel.status(ready()).kind());
    }

    @Test
    void waitingNamesWhatIsMissing() {
        assertEquals(Kind.WAITING, VoidMinerScreenModel.status(waiting()).kind());
        State fluid = ready();
        fluid.drillingFluidMb = 50;
        State cryo = ready();
        cryo.circuit = 2;
        cryo.modeCoolantMb = 50;
        State head = ready();
        head.circuit = 3;
        head.modeHead = true;
        Set<String> keys = new HashSet<>();
        for (State s : new State[] { waiting(), fluid, cryo, head }) {
            Status st = VoidMinerScreenModel.status(s);
            assertEquals(Kind.WAITING, st.kind(), st.key());
            assertTrue(keys.add(st.key()), "each missing input has its own words: " + st.key());
        }
    }

    @Test
    void idleWithoutACircuitAndIdleWhenReady() {
        State none = ready();
        none.circuit = 0;
        none.modeKnown = false;
        assertEquals(Kind.IDLE, VoidMinerScreenModel.status(none).kind());
        assertEquals(Kind.IDLE, VoidMinerScreenModel.status(ready()).kind());
        assertNotEquals(VoidMinerScreenModel.status(none).key(), VoidMinerScreenModel.status(ready()).key());
    }

    @Test
    void aCircuitOutsideTheModesIsNotCalledMissing() {
        State none = ready();
        none.circuit = 0;
        none.modeKnown = false;
        State wrong = ready();
        wrong.circuit = 7;
        wrong.modeKnown = false;
        assertNotEquals(VoidMinerScreenModel.status(none).key(), VoidMinerScreenModel.status(wrong).key());
    }

    @Test
    void pausedByGregTechOrThePlayerIsNeitherIdleNorRunning() {
        // GT suspends a multiblock after repeated power failures, and the player can pause it; either way it
        // stays stopped until turned back on, so the screen must not call it idle.
        State paused = ready();
        paused.paused = true;
        Status st = VoidMinerScreenModel.status(paused);
        assertEquals(Kind.WAITING, st.kind());
        assertNotEquals(VoidMinerScreenModel.status(ready()).key(), st.key());
        assertNotEquals(VoidMinerScreenModel.status(waiting()).key(), st.key());
        State pausedAndShort = ready();
        pausedAndShort.paused = true;
        pausedAndShort.drillingFluidMb = 0;
        assertEquals(st.key(), VoidMinerScreenModel.status(pausedAndShort).key(), "turning it on comes first");
    }

    @Test
    void boosterTileIsOnOnlyWhenTheModeUsesItAndItIsThere() {
        assertEquals(Tile.OFF, VoidMinerScreenModel.booster(false, true));
        assertEquals(Tile.OFF, VoidMinerScreenModel.booster(false, false));
        assertEquals(Tile.ON, VoidMinerScreenModel.booster(true, true));
        assertEquals(Tile.NONE, VoidMinerScreenModel.booster(true, false));
    }

    @Test
    void yieldTileReadsCenterEdgeOrNone() {
        assertEquals(Tile.CENTER, VoidMinerScreenModel.yieldTile(true, 100));
        assertEquals(Tile.EDGE, VoidMinerScreenModel.yieldTile(true, 75));
        assertEquals(Tile.NONE, VoidMinerScreenModel.yieldTile(false, 0));
    }

    @Test
    void tileWordsHaveTheirOwnColorsAndWords() {
        Set<Integer> colors = new HashSet<>();
        Set<String> keys = new HashSet<>();
        for (Tile t : Tile.values()) {
            assertTrue(keys.add(t.key), t + " shares its words");
            assertTrue(t.key.startsWith("forkres.void_miner.gui.tile."), t.key);
        }
        // ON and CENTER are both good news, so they may share green; the others must differ from it and each other.
        for (Tile t : new Tile[] { Tile.ON, Tile.OFF, Tile.NONE, Tile.EDGE }) {
            assertTrue(colors.add(t.color), t + " shares a color");
        }
    }

    @Test
    void arrowPointsTheCompassWayWithNorthUp() {
        assertEquals(0, VoidMinerScreenModel.arrowDegrees("N"));
        assertEquals(90, VoidMinerScreenModel.arrowDegrees("E"));
        assertEquals(180, VoidMinerScreenModel.arrowDegrees("S"));
        assertEquals(270, VoidMinerScreenModel.arrowDegrees("W"));
        assertEquals(45, VoidMinerScreenModel.arrowDegrees("NE"));
        assertEquals(315, VoidMinerScreenModel.arrowDegrees("NW"));
        assertEquals(-1, VoidMinerScreenModel.arrowDegrees("?"));
        assertEquals(-1, VoidMinerScreenModel.arrowDegrees(null));
    }

    @Test
    void romanNumeralsForEveryMk() {
        assertEquals("I", VoidMinerScreenModel.roman(1));
        assertEquals("II", VoidMinerScreenModel.roman(2));
        assertEquals("III", VoidMinerScreenModel.roman(3));
        assertEquals("IV", VoidMinerScreenModel.roman(4));
    }
}
