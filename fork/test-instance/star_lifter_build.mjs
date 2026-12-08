// Server commands that build the star lifter test sites (lane E3) on a test server from run.ps1 --serve:
//   node fork/test-instance/star_lifter_build.mjs > %TEMP%\star_lifter_build.txt
//   Get-Content %TEMP%\star_lifter_build.txt | docker exec -i forkres-harness rcon-cli
// It builds from the same geometry the game checks (kubejs/startup_scripts/fork_resources/star_lifter/geometry.js):
//   site A: a Mk I in Mercury orbit, controller at 0 100 0;
//   site B: a Mk II in Mercury orbit, controller at 40 100 0;
//   site C: a Mk I in the Overworld at 0 200 -40, which must refuse to form.
// Each controller faces north (-z) and the structure runs south. In front of it: a creative energy source on the
// energy hatch, a creative tank on the input hatch, a hopper with a programmed circuit on the input bus, and a
// quantum tank on the output hatch. The creative blocks are set up with data commands from
// fork/test-instance/README.md (their settings are GUI only otherwise).
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const repo = fileURLToPath(new URL("../../", import.meta.url));
const src = readFileSync(repo + "kubejs/startup_scripts/fork_resources/star_lifter/geometry.js", "utf8");
const Geometry = new Function(src + "\nreturn StarLifterGeometry;")();

const PARTS = {
    1: { controller: "gtceu:star_lifter", casing: "kubejs:star_lifter_casing", glass: "kubejs:star_lifter_glass",
        frame: "gtceu:activated_netherite_frame", voltage: "uhv" },
    2: { controller: "gtceu:star_lifter_mk2", casing: "kubejs:star_lifter_casing_mk2", glass: "kubejs:star_lifter_glass_mk2",
        frame: "gtceu:infinity_frame", voltage: "uev" },
};
const SITES = [
    { name: "A", tier: 1, dim: "ad_astra:mercury_orbit", x: 0, y: 100, z: 0 },
    { name: "B", tier: 2, dim: "ad_astra:mercury_orbit", x: 40, y: 100, z: 0 },
    { name: "C", tier: 1, dim: "minecraft:overworld", x: 0, y: 200, z: -40 },
];

const out = [];
const cmd = (dim, c) => out.push(`execute in ${dim} run ${c}`);

for (const site of SITES) {
    const L = Geometry.layout(site.tier);
    const p = PARTS[site.tier];
    const R = L.ringRadius;
    const n = L.aisles.length;
    const H = L.aisles[0].length;
    // Local (dx across, y up, dz with +R at the front) to world: the controller (dx 0, y 0, dz R) is at the site.
    const at = (dx, y, dz) => `${site.x + dx} ${site.y + y} ${site.z + (R - dz)}`;
    out.push(`# Site ${site.name}: Mk ${site.tier} in ${site.dim}`);
    cmd(site.dim, `forceload add ${site.x - R - 4} ${site.z - 4} ${site.x + R + 4} ${site.z + 2 * R + 4}`);
    cmd(site.dim, `fill ${site.x - R - 3} ${site.y - 1} ${site.z - 4} ${site.x + R + 3} ${site.y + H + 1} ${site.z + 2 * R + 3} air`);
    // A floor to stand on in front of the controller, for the camera and the creative blocks.
    cmd(site.dim, `fill ${site.x - R - 3} ${site.y - 1} ${site.z - 4} ${site.x + R + 3} ${site.y - 1} ${site.z - 1} minecraft:smooth_stone`);

    // Hatches in the front of the base, the rest of the base is casing. The output hatch sits at the end of the
    // second row, so its quantum tank has a free cell north of it.
    const outX = Math.floor(Math.sqrt((R + 0.5) ** 2 - (R - 1) ** 2));
    const hatches = {
        "-1,0": `gtceu:${p.voltage}_energy_input_hatch_16a[facing=north]`,
        "1,0": `gtceu:${p.voltage}_input_hatch[facing=north]`,
        "-2,0": "gtceu:auto_maintenance_hatch[facing=north]",
        "2,0": `gtceu:${p.voltage}_input_bus[facing=north]`,
        [`${outX},1`]: `gtceu:${p.voltage}_output_hatch[facing=north]`,
    };
    for (let a = 0; a < n; a++) {
        const dz = a - R; // aisles run back (-R) to front (+R)
        for (let y = 0; y < H; y++) {
            const row = L.aisles[a][y];
            for (let i = 0; i < row.length; i++) {
                const dx = i - R;
                const ch = row[i];
                let block = null;
                if (ch == "@") block = `${p.controller}[facing=north]`;
                else if (ch == "C") block = (y == 0 && hatches[`${dx},${R - dz}`]) || p.casing;
                else if (ch == "R") block = p.casing;
                else if (ch == "K") block = "kubejs:omnic_matrix_coil_block";
                else if (ch == "G") block = p.glass;
                else if (ch == "F") block = p.frame;
                if (block) cmd(site.dim, `setblock ${at(dx, y, dz)} ${block}`);
            }
        }
    }
    // Feeders, one block north of each hatch.
    const front = (dx, back) => `${site.x + dx} ${site.y} ${site.z + back - 1}`;
    cmd(site.dim, `setblock ${front(-1, 0)} gtceu:creative_energy`);
    cmd(site.dim, `setblock ${front(1, 0)} gtceu:creative_tank[facing=north]`);
    cmd(site.dim, `setblock ${front(2, 0)} minecraft:hopper[facing=south]`);
    cmd(site.dim, `setblock ${front(outX, 1)} gtceu:uv_quantum_tank[facing=north]`);
}
console.log(out.join("\n"));
