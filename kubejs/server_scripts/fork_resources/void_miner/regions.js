// priority: 605
/**
 * Where the nearest other deposit is, worked out from the world instead of assumed.
 *
 * GregTech starts a deposit only at chunks whose coordinates are both multiples of bedrockOreDistance (the grid), and
 * each one fills the (size) by (size) chunks around that center. Each grid cell rolls its own deposit by weight, so
 * a neighbor can hold the same kind, and a dimension with no deposits (or a region read before deposits existed)
 * holds none. So the controller looks at the actual grid centers, ring by ring, and only names a deposit once no
 * unread ring could hold a nearer one.
 *
 * Pure JS (no KubeJS or Java calls), so fork/resource-checks/void_miner_regions.test.mjs runs it in Node.
 */
const VoidMinerRegions = {
    COMPASS: ["N", "NE", "E", "SE", "S", "SW", "W", "NW"],

    /** Compass direction from one block to another: north is -Z, east is +X. */
    compass: (dx, dz) => {
        // Eighths of a turn: Math.atan(1) is a quarter of pi (Rhino has no Math.PI, AGENTS.md).
        const i = ((Math.round(Math.atan2(dx, -dz) / Math.atan(1)) % 8) + 8) % 8;
        return VoidMinerRegions.COMPASS[i];
    },

    /** The block of [lo, hi] nearest to v. */
    clamp: (v, lo, hi) => Math.max(lo, Math.min(hi, v)),

    /**
     * The nearest deposit that differs from the one here.
     *
     * q: { x, z: the controller's block; grid: bedrockOreDistance in chunks; size: deposit size in chunks (at most
     * grid); maxRings: how many rings of grid cells to read at most; here: the deposit id here, or null;
     * lookup(centerChunkX, centerChunkZ): the deposit id of that grid center, or null when it has none }.
     *
     * Returns { found, within }: found is { id, blocks, dir } (blocks: the straight-line distance in whole blocks to
     * the deposit's nearest block; dir: the compass direction to it) or null. within is how far the reading reaches:
     * no deposit other than the one here is closer than within blocks, except found itself.
     */
    nearestOther: q => {
        const R = VoidMinerRegions;
        const g = q.grid;
        const r = Math.floor(q.size / 2);
        const ox = Math.round(Math.floor(q.x / 16) / g) * g;
        const oz = Math.round(Math.floor(q.z / 16) / g) * g;
        let best = null;
        let within = 0;
        let ring, i, j, cx, cz, id, px, pz, d;
        for (ring = 0; ring <= q.maxRings; ring++) {
            for (i = -ring; i <= ring; i++) {
                for (j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                    cx = ox + i * g;
                    cz = oz + j * g;
                    id = q.lookup(cx, cz);
                    if (id == null || id === q.here) continue;
                    px = R.clamp(q.x, (cx - r) * 16, (cx + r) * 16 + 15);
                    pz = R.clamp(q.z, (cz - r) * 16, (cz + r) * 16 + 15);
                    d = Math.sqrt((px - q.x) * (px - q.x) + (pz - q.z) * (pz - q.z));
                    if (best == null || d < best.exact) {
                        best = { id: id, exact: d, blocks: Math.floor(d), dir: R.compass(px - q.x, pz - q.z) };
                    }
                }
            }
            // The nearest block any unread cell's deposit could have: one ring further out, on the nearest side.
            within = Math.min(
                (ox + (ring + 1) * g - r) * 16 - q.x,
                q.x - ((ox - (ring + 1) * g + r) * 16 + 15),
                (oz + (ring + 1) * g - r) * 16 - q.z,
                q.z - ((oz - (ring + 1) * g + r) * 16 + 15));
            if (best != null && best.exact <= within) break;
        }
        if (best != null && best.exact > within) best = null;
        return { found: best == null ? null : { id: best.id, blocks: best.blocks, dir: best.dir }, within: within };
    },
};
