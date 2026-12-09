// Space elevator structure rules (the Lunar Gantry the owner picked in feedback round 1), checked without booting
// the game:
//   node --test fork/resource-checks/space_elevator_pattern.test.mjs
// It evaluates the startup script that builds the multiblock pattern (pure JS, no KubeJS calls) and checks the
// rules a FactoryBlockPattern needs and the rules the design promises, not one exact layout.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const repo = fileURLToPath(new URL("../../", import.meta.url));
const src = readFileSync(repo + "kubejs/startup_scripts/fork_resources/space_elevator/geometry.js", "utf8");
const Geometry = new Function(src + "\nreturn SpaceElevatorGeometry;")();
const TIERS = [1, 2];
// Symbols: @ controller, C casing (or a hatch), S spoke casing, X trim, A anchor, G glass, F pillar frame,
// T tether frame, " " air, # any.
const SOLID = new Set(["@", "C", "S", "X", "A", "G", "F", "T"]);

function cells(layout, ch) {
    const out = [];
    layout.aisles.forEach((aisle, a) => aisle.forEach((row, y) => [...row].forEach((c, x) => {
        if (c === ch) out.push({ a, y, x });
    })));
    return out;
}

const at = (L, a, y, x) => (L.aisles[a] && L.aisles[a][y] ? L.aisles[a][y][x] : undefined);

for (const tier of TIERS) {
    const L = Geometry.layout(tier);
    const width = L.aisles[0][0].length;
    const height = L.aisles[0].length;
    const mid = (width - 1) / 2;

    test(`Mk ${tier}: every aisle has the same rows and every row the same width`, () => {
        assert.ok(L.aisles.length >= 9);
        for (const aisle of L.aisles) {
            assert.equal(aisle.length, height);
            for (const row of aisle) assert.equal(row.length, width);
        }
    });

    test(`Mk ${tier}: only known symbols`, () => {
        for (const aisle of L.aisles) for (const row of aisle) assert.match(row, /^[@CSXAGFT #]+$/);
    });

    test(`Mk ${tier}: mirror symmetric left to right and front to back (but for the controller)`, () => {
        for (const aisle of L.aisles) for (const row of aisle) {
            assert.equal(row, [...row].reverse().join(""));
        }
        const n = L.aisles.length;
        for (let a = 0; a < n; a++) for (let y = 0; y < height; y++) {
            const front = L.aisles[n - 1 - a][y].replace("@", "C");
            const back = L.aisles[a][y].replace("@", "C");
            // Glass and casing alternate around the wall, so compare solidity, not the exact block.
            for (let x = 0; x < width; x++) {
                assert.equal(SOLID.has(front[x]), SOLID.has(back[x]), `aisle ${a}, row ${y}, x ${x}`);
            }
        }
    });

    test(`Mk ${tier}: one controller, in the front (last) aisle, centered, in the wall above the floor`, () => {
        const c = cells(L, "@");
        assert.equal(c.length, 1);
        assert.equal(c[0].a, L.aisles.length - 1, "aisles run back to front, so the controller's aisle is last");
        assert.equal(c[0].x, mid);
        assert.ok(c[0].y >= 1, "above the floor, so it can be reached from outside");
        assert.ok(SOLID.has(at(L, c[0].a, c[0].y - 1, c[0].x)), "it stands on the structure");
    });

    test(`Mk ${tier}: the render anchor is the tether's foot, given from the controller`, () => {
        const c = cells(L, "@")[0];
        const footAisle = (L.aisles.length - 1) / 2;
        assert.equal(L.anchor.x, 0);
        assert.equal(L.anchor.y, 0, "level with the controller");
        assert.equal(L.anchor.z, (L.aisles.length - 1) - footAisle);
        assert.equal(at(L, footAisle, c.y, mid), "A", "the anchor pad is under the tether");
    });

    test(`Mk ${tier}: an unbroken tether column straight up the middle to the top the render takes over from`, () => {
        const footAisle = (L.aisles.length - 1) / 2;
        const tether = cells(L, "T");
        assert.ok(tether.every(t => t.a === footAisle && t.x === mid), "every tether block is on the center line");
        const ys = tether.map(t => t.y).sort((p, q) => p - q);
        for (let i = 1; i < ys.length; i++) assert.equal(ys[i], ys[i - 1] + 1, "no gap in the tether");
        assert.equal(ys[ys.length - 1], height - 1, "the tether is the top of the structure");
        const c = cells(L, "@")[0];
        assert.equal(L.columnTop, ys[ys.length - 1] - c.y + 0.5, "columnTop: the tether's top face over the anchor");
        assert.ok(SOLID.has(at(L, footAisle, ys[0] - 1, mid)), "the tether stands on the anchor pad");
    });

    test(`Mk ${tier}: one connected structure (nothing floats)`, () => {
        const solid = [];
        L.aisles.forEach((aisle, a) => aisle.forEach((row, y) => [...row].forEach((ch, x) => {
            if (SOLID.has(ch)) solid.push(`${a},${y},${x}`);
        })));
        const set = new Set(solid);
        const seen = new Set([solid[0]]);
        const queue = [solid[0]];
        while (queue.length) {
            const [a, y, x] = queue.pop().split(",").map(Number);
            for (const [da, dy, dx] of [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]]) {
                const k = `${a + da},${y + dy},${x + dx}`;
                if (set.has(k) && !seen.has(k)) {
                    seen.add(k);
                    queue.push(k);
                }
            }
        }
        assert.equal(seen.size, set.size);
    });

    test(`Mk ${tier}: has every part (casing for hatches, trim, anchor, glass, pillars, tether)`, () => {
        assert.ok(cells(L, "C").length >= L.minCasings + 12, "room for hatches beyond the casing minimum");
        assert.ok(L.minCasings >= 40);
        assert.ok(cells(L, "X").length >= 30, "trim");
        assert.ok(cells(L, "A").length >= 9, "anchor");
        assert.ok(cells(L, "G").length >= 12, "glass");
        assert.ok(cells(L, "F").length >= 4 * 8, "pillars");
        assert.ok(cells(L, "T").length >= 10, "tether");
    });

    test(`Mk ${tier}: hatch casing sits only on the ground (floor and wall), never up on the halo`, () => {
        const top = Math.max(...cells(L, "C").map(c => c.y));
        assert.ok(top <= 3, `casing up to row ${top}`);
    });
}

test("Mk 2 is visibly grander than Mk 1: wider, taller, more pillars, more trim", () => {
    const a = Geometry.layout(1), b = Geometry.layout(2);
    assert.ok(b.aisles.length > a.aisles.length);
    assert.ok(b.aisles[0][0].length > a.aisles[0][0].length);
    assert.ok(b.columnTop > a.columnTop);
    assert.ok(cells(b, "F").length > cells(a, "F").length);
    assert.ok(cells(b, "X").length > cells(a, "X").length);
});

test("the layout is the same without Math constants (KubeJS Rhino has no Math.SQRT2)", () => {
    const RhinoMath = Object.fromEntries(Object.getOwnPropertyNames(Math)
        .filter(k => typeof Math[k] === "function").map(k => [k, Math[k]]));
    const RhinoGeometry = new Function("Math", src + "\nreturn SpaceElevatorGeometry;")(RhinoMath);
    for (const tier of TIERS) {
        assert.deepEqual(RhinoGeometry.layout(tier).aisles, Geometry.layout(tier).aisles);
    }
});
