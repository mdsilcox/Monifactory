# Design: optional resource systems for the fork

Status: draft for discussion, 2026-12-06. Nothing is built yet.

Three new ways to get resources, one per stage of the game:

| Stage | System | First tier (proposed) |
|---|---|---|
| Early to mid, scaling to late | Void miner, fed by survey data | HV |
| Mid to late | Space elevator with modules | LuV |
| Endgame | Star lifter | UHV |

They sit next to HNN and the microverse. They don't replace either one.

## 1. Ground rules

1. **Optional.** A playthrough can ignore all three systems and play exactly as it does today. Nothing existing is removed, made more expensive or gated. HNN, every microverse mission and the T2 microminer tungsten gate (`kubejs/server_scripts/microverse/microminers_gate_tungsten.js`, added in 0.14.0) stay as they are.
2. **Never earlier.** A new system can't give a material before the existing route first gives it. Tier numbers come from the reachability model in `fork/notes/progression/`.
3. **Bigger investment, bigger reward.** Each system costs more to build than the route it shadows and pays back more once it runs: more output per hour, fewer consumables per run, or less babysitting.
4. **Never the only source.** Everything these systems make can also be had the existing way.
5. **Simple.** Each system is a GT multiblock with ordinary recipes. No world state, no random item properties and no minigames. Choices are made with programmed circuits and non-consumed key items.
6. **Ores and bulk materials only.** No progression items: no dragon or warden drops, no data items, no Heart of a Universe, no monium. Those stay with the microverse and HNN.

## 2. Void miner (HV onward)

### What it is

A tiered multiblock that pulls ore out of the void. Each target is one ore family, matching an existing microminer ore mission. It needs power and drilling fluid, nothing else per run.

### How you pick a target: survey data

