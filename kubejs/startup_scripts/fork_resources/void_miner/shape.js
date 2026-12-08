// priority: 790
/**
 * The void miner's shape, one generator for all four Mks so each one is the last one grown.
 *
 * A glass chamber on a casing floor holds the rift; a casing deck above it carries a glass drill shaft with a
 * casing cap. Higher Mks are wider and taller, raise frame pylons at the corners, and (Mk III and up) ring the shaft
 * with a collar. Mk IV trims its deck, collar and cap with darmstadtium accent casing.
 *
 * Plain data and functions only. Also global.VoidMinerShape, for the test instance's build command
 * (server_scripts/fork_resources/void_miner/dev_tools.js).
 *
 * Symbols: @ controller, C casing (or a hatch), A accent casing, G glass, F frame, space air, # anything.
 */
const VoidMinerShape = {
    /**
     * Per Mk: R half the footprint (footprint 2R+1), H chamber height, S shaft height, W shaft half width (the
     * shaft's glass ring is 2W+1 wide), P pylon height above the deck (0: none), collar: whether the shaft has one.
     */
    SIZES: {
        1: { R: 2, H: 2, S: 3, W: 1, P: 0, collar: false, accent: false },
        2: { R: 3, H: 3, S: 4, W: 1, P: 2, collar: false, accent: false },
        3: { R: 4, H: 3, S: 6, W: 2, P: 3, collar: true, accent: false },
        4: { R: 5, H: 4, S: 8, W: 2, P: 5, collar: true, accent: true },
    },

    /** The block at x across (-R..R), y up (0 = floor), z back (0 = front face, where the controller sits). */
    at: (mk, x, y, z) => {
        const s = VoidMinerShape.SIZES[mk];
        const dx = Math.abs(x);
        const dz = Math.abs(z - s.R);
        const ring = Math.max(dx, dz);
        const deck = s.H + 1;
        const top = deck + s.S + 1;
        const trim = s.accent ? "A" : "C";
        if (y == 0) return x == 0 && z == 0 ? "@" : "C";
        if (y <= s.H) {
            if (ring < s.R) return " ";
            return dx == s.R && dz == s.R ? "F" : "G";
        }
        if (y == deck) {
            if (ring < s.W) return " ";
            return ring == s.R ? trim : "C";
        }
        if (y < top) {
            if (ring < s.W) return " ";
            if (ring == s.W) return dx == s.W && dz == s.W ? "F" : "G";
            if (s.collar && ring == s.W + 1 && y == deck + Math.ceil(s.S / 2)) return trim;
            if (dx == s.R && dz == s.R && y - deck <= s.P) return "F";
            return "#";
        }
        if (ring <= s.W) return ring == 0 ? trim : "C";
        return "#";
    },

    /** Height of the whole machine in blocks. */
    height: mk => {
        const s = VoidMinerShape.SIZES[mk];
        return s.H + s.S + 3;
    },

    /**
     * The aisles for FactoryBlockPattern: aisles run from the back to the front (so the controller's aisle is last)
     * and each aisle lists its rows from the bottom up (foundation.md section 5).
     */
    aisles: mk => {
        const s = VoidMinerShape.SIZES[mk];
        const out = [];
        // Declared at function level: Rhino keeps a const or let in a nested block across calls (AGENTS.md), which
        // made each aisle collect every earlier aisle's rows on the second call.
        let x, y, z, rows, row;
        for (z = 2 * s.R; z >= 0; z--) {
            rows = [];
            for (y = 0; y < VoidMinerShape.height(mk); y++) {
                row = "";
                for (x = -s.R; x <= s.R; x++) row += VoidMinerShape.at(mk, x, y, z);
                rows.push(row);
            }
            out.push(rows);
        }
        return out;
    },

    /** How many blocks of a symbol the shape has. */
    count: (mk, symbol) => {
        let n = 0;
        let i;
        VoidMinerShape.aisles(mk).forEach(rows => rows.forEach(row => {
            for (i = 0; i < row.length; i++) if (row[i] == symbol) n++;
        }));
        return n;
    },
};
global.VoidMinerShape = VoidMinerShape;
