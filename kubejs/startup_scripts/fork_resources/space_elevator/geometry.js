// priority: 50
/**
 * The space elevator's structure, worked out from a few numbers instead of typed out block by block, so the Mk I
 * and the grander Mk II share one design. Pure JS (no KubeJS calls):
 * fork/resource-checks/space_elevator_pattern.test.mjs checks it in Node.
 *
 * The design is the Lunar Gantry the owner picked in feedback round 1 (2026-12-08; mockup in the shared notes,
 * se-redesign/se-option-c.png):
 * - a round pad of casing with a gold trim rim; hatches go anywhere in the pad's floor or its low wall;
 * - a low round wall, two blocks high, with a band of glass windows and a trim rim on top; the controller sits in
 *   the middle of the front wall;
 * - a 3x3 anchor pad, two blocks high, in the middle of the floor, with the tether column rising from it;
 * - pillars (4 on the Mk I, 8 on the Mk II) standing inside the wall, holding up a halo: a trim ring with four
 *   spokes and an anchor collar around the tether (one halo on the Mk I, two on the Mk II);
 * - the tether above the last halo; the render carries it on into the sky.
 *
 * Symbols: @ controller, C casing (or a hatch), S spoke casing, X trim, A anchor, G glass, F pillar frame,
 * T tether frame, # any.
 */
const SpaceElevatorGeometry = {
    /** Pad radius, pillar ring radius, halo heights and the tether's top row, per tier. */
    TIERS: {
        1: { radius: 6, halos: [11], tetherTop: 17, diagonals: false },
        2: { radius: 8, halos: [11, 17], tetherTop: 23, diagonals: true },
    },

    /**
     * @param {number} tier 1 (Mk I) or 2 (Mk II)
     * @returns {{aisles: string[][], anchor: {x, y, z}, columnTop: number, radius: number, minCasings: number}}
     *   aisles back to front, each a list of rows bottom to top (FactoryBlockPattern.start() order); anchor is the
     *   tether's foot relative to the controller (x across, y up, z back into the structure), for the render;
     *   columnTop is the tether's top face above the anchor, where the render takes over; minCasings is how many
     *   casings the pattern asks for (the rest of the pad may be hatches).
     */
    layout: (tier) => {
        const T = SpaceElevatorGeometry.TIERS[tier];
        const r = T.radius;
        const pr = r - 2;
        const size = 2 * r + 1;
        const height = T.tetherTop + 1;
        // Round shapes from whole numbers only, so Rhino and Node agree to the block.
        const inside = (x, z, rad) => x * x + z * z <= rad * rad + rad;
        const onRing = (x, z, rad) => inside(x, z, rad) && !inside(x, z, rad - 1);
        const lastHalo = T.halos[T.halos.length - 1];

        // Declared up front: Rhino rejects a let or const in a nested block of a function it runs more than once.
        const d = Math.round(pr / Math.sqrt(2));
        const pillars = [[0, pr], [0, -pr], [pr, 0], [-pr, 0]];
        if (T.diagonals) pillars.push([d, d], [-d, d], [d, -d], [-d, -d]);
        let x, y, z, i, row, rows;
        const isPillar = (x, z) => pillars.some(p => p[0] == x && p[1] == z);

        const cell = (x, y, z) => {
            const ring = onRing(x, z, r);
            const anchor = Math.abs(x) <= 1 && Math.abs(z) <= 1;
            const center = x == 0 && z == 0;
            if (y == 0) return inside(x, z, r) ? (ring ? "X" : "C") : "#";
            if (y == 1 && x == 0 && z == r) return "@";
            if (y <= 2) {
                if (ring) return y == 1 && (x + z) % 2 == 0 ? "G" : "C";
                if (anchor) return "A";
                if (isPillar(x, z)) return "F";
                return "#";
            }
            if (y == 3 && ring) return "X";
            if (center && y >= 3) return "T";
            if (T.halos.indexOf(y) >= 0) {
                if (onRing(x, z, pr)) return "X";
                if (anchor) return "A";
                if ((x == 0 || z == 0) && inside(x, z, pr)) return "S";
                return "#";
            }
            if (y < lastHalo && isPillar(x, z)) return "F";
            return "#";
        };

        // Aisles back (z = -r) to front (z = r, the controller's side); rows bottom to top; x left to right.
        const aisles = [];
        let casings = 0;
        for (z = -r; z <= r; z++) {
            rows = [];
            for (y = 0; y < height; y++) {
                row = "";
                for (x = -r; x <= r; x++) row += cell(x, y, z);
                for (i = 0; i < row.length; i++) if (row[i] == "C") casings++;
                rows.push(row);
            }
            aisles.push(rows);
        }
        return {
            aisles: aisles,
            anchor: { x: 0, y: 0, z: r },
            columnTop: T.tetherTop - 1 + 0.5,
            radius: r,
            size: size,
            minCasings: Math.floor(casings * 0.6),
        };
    },
};
