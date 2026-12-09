// Void miner: what the controller says about the next deposit must be true of the world (owner feedback round 1,
// item 6: "void miner says next ore deposit is 256 blocks away even though there are none nearby").
//   node --test fork/resource-checks/void_miner_regions.test.mjs
// It runs the pure region reader (server_scripts/fork_resources/void_miner/regions.js) against made-up worlds laid
// out the way GregTech lays out bedrock ore deposits, and checks every answer against a brute-force search.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const repo = fileURLToPath(new URL("../../", import.meta.url));
const src = readFileSync(repo + "kubejs/server_scripts/fork_resources/void_miner/regions.js", "utf8");
// KubeJS's Rhino has Math's functions but not its constants (Math.PI is undefined there, AGENTS.md): run the script
// with only the functions, so a constant that would break in game breaks here too.
const RhinoMath = Object.fromEntries(Object.getOwnPropertyNames(Math)
    .filter(k => typeof Math[k] == "function").map(k => [k, Math[k]]));
const Regions = new Function("Math", src + "\nreturn VoidMinerRegions;")(RhinoMath);
const lang = JSON.parse(readFileSync(repo + "kubejs/assets/forkres_void_miner/lang/en_us.json", "utf8"));

// The pack's layout: bedrockOreDistance 16, deposit size 15 (constants.js).
const GRID = 16;
const SIZE = 15;
const RINGS = 3;

/** A small seeded PRNG, so a failure names a world that can be replayed. */
function rng(seed) {
    let s = seed >>> 0;
    return () => {
        s = (s + 0x6D2B79F5) >>> 0;
        let t = s;
        t = Math.imul(t ^ (t >>> 15), t | 1);
        t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
        return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
}

/** A world: each grid center holds one of ids, or nothing with chance empty. */
function world(seed, ids, empty) {
    const cache = new Map();
    return (cx, cz) => {
        assert.ok(cx % GRID == 0 && cz % GRID == 0, "lookup is only asked about grid centers");
        const key = `${cx},${cz}`;
        if (!cache.has(key)) {
            const r = rng(seed ^ Math.imul(cx, 73856093) ^ Math.imul(cz, 19349663));
            cache.set(key, r() < empty ? null : ids[Math.floor(r() * ids.length)]);
        }
        return cache.get(key);
    };
}

/** The deposit of a chunk, the way GregTech fills them: the center's deposit within SIZE / 2 chunks of it. */
function depositOf(lookup, cx, cz) {
    const r = Math.floor(SIZE / 2);
    const gx = Math.round(cx / GRID) * GRID;
    const gz = Math.round(cz / GRID) * GRID;
    if (Math.abs(cx - gx) > r || Math.abs(cz - gz) > r) return null;
    return lookup(gx, gz);
}

/** Brute force: the distance from block (x, z) to the nearest block of a deposit other than here. */
function bruteNearest(lookup, x, z, here) {
    const reach = (RINGS + 2) * GRID;
    const ccx = Math.floor(x / 16);
    const ccz = Math.floor(z / 16);
    let best = Infinity;
    for (let cx = ccx - reach; cx <= ccx + reach; cx++) {
        for (let cz = ccz - reach; cz <= ccz + reach; cz++) {
            const id = depositOf(lookup, cx, cz);
            if (id == null || id === here) continue;
            const px = Math.max(cx * 16, Math.min(cx * 16 + 15, x));
            const pz = Math.max(cz * 16, Math.min(cz * 16 + 15, z));
            best = Math.min(best, Math.sqrt((px - x) * (px - x) + (pz - z) * (pz - z)));
        }
    }
    return best;
}

function ask(lookup, x, z) {
    const here = depositOf(lookup, Math.floor(x / 16), Math.floor(z / 16));
    return { here, ...Regions.nearestOther({ x, z, grid: GRID, size: SIZE, maxRings: RINGS, here, lookup }) };
}

test("no void miner text states a fixed distance to a deposit", () => {
    for (const [key, value] of Object.entries(lang)) {
        if (!key.startsWith("forkres.void_miner.")) continue;
        assert.doesNotMatch(value, /\d+\s*blocks/i, `${key} claims a distance without looking: "${value}"`);
    }
});

test("with no other deposit around, it names none, and says how far it looked", () => {
    const lookup = (cx, cz) => (cx == 0 && cz == 0 ? "iron" : null);
    const a = ask(lookup, 40, -25);
    assert.equal(a.here, "iron");
    assert.equal(a.found, null);
    assert.ok(a.within > 0);
    assert.ok(bruteNearest(lookup, 40, -25, "iron") >= a.within);
});

test("neighbors of the same kind don't count as another deposit", () => {
    const a = ask(() => "iron", 100, 100);
    assert.equal(a.found, null);
});

test("a different deposit due east is named, with its distance and direction", () => {
    const lookup = (cx, cz) => (cx == GRID && cz == 0 ? "copper" : "iron");
    // Controller at the center chunk of its region (chunk 0, 0), block (8, 8). The east deposit starts at chunk 9.
    const a = ask(lookup, 8, 8);
    assert.deepEqual(a.found, { id: "copper", blocks: (GRID - Math.floor(SIZE / 2)) * 16 - 8, dir: "E" });
});

test("every answer matches a brute-force search, anywhere in many worlds", () => {
    const ids = ["iron", "copper", "tin", "carbon", "redstone"];
    for (let seed = 1; seed <= 40; seed++) {
        const empty = [0, 0.3, 0.7, 0.95][seed % 4];
        const lookup = world(seed, ids.slice(0, 1 + (seed % ids.length)), empty);
        const r = rng(seed * 7919);
        for (let k = 0; k < 25; k++) {
            const x = Math.floor((r() - 0.5) * 20000);
            const z = Math.floor((r() - 0.5) * 20000);
            const a = ask(lookup, x, z);
            const truth = bruteNearest(lookup, x, z, a.here);
            const where = `seed ${seed}, block ${x}, ${z}`;
            if (a.found) {
                assert.notEqual(a.found.id, a.here, where);
                assert.equal(a.found.blocks, Math.floor(truth), `${where}: says ${a.found.blocks}, nearest is ${truth}`);
            } else {
                assert.ok(truth >= a.within, `${where}: says none within ${a.within}, but one is ${truth} away`);
            }
        }
    }
});

test("compass directions follow Minecraft: north is -Z, east is +X", () => {
    assert.equal(Regions.compass(0, -10), "N");
    assert.equal(Regions.compass(10, 0), "E");
    assert.equal(Regions.compass(0, 10), "S");
    assert.equal(Regions.compass(-10, 0), "W");
    assert.equal(Regions.compass(10, -10), "NE");
    assert.equal(Regions.compass(-10, 10), "SW");
});
