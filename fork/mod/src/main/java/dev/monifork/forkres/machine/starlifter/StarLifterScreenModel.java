package dev.monifork.forkres.machine.starlifter;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * The rules behind the star lifter's controller screen, in plain Java (no game classes) so they are unit tested:
 * the status line, the containment tile, the depth gauge's geometry and how amounts read. The widget
 * ({@link StarLifterPanelWidget}) draws what this decides.
 */
public final class StarLifterScreenModel {

    private static final String KEY = "forkres.star_lifter.gui.";

    private StarLifterScreenModel() {}

    /** What the status line can be. Each kind has its own color, and the line always carries a word too. */
    public enum Kind {
        RUNNING(0x3FE07F), WAITING(0xE0A020), BLOCKED(0xE05050), IDLE(0x9A9AAE);

        public final int color;

        Kind(int color) {
            this.color = color;
        }
    }

    /** A status: its kind and the lang key of its words. */
    public record Status(Kind kind, String key) {}

    /** What the screen knows about the lifter, gathered from both sides (see {@link StarLifterPanelWidget}). */
    public static final class State {
        public boolean inOrbit;
        public boolean formed;
        /** 1 for the Mk I, 2 for the Mk II. */
        public int tier;
        /** The programmed circuit in the input buses, 0 if none. */
        public int circuit;
        public boolean working;
        /** GT's recipe logic is waiting (power ran short). */
        public boolean waiting;
        public long containmentMb;
    }

    public static Status status(State s) {
        if (!s.inOrbit) return new Status(Kind.BLOCKED, KEY + "status.not_in_orbit");
        if (!s.formed) return new Status(Kind.BLOCKED, KEY + "status.not_formed");
        if (s.circuit == 3 && s.tier < 2) return new Status(Kind.BLOCKED, KEY + "status.needs_mk2");
        if (s.working) return new Status(Kind.RUNNING, KEY + "status.running");
        if (s.waiting) return new Status(Kind.WAITING, KEY + "status.no_power");
        if (s.circuit < 1 || s.circuit > 3) return new Status(Kind.IDLE, KEY + "status.no_circuit");
        if (s.containmentMb <= 0) return new Status(Kind.WAITING, KEY + "status.no_containment");
        return new Status(Kind.IDLE, KEY + "status.idle");
    }

    /** The containment tile and the ring around the star. */
    public enum Containment {
        STABLE(0x3FD9FF, KEY + "containment.stable"),
        LOW(0xE0A020, KEY + "containment.low"),
        EMPTY(0xE05050, KEY + "containment.empty");

        public final int color;
        public final String key;

        Containment(int color, String key) {
            this.color = color;
            this.key = key;
        }
    }

    /** EMPTY with none left, LOW with under a minute left at the current burn rate, STABLE otherwise. */
    public static Containment containment(long mb, long burnPerMinute) {
        if (mb <= 0) return Containment.EMPTY;
        if (burnPerMinute > 0 && mb < burnPerMinute) return Containment.LOW;
        return Containment.STABLE;
    }

    /** An amount per run, as an amount per minute. */
    public static long perMinute(long perRun, int runTicks) {
        return runTicks <= 0 ? 0 : perRun * 1200 / runTicks;
    }

    /** "950 mB", "8,000 mB", then whole buckets from 100 buckets up: "240 B". */
    public static String amount(long mb) {
        NumberFormat f = NumberFormat.getIntegerInstance(Locale.US);
        return mb < 100_000 ? f.format(mb) + " mB" : f.format(mb / 1000) + " B";
    }

    /** The depth gauge: a label row, then three bands (photospheric, radiative, core) from the top. */
    public static Gauge gauge(int height) {
        return new Gauge(Math.max(5, (height - LABEL) / 3));
    }

    private static final int LABEL = 9;

    public record Gauge(int pitch) {
        /** Top of a band (0 photospheric, 1 radiative, 2 core), relative to the gauge's top. */
        public int bandTop(int band) {
            return LABEL + band * pitch;
        }

        /** Each band leaves a one-pixel gap under it. */
        public int bandHeight() {
            return pitch - 1;
        }

        /**
         * Where the lift probe ends for a depth (1 to 3, 0 when none is chosen) on a tier: in the middle of the
         * chosen band, at the surface with none, and just above the core on a Mk I, which cannot reach it.
         */
        public int probeEnd(int depth, int tier) {
            if (depth < 1 || depth > 3) return bandTop(0);
            if (depth == 3 && tier < 2) return bandTop(2) - 2;
            return bandTop(depth - 1) + bandHeight() / 2;
        }
    }
}
