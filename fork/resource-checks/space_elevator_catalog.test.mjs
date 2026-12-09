// Space elevator catalog rules (owner feedback round 1: more output, a wider catalog, a concise hover card),
// checked without booting the game:
//   node --test fork/resource-checks/space_elevator_catalog.test.mjs
// It evaluates the rates script (pure JS apart from the global it sets) and reads the pack's own ore and fluid vein
// scripts, the item registrations and the lang file. It checks rules, not the tuned numbers.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const repo = fileURLToPath(new URL("../../", import.meta.url));
const read = path => readFileSync(repo + path, "utf8");
const g = {};
new Function("global", read("kubejs/server_scripts/fork_resources/space_elevator/constants.js"))(g);
const rates = g.forkresElevatorRates;
const routes = rates.freight.routes;
const siphons = rates.siphon.sets;
const pumps = rates.pump.sets;

/** GTMaterials.FooBar -> foo_bar; GTMaterials.get("foo") -> foo. */
const snake = name => name.replace(/([a-z0-9])([A-Z])/g, "$1_$2").toLowerCase();

/** Materials in each planet's ore veins, from server_scripts/worldgen/oreVeins.js. */
function veinMaterials() {
    const src = read("kubejs/server_scripts/worldgen/oreVeins.js");
    const out = {};
    for (const part of src.split(/event\.add\("/).slice(1)) {
        const planet = part.slice(0, part.indexOf("/"));
        // A material picked by a mode flag (`flag ? A : B`) is not in that vein in every pack mode: skip it.
        const everyMode = part.split("\n").filter(line => !/\?[^:]*GTMaterials[^:]*:/.test(line)).join("\n");
        const mats = [...everyMode.matchAll(/GTMaterials\.(?:get\("([a-z_]+)"\)|([A-Za-z0-9]+))/g)]
            .map(m => m[1] || snake(m[2]));
        out[planet] = new Set([...(out[planet] || []), ...mats]);
    }
    return out;
}

/** Fluids in each planet's bedrock fluid veins, from server_scripts/worldgen/fluidVeins.js. */
function fluidVeins() {
    const src = read("kubejs/server_scripts/worldgen/fluidVeins.js");
    const out = {};
    for (const part of src.split(/event\.add\(/).slice(1)) {
        const dim = part.match(/dimensions?\(\s*"ad_astra:([a-z_]+)"/);
        const fluid = part.match(/Fluid\.of\("([a-z_]+:[a-z_0-9]+)"/);
        if (dim && fluid) (out[dim[1]] = out[dim[1]] || new Set()).add(fluid[1]);
    }
    return out;
}

test("every freight ore comes from that planet's own ore veins", () => {
    const veins = veinMaterials();
    for (const r of routes) {
        assert.ok(veins[r.planet], `no ore veins found for ${r.planet}`);
        for (const [, ore] of r.ores) assert.ok(veins[r.planet].has(ore), `${ore} is not in a ${r.planet} vein`);
    }
});

test("every siphon fluid comes from that planet's own fluid veins", () => {
    const veins = fluidVeins();
    for (const s of siphons) {
        assert.ok(veins[s.planet], `no fluid veins found for ${s.planet}`);
        for (const [fluid] of s.fluids) assert.ok(veins[s.planet].has(fluid), `${fluid} is not in a ${s.planet} vein`);
    }
});

test("every recipe fits the recipe type's slots (machines.js setMaxIOSize)", () => {
    const m = read("kubejs/startup_scripts/fork_resources/space_elevator/machines.js")
        .match(/setMaxIOSize\((\d+),\s*(\d+),\s*(\d+),\s*(\d+)\)/);
    assert.ok(m, "setMaxIOSize not found");
    const [, , itemOut, , fluidOut] = m.map(Number);
    for (const r of routes) assert.ok(r.ores.length <= itemOut, `${r.planet}: ${r.ores.length} ores`);
    for (const s of [...pumps, ...siphons]) assert.ok(s.fluids.length <= fluidOut, `${s.name || s.planet} fluids`);
});

test("the catalog is wide: at least 10 ores per route and five planets, plus each freight planet's fluids", () => {
    for (const r of routes) assert.ok(r.ores.length >= 10, `${r.planet}: ${r.ores.length} ores`);
    assert.ok(routes.length >= 5);
    const fluidPlanets = new Set(siphons.map(s => s.planet));
    for (const r of routes) {
        // The Moon's only fluid veins are helium-3 and deuterium, which the orbit pump covers.
        if (r.planet !== "moon") assert.ok(fluidPlanets.has(r.planet), `no siphon for ${r.planet}`);
    }
});

test("circuits are unique, and the first four freight routes keep their circuits so running setups keep working", () => {
    const all = [...routes, ...pumps, ...siphons].map(x => x.circuit);
    assert.equal(new Set(all).size, all.length);
    const kept = { mars: 1, venus: 2, mercury: 3, glacio: 4 };
    for (const [planet, circuit] of Object.entries(kept)) {
        assert.equal(routes.find(r => r.planet === planet).circuit, circuit, planet);
    }
    for (const c of all) assert.ok(c >= 0 && c <= 32, `circuit ${c}`);
});

test("Glacio stays a Mk II (ZPM) route, so nothing comes earlier than flying there", () => {
    for (const x of [...routes, ...siphons].filter(x => x.planet === "glacio")) {
        assert.equal(x.tier, 2);
        assert.equal(x.voltage, "zpm");
    }
});

test("every planet a route needs has a survey sample: registered, textured and craftable", () => {
    const items = read("kubejs/startup_scripts/fork_resources/space_elevator/blocks_items.js");
    const recipes = read("kubejs/server_scripts/fork_resources/space_elevator/recipes.js");
    for (const planet of new Set([...routes, ...siphons].map(x => x.planet))) {
        assert.match(items, new RegExp(`\\["${planet}",`), `no ${planet} sample registered`);
        assert.match(recipes, new RegExp(`\\["${planet}", "ad_astra:`), `no ${planet} sample recipe`);
        readFileSync(repo + `kubejs/assets/kubejs/textures/item/space_elevator/sample_${planet}.png`);
    }
});

test("the controller hover card is concise and quotes the current numbers", () => {
    const lang = JSON.parse(read("kubejs/assets/forkres_space_elevator/lang/en_us.json"));
    const lines = Object.keys(lang).filter(k => k.startsWith("forkres.space_elevator.tooltip.controller."));
    assert.ok(lines.length >= 2 && lines.length <= 4, `${lines.length} lines`);
    for (const k of lines) assert.ok(lang[k].length <= 64, `${k} is ${lang[k].length} characters`);
    const text = lines.map(k => lang[k]).join("\n");
    assert.match(text, new RegExp(`\\b${rates.parallelsPerModule} parallels per module`));
    assert.match(text, new RegExp(`\\b${rates.maxParallels[1]}\\b.*Mk I\\b`));
    assert.match(text, new RegExp(`\\b${rates.maxParallels[2]}\\b.*Mk II\\b`));
    assert.ok(!/—/.test(text), "no em dashes");
});
