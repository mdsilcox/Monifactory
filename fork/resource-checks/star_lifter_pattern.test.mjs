// Star lifter (lane E3) structure rules, checked without booting the game:
//   node --test fork/resource-checks/star_lifter_pattern.test.mjs
// It evaluates the startup script that builds the multiblock pattern (pure JS, no KubeJS calls) and checks the
// rules a FactoryBlockPattern needs and the rules the design promises, not one exact layout.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const repo = fileURLToPath(new URL("../../", import.meta.url));
const src = readFileSync(repo + "kubejs/startup_scripts/fork_resources/star_lifter/geometry.js", "utf8");
const Geometry = new Function(src + "\nreturn StarLifterGeometry;")();
const TIERS = [1, 2];

function cells(layout, ch) {
    const out = [];
    layout.aisles.forEach((aisle, a) => aisle.forEach((row, y) => [...row].forEach((c, x) => {
        if (c === ch) out.push({ a, y, x });
    })));
    return out;
}

for (const tier of TIERS) {
    const L = Geometry.layout(tier);

    test(`Mk ${tier}: every aisle has the same rows and every row the same width`, () => {
        assert.ok(L.aisles.length >= 9);
        for (const aisle of L.aisles) {
            assert.equal(aisle.length, L.aisles[0].length);
            for (const row of aisle) assert.equal(row.length, L.aisles[0][0].length);
        }
    });

    test(`Mk ${tier}: one controller, in the front (last) aisle, bottom row, centered`, () => {
        const c = cells(L, "@");
        assert.equal(c.length, 1);
        assert.equal(c[0].a, L.aisles.length - 1, "aisles run back to front, so the controller's aisle is last");
        assert.equal(c[0].y, 0, "the first string of an aisle is the bottom row");
        assert.equal(c[0].x, (L.aisles[0][0].length - 1) / 2);
    });

    test(`Mk ${tier}: only known symbols`, () => {
        for (const aisle of L.aisles) for (const row of aisle) {
            assert.match(row, /^[@CRKGF #]+$/);
        }
    });

    test(`Mk ${tier}: mirror symmetric left to right, so the pattern's character direction can't matter`, () => {
        for (const aisle of L.aisles) for (const row of aisle) {
            assert.equal(row, [...row].reverse().join(""));
        }
    });

    test(`Mk ${tier}: a hollow of air around the star, with the anchor at its center`, () => {
        const { x, y, z } = L.center;
        const w = L.aisles[0][0].length;
        // The render anchor is given from the controller: across, up, back into the structure.
        assert.equal(L.anchor.x, 0);
        assert.equal(L.anchor.y, y);
        assert.equal(L.anchor.z, (L.aisles.length - 1) - z);
        for (let dz = -2; dz <= 2; dz++) for (let dy = -2; dy <= 2; dy++) for (let dx = -2; dx <= 2; dx++) {
            assert.equal(L.aisles[z + dz][y + dy][x + dx], " ", `air at ${dx},${dy},${dz}`);
        }
        assert.equal(w % 2, 1);
    });

    test(`Mk ${tier}: has every part the tier needs (casing, ring casing, coil nodes, glass, frames)`, () => {
        assert.ok(cells(L, "C").length >= 40, "base casing");
        assert.ok(cells(L, "R").length >= 12, "ring casing");
        assert.ok(cells(L, "G").length >= 20, "glass");
        assert.ok(cells(L, "F").length >= 4, "frames");
        assert.equal(cells(L, "K").length, L.nodes.length, "one coil block per stream node");
    });

    test(`Mk ${tier}: each stream node is a coil block at the ring radius`, () => {
        for (const n of L.nodes) {
            const r = Math.hypot(n.dx, n.dy, n.dz);
            assert.ok(Math.abs(r - L.ringRadius) < 0.75, `node ${JSON.stringify(n)} at ${r}`);
            const a = L.center.z + n.dz, y = L.center.y + n.dy, x = L.center.x + n.dx;
            assert.equal(L.aisles[a][y][x], "K");
        }
    });
}

test("Mk 2 is visibly grander than Mk 1: wider, taller, more rings, nodes and glass", () => {
    const a = Geometry.layout(1), b = Geometry.layout(2);
    assert.ok(b.aisles.length > a.aisles.length);
    assert.ok(b.aisles[0].length > a.aisles[0].length);
    assert.ok(b.nodes.length > a.nodes.length);
    assert.ok(cells(b, "G").length > cells(a, "G").length);
});

test("the layout is the same without Math constants (KubeJS Rhino has no Math.SQRT2)", () => {
    const RhinoMath = Object.fromEntries(Object.getOwnPropertyNames(Math)
        .filter(k => typeof Math[k] === "function").map(k => [k, Math[k]]));
    const RhinoGeometry = new Function("Math", src + "\nreturn StarLifterGeometry;")(RhinoMath);
    for (const tier of TIERS) {
        assert.deepEqual(RhinoGeometry.layout(tier).aisles, Geometry.layout(tier).aisles);
    }
    for (const n of RhinoGeometry.layout(2).nodes) {
        assert.ok([n.dx, n.dy, n.dz].every(Number.isInteger), `node ${JSON.stringify(n)} has whole coordinates`);
    }
});