- To mine a target, the controller's input bus holds a **survey data** item for it. The recipe doesn't consume it (GT's non-consumed input), so you make it once.
- Survey data comes from a new **survey mission** in the existing microverse projector. Each survey mission uses the same microminer as the ore mission it mirrors, plus fuel. The miner comes back and no ore comes out.
- This keeps every gate for free: tungsten survey data needs a T2 microminer, exactly as the tungsten ore mission does now. No per-material gate checks to write by hand.
- You run a survey once per target, so this doesn't turn into the repeated rocket loop.

### Tiers

The void miner scales by tier. A higher tier reads higher-tier survey data and runs more parallels.

| Void miner | Built at | Reads survey data up to | Parallels (start values) |
|---|---|---|---|
| Mk I | HV | T1 targets | 1 |
| Mk II | EV | T2, T3 | 2 |
| Mk III | LuV | T4, T5, T6 | 4 |
| Mk IV | ZPM | T7 to T9 ore targets | 8 |

Mk I at HV is one tier after the T1 microminer (MV), so the "never earlier" rule holds. Survey data still decides what each tier can actually mine.

### Targets

Only the ore and bulk material missions get a survey mission. From the current mission files:

- T1: diamond and apatite, iron ores (goethite, limonite, garnierite, nickel), tin and copper, silver and lead, redstone and ruby, uranium ores, salts, moon set (molybdenite, dilithium, fluorite), aluminium ores.
- T2: tungsten (scheelite, wolframite), radium and lithium salts, noble gases, quartzes, manganese, cobalt, lapis set, oilsands.
- T3: zinc set, gems, topaz, glowstone and gold, rare earths, Nether set, lithium set.
- T4 to T6: platinum group, metal blocks, gem blocks, caesium, antimony, thorium, uranium and neptunium, naquadah set, molybdenum, iron and chromium, radium and borax, plutonium, Nether set, rare earths.
- T9: darmstadtite, dulysite, plutonium.

Excluded: dragon, warden and sculk missions, data items, quantum star and gravi star, neutronium, Heart of a Universe, alien scrap, the neutron star, monium, and the Hard and Expert half-tier mob drop missions (HNN territory).

### Balance targets (to be tuned)

- Output: about 1.5x to 2x the ore per hour of one projector running the matching mission, at a similar EU/t.
- Consumables: drilling fluid only. No rocket fuel, drilling kit, drill head or microminer repairs.
- Build cost: high for its tier (several of the tier's field generators and sensors and a large frame), so it pays back after a few hours of play compared with running missions.

## 3. Space elevator (LuV onward)

### What it is

A large multiblock in the Overworld with a tall tether column, a milestone build. It doesn't make anything by itself. It runs **modules**: non-consumed module items in a module bus that unlock recipe sets and add parallels. A programmed circuit picks the recipe.

The tether needs a strong late-game material. Candidates: tritanium, or a new carbon nanotube cable made at LuV. To be chosen.

### Modules

1. **Planetary freight.** Bulk ore mixes from planets you have already reached. Each planet's mix needs a **planetary survey** item, crafted from that planet's own stone and sand, so you have to visit first. That keeps the dimension gates: Mars, Venus and Mercury at IV, Glacio at ZPM. Mixes follow the planet's unique ores from the progression notes (for example, Glacio gives naquadah, osmiridium and iridosmine).
2. **Space pump.** Gases from orbit: helium-3, deuterium and noble gases, and later planet atmospheres. This is the space pumping idea, and it lives here instead of in a separate gas system.
3. **Orbital fabrication** (later, optional). Microgravity recipes, such as cheaper crystal or wafer growth. A convenience, not a resource source. Only if the first two land well.

### Balance targets

- The freight module beats a manual planet outpost on effort, not on raw rate: steady mixed output without flying there to mine.
- The elevator costs far more than any rocket, and modules cost extra on top.

## 4. Star lifter (UHV onward)

### What it is

An endgame multiblock that only forms in Mercury orbit, the closest orbit to the sun. It pulls matter off the star as **stellar plasma**, a fluid that your factory separates in a new separation recipe (or an existing centrifuge or distillation chain). It needs a huge EU draw and a containment fluid.

### Depth settings (programmed circuit)

| Depth | Main products |
|---|---|
| Shallow | hydrogen, helium, helium-3 |
| Middle | carbon, nitrogen, oxygen, neon, magnesium, silicon |
| Deep | iron and nickel, plus heavy elements: platinum group, gold, uranium, a little neutronium |

Deep runs cost much more power and containment fluid.

### Why it isn't the Eye of Harmony

It makes bulk plasma that the factory has to process, not every element directly, and the depth setting forces a choice.

### Risks

- Shallow plasma may feed plasma turbines for net power. Either price the run so it can't break even on power, or make the output a mixed plasma that can't go into a turbine without separation first.
- Neutronium from deep runs: the microverse gives it at ZPM (T8 and T9), so UHV is fine under rule 2. Keep the amount small so the microverse stays relevant.

## 5. Building it

- **Where the code lives:** new files only, under `kubejs/startup_scripts/fork_resources/` (multiblocks, items, recipe types) and `kubejs/server_scripts/fork_resources/` (recipes). This keeps upstream merges clean.
- **Switching it off:** a flag such as `doForkResources` in `kubejs/startup_scripts/_packmode.js`, next to `doHNN`, that the server scripts check before adding recipes. The items and blocks always stay registered: removing a registered item deletes it from saved worlds (see AGENTS.md), so once the feature has shipped, deleting the folders is not a safe way to turn it off.
- **Pattern to copy:** the pack's own custom multiblocks in `kubejs/startup_scripts/registry/multiblock_registry.js`, and the mission helper in `kubejs/server_scripts/microverse/mission_utils.js` for survey missions.
- **GTM features this relies on:** custom recipe types, non-consumed inputs, programmed circuits, parallels and a dimension condition for the star lifter. To confirm against GTM 7.5.3's KubeJS API before any code is written.
- **Textures:** new blocks need art. Per the owner's rule, shipped art comes from humans (asset packs or commissions). Placeholders are fine while testing.
- **Order:** void miner first, since it gives the most and is the simplest. Then the elevator, then the star lifter.

## 6. Checks (written before the code)

Rules, not designs, so retuning numbers doesn't break them:

1. **Nothing removed or changed:** every recipe ID in a baseline dump without `fork_resources` exists in the dump with it, with the same inputs and outputs.
2. **Never earlier:** rerun `fork/notes/progression/tools/tiers.py` with and without `fork_resources`. No item's first tier may come earlier with the feature on.
3. **Never the only source:** every output of a new recipe type has at least one producing recipe outside `fork_resources`.
4. **No progression items:** no new recipe outputs anything on an exclude list (data items, dragon and warden drops, Heart of a Universe, monium, alien scrap and others in section 2).
5. **Pays back:** for each void miner target, ore per hour at max parallels is at least 1.5x the matching mission's. A script over the dump can compute it.

## 7. Open questions

1. Upkeep for the void miner: drilling fluid only (recommended), or drill heads that wear out too?
2. Survey data from microverse survey missions (recommended, keeps gates for free), or from a GT research recipe that needs no microverse at all?
3. Pack modes: on in all modes, or Normal only? Hard and Expert turn off HNN (`doHNN`), so these systems would matter more there.
4. Tether material for the elevator.
5. Should the star lifter's shallow mode be allowed to feed plasma turbines?
6. Quests: a short optional chapter per system, or none?
