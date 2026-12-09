# Spec: optional resource systems for the fork

Status: revised 2026-12-07 with the owner's answers. Nothing is built yet.

| Stage | System | First tier |
|---|---|---|
| Early to mid, scaling to late | Void miner, reads the chunk's deposit | HV |
| Mid to late | Space elevator with modules | LuV |
| Endgame | Star lifter | UHV |

## 1. Ground rules

1. **Optional.** A playthrough can ignore all three systems and play exactly as today. Nothing existing is removed, made more expensive or gated: HNN, every microverse mission, bedrock fluid veins and the T2 microminer tungsten gate (`kubejs/server_scripts/microverse/microminers_gate_tungsten.js`) stay as they are.
2. **Never earlier.** No material becomes obtainable at an earlier tier than it is today. The reachability model in `fork/notes/progression/` is the judge.
3. **Never the only source.** Everything these systems make can also be had the existing way.
4. **Ores and bulk materials only.** No progression items (data items, dragon and warden drops, Heart of a Universe, monium, alien scrap, the neutron star).
5. **Simple to play.** One multiblock per system, plain inputs, choices by programmed circuit or a placed item. No minigames.
6. **All pack modes.** On in Normal, Hard and Expert, behind one flag (`doForkResources` in `kubejs/startup_scripts/_packmode.js`).
7. **Balance is tuned in play.** Rates live in one constants file per system. No targets tied to HNN or the microverse.

## 2. Visual and material requirements (all three systems)

- **Visually stunning.** The bar is GTNH's showpiece multiblocks (the Eye of Harmony's miniature solar system). Each system has an animated in-world render while running that shows what it does. Original designs, not copies of GTNH.
- **Tier materials.** Each multiblock uses custom casings, frames and glass made of materials of its own tier (table per system below). Higher tiers of the same system look visibly grander.
- **Art.** Original pixel art drawn for this fork (scripted, so it can be rebuilt), mixed with composited GT and pack textures where they help. Plain recolors are not the goal. The owner approved this on 2026-12-08: "You can draw your own, AI does decently well at pixel art. Maybe a combo of 1 and 3."
- **Performance.** Renders cull off-screen, scale down at distance and stop when the machine idles.

## 3. Void miner (HV to ZPM)

### Deposits come from the chunk

- Uses GTM's **bedrock ore veins** (GTM 7.5.3, `com.gregtechceu.gtceu.api.data.worldgen.bedrockore`). The pack has them off today (`doBedrockOres: false` in each `config-overrides/<mode>/gtceu.yaml`). Turning them on gives every chunk a deposit, saved per world.
- The deposit set per dimension is defined in KubeJS (`GTBedrockOreVeinEventJS`). Each deposit has a minimum void miner tier so rule 2 holds (for example, the tungsten deposit needs Mk II, which comes after the T2 microminer).
- **Discovery:** the GT prospector's bedrock ore mode shows each chunk's deposit. If the stock mode is unclear to players, add a clearer readout, not a new mechanic.
- Turning the config on may also register GTM's own MV to EV bedrock ore miners. They aren't part of this design: hide them (no recipe, hidden in EMI) unless the foundation work finds a reason to keep them.
- `infiniteBedrockOresFluids` also covers bedrock fluid veins, which the pack uses today. Leave it as it is. Whether deposits deplete is decided in the foundation work. The default is that the void miner doesn't deplete them.

### Machine

| Tier | Built at | Casing materials (proposal) | Parallels (start) |
|---|---|---|---|
| Mk I | HV | stainless steel, titanium | 1 |
| Mk II | EV | tungstensteel | 2 |
| Mk III | LuV | HSS-S, osmium, naquadah alloy | 4 |
| Mk IV | ZPM | trinium, naquadria, darmstadtium | 8 |

- **Inputs:** power and drilling fluid. Optional boosters raise output: a coolant fluid, and a drill head that wears out (chanced consumption). Either can be left out.
- **Output:** the chunk deposit's ores as raw ore, weighted by the deposit.
- **Look (direction, executor proposes the details):** the drill column sinks into a swirling void rift below the controller. Ore-colored motes, in the colors of the chunk's deposit materials, rise up the shaft while it runs. Each tier adds rings and scale.

