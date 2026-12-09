package dev.monifork.forkres.machine.voidminer;

/**
 * The rules behind the void miner's controller screen, in plain Java (no game classes) so they are unit tested: the
 * status line, the booster and yield tiles, and the next-deposit arrow. {@link VoidMinerPanelWidget} draws what this
 * decides. Colors match the star lifter's and space elevator's screens.
 */
public final class VoidMinerScreenModel {

    private static final String KEY = "forkres.void_miner.gui.";
    private static final String[] ROMAN = { "", "I", "II", "III", "IV" };
    private static final String[] COMPASS = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };

    private VoidMinerScreenModel() {}

    /** What the status line can be. Each kind has its own color, and the line always carries a word too. */
    public enum Kind {
        RUNNING(0x3FE07F), WAITING(0xE0A020), BLOCKED(0xE05050), IDLE(0x9A9AAE);

        public final int color;

        Kind(int color) {
            this.color = color;
        }
    }

    /** A status: its kind, the lang key of its words and the one argument they take ("" if none). */
    public record Status(Kind kind, String key, String arg) {}

    /** What the screen knows about the miner, gathered from both sides (see {@link VoidMinerPanelWidget}). */
    public static final class State {
        public boolean formed;
        /** The controller's Mk, 1 to 4. */
        public int machineMk;
        /** A deposit the void miner mines is under the controller's chunk. */
        public boolean hasDeposit;
        /** The controller stands on the one chunk seam between two regions. */
        public boolean seam;
        public int depositMk;
        /** The energy hatches reach the deposit's tier; if not, needsTier names it. */
        public boolean powerOk = true;
        public String needsTier = "";
        public boolean working;
        /** GT's recipe logic is waiting (power ran short). */
        public boolean waiting;
        /** GT's recipe logic is suspended: paused by the player, or by GT after power failed several runs in a row. */
        public boolean paused;
        /** The programmed circuit in the input buses, 0 if none. */
        public int circuit;
        /** The circuit picks a run mode; the next three fields say what that mode needs. */
        public boolean modeKnown;
        public int fluidNeedMb;
        public int modeCoolantMb;
        public boolean modeHead;
        public long drillingFluidMb;
        public long cryotheumMb;
        public int drillHeads;
        public int yieldPercent;
    }

    public static Status status(State s) {
        if (!s.formed) return new Status(Kind.BLOCKED, KEY + "status.not_formed", "");
        if (!s.hasDeposit) return new Status(Kind.BLOCKED, KEY + (s.seam ? "status.seam" : "status.no_deposit"), "");
        if (s.depositMk > s.machineMk) return new Status(Kind.BLOCKED, KEY + "status.needs_mk", roman(s.depositMk));
        if (!s.powerOk) return new Status(Kind.BLOCKED, KEY + "status.needs_hatch", s.needsTier);
        if (s.working) return new Status(Kind.RUNNING, KEY + "status.running", "");
        if (s.paused) return new Status(Kind.WAITING, KEY + "status.paused", "");
        if (s.waiting) return new Status(Kind.WAITING, KEY + "status.no_power", "");
        if (!s.modeKnown) {
            return new Status(Kind.IDLE, KEY + (s.circuit == 0 ? "status.no_circuit" : "status.wrong_circuit"), "");
        }
        if (s.drillingFluidMb < s.fluidNeedMb) return new Status(Kind.WAITING, KEY + "status.no_drilling_fluid", "");
        if (s.modeCoolantMb > 0 && s.cryotheumMb < s.modeCoolantMb) {
            return new Status(Kind.WAITING, KEY + "status.no_cryotheum", "");
        }
        if (s.modeHead && s.drillHeads <= 0) return new Status(Kind.WAITING, KEY + "status.no_drill_head", "");
        return new Status(Kind.IDLE, KEY + "status.idle", "");
    }

    /** The words on a tile, each with its color. */
    public enum Tile {
        ON(0x3FE07F, KEY + "tile.on"),
        OFF(0x8A8AA0, KEY + "tile.off"),
        NONE(0xE05050, KEY + "tile.none"),
        CENTER(0x3FE07F, KEY + "tile.center"),
        EDGE(0xE0A020, KEY + "tile.edge");

        public final int color;
        public final String key;

        Tile(int color, String key) {
            this.color = color;
            this.key = key;
        }
    }

    /** A booster tile: ON when the circuit's mode uses it and it is loaded, NONE when used but missing, else OFF. */
    public static Tile booster(boolean used, boolean present) {
        if (!used) return Tile.OFF;
        return present ? Tile.ON : Tile.NONE;
    }

    /** The yield tile: CENTER (reads FULL) at full yield (the center chunk and its four neighbors), EDGE below it. */
    public static Tile yieldTile(boolean hasDeposit, int yieldPercent) {
        if (!hasDeposit) return Tile.NONE;
        return yieldPercent >= 100 ? Tile.CENTER : Tile.EDGE;
    }

    /** Degrees clockwise from up (north) for a compass word, or -1 for anything else. */
    public static int arrowDegrees(String dir) {
        for (int i = 0; i < COMPASS.length; i++) {
            if (COMPASS[i].equals(dir)) return i * 45;
        }
        return -1;
    }

    public static String roman(int mk) {
        return mk >= 1 && mk < ROMAN.length ? ROMAN[mk] : String.valueOf(mk);
    }
}
