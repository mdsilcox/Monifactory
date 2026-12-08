// priority: 50
/**
 * The star lifter's structure, worked out from a few numbers instead of typed out block by block, so the Mk I
 * and the grander Mk II share one design. Pure JS (no KubeJS calls): fork/resource-checks/star_lifter_pattern.test.mjs
 * checks it in Node.
 *
 * The design is a gyroscope in orbit around a miniature star (the render draws the star):
 * - a round base platform of casing, with a glass lens under the star; hatches go anywhere in the base;
 * - an equatorial containment ring of casing at the star's height, with omnic matrix coil nodes where the plasma
 *   streams land (4 on the Mk I, 8 on the Mk II), each held up by a frame strut;
 * - glass meridian rings standing on the base, crossing over the star (1 on the Mk I, 2 on the Mk II, where they
 *   meet at a coil node on top that takes the polar jet);
 * - a hollow of air around the star; every other cell is free for the player.
 *
 * Symbols: @ controller, C base casing (or a hatch), R ring casing, K coil node, G glass, F frame, " " air, # any.
 */
const StarLifterGeometry = {
    /** Ring radius in blocks per tier. The star sits ringRadius + 1 above the base. */
    RING_RADIUS: { 1: 5, 2: 7 },

    /**
     * @param {number} tier 1 (Mk I) or 2 (Mk II)
     * @returns {{aisles: string[][], center: {x, y, z}, anchor: {x, y, z}, ringRadius: number,
     *            nodes: {dx, dy, dz}[], meridians: number}}
     *   aisles back to front, each a list of rows bottom to top (FactoryBlockPattern.start() order); center is
     *   the star's cell (x across, y up, z aisle index); anchor is the star relative to the controller (x across,
     *   y up, z back into the structure), for the render; nodes are the coil nodes relative to the star.
     */
    layout: (tier) => {
        const R = StarLifterGeometry.RING_RADIUS[tier];
        const cy = R + 1;
        const height = cy + R + 1;
        const meridians = tier >= 2 ? 2 : 1;
        const inBand = (r) => r >= R - 0.5 && r < R + 0.5;

        // Coil nodes on the equator: the four axis points, plus the four diagonals on the Mk II.
        const nodes = [];
        const nodeKey = {};
        const addNode = (dx, dy, dz) => {
            nodes.push({ dx: dx, dy: dy, dz: dz });
            nodeKey[`${dx},${dy},${dz}`] = true;
        };
        [[R, 0], [-R, 0], [0, R], [0, -R]].forEach(p => addNode(p[0], 0, p[1]));
        // Rhino rejects a const inside a block, so the diagonal offset is declared here (and it has no Math.SQRT2).
        const d = Math.round(R / Math.sqrt(2));
        if (tier >= 2) {
            [[d, d], [-d, d], [d, -d], [-d, -d]].forEach(p => addNode(p[0], 0, p[1]));
            // The two meridian rings meet over the star: a node for the polar jet.
            addNode(0, R, 0);
        }

        const cell = (dx, y, dz) => {
            const dy = y - cy;
            const flat = Math.hypot(dx, dz);
            if (nodeKey[`${dx},${dy},${dz}`]) return "K";
            if (y == 0) {
                if (dx == 0 && dz == R) return "@";
                if (flat <= 1.5) return "G";
                if (flat <= R + 0.5) return "C";
                return "#";
            }
            if (dy == 0 && inBand(flat)) return "R";
            if (dz == 0 && inBand(Math.hypot(dx, dy))) return "G";
            if (meridians >= 2 && dx == 0 && inBand(Math.hypot(dz, dy))) return "G";
            // Struts hold each equatorial node up from the base.
            if (dy < 0 && nodeKey[`${dx},0,${dz}`]) return "F";
            if (Math.hypot(dx, dy, dz) <= R - 1.5) return " ";
            return "#";
        };

        // Rhino rejects a const or let declared inside a for body (it sees a redeclaration on the
        // second pass), so each row and aisle is built by its own function.
        const rowAt = (y, dz) => {
            let row = "";
            for (let dx = -R; dx <= R; dx++) row += cell(dx, y, dz);
            return row;
        };
        const aisleAt = (dz) => {
            const result = [];
            for (let y = 0; y < height; y++) result.push(rowAt(y, dz));
            return result;
        };
        const aisles = [];
        for (let dz = -R; dz <= R; dz++) aisles.push(aisleAt(dz));
        let baseCells = 0;
        aisles.forEach(a => { baseCells += a[0].split("C").length - 1; });
        return {
            aisles: aisles,
            baseCells: baseCells,
            center: { x: R, y: cy, z: R },
            anchor: { x: 0, y: cy, z: R },
            ringRadius: R,
            nodes: nodes,
            meridians: meridians,
        };
    },
};