## 4. Space elevator (LuV to ZPM)

- **Build:** a base station in the Overworld with a tall tether column. The tether and anchor use a **new custom material** (name and recipe chain proposed by the executor, made at LuV from LuV materials). Tier materials for the casings: osmium, europium, naquadah alloy, trinium accents.
- **Modules:** non-consumed module items in a module bus unlock recipe sets and add parallels. A programmed circuit picks the recipe.
  1. **Planetary freight.** Ore mixes from planets already reached. Each planet's mix needs a planetary sample item, crafted from that planet's stone and sand, so the dimension gates hold (Mars, Venus, Mercury at IV, Glacio at ZPM).
  2. **Space pump.** Helium-3, deuterium and noble gases from orbit.
- **Look:** the tether is rendered rising past the build height into the sky. Climber pods ride up and down it while a module runs. The base station rings light up per active module.

## 5. Star lifter (UHV to UEV)

- **Build:** only forms in Mercury orbit (`ad_astra:mercury_orbit`, to be confirmed). Casings from UHV and UEV materials (activated netherite, infinity, omnic matrix accents).
- **Run:** huge EU draw plus a containment fluid. Outputs stellar plasma, separated by a new recipe into elements.

| Depth (circuit) | Bulk fraction (centrifuge circuit 1) | Rare fraction (centrifuge circuit 2) |
|---|---|---|
| Shallow | hydrogen, helium, helium-3, deuterium, lithium, beryllium, boron | helium plasma, tritium, helium-3, deuterium |
| Middle | carbon, nitrogen, oxygen, neon, argon, magnesium, silicon, sodium, aluminium, sulfur | oxygen and nitrogen plasma, neon, argon, krypton, xenon |
| Deep | iron, nickel, cobalt, chromium, titanium, manganese, iron and nickel plasma | gold, platinum group, uranium, iridium, naquadah, a little neutronium |

Rates and the fractions above follow the owner's round 1 feedback (2026-12-08): far more output, more variety, far
quicker. Separation is cheap (ZPM, 1 s), so lifting is the running cost, and the GT plasmas stay a trickle so the
lifter never becomes a power plant. Numbers live in `star_lifter/constants.js`.

- Plasma turbines: no special guard. At UHV they don't matter for balance.
- **Look:** a miniature star in the center of the structure, with plasma streams drawn off it into containment rings. The star's color and the streams change with the depth setting. This is the showpiece of the three.

## 6. Quests

A short optional chapter per system, in all three modes (`config-overrides/<mode>/ftbquests`).

## 7. Building it

- New files only: `kubejs/startup_scripts/fork_resources/`, `kubejs/server_scripts/fork_resources/`, and, if renders need Java, a small companion Forge mod in `fork/mod/`.
- Never remove or rename a registered item, block or fluid once it has shipped (AGENTS.md). The flag turns recipes and deposits off; registrations stay.
- Existing pattern to copy: `kubejs/startup_scripts/registry/multiblock_registry.js`. GTM's render system: `com.gregtechceu.gtceu.client.renderer.machine.DynamicRender` and its `impl/` (fusion ring, fluid area, growing plant).
- Lint before committing: `cd kubejs && npx eslint`.

## 8. Checks (written before the code)

1. **Nothing changed:** every recipe in a baseline dump (flag off) exists unchanged with the flag on.
2. **Never earlier:** rerun `fork/notes/progression/tools/tiers.py` with the flag off and on (deposits modeled at their minimum miner tier). No item's first tier may drop.
3. **Never the only source:** every output of a new recipe or deposit has a producer outside `fork_resources`.
4. **No progression items:** no new recipe or deposit outputs anything on the rule 4 list.
5. **Bedrock fluids unchanged:** bedrock fluid vein definitions and depletion behave as before.

## 9. Still open

- Deposit depletion (default: none for the void miner).
- Names: the custom tether material, casings, items.
- Whether GTM's own bedrock ore miners stay hidden.
