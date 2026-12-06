# Progression analysis: GregTech tiers, power and milestones

Analyzed 2026-12-05 and 2026-12-06 on the fork's dev server (Normal mode, GTM 7.5.3, KubeJS 2001.6.5). Analysis only: no game files changed.

`progression.html` is the visual summary. `report.txt` is the raw output of the final model run. `tools/` holds the scripts that produced it.

## Method

A recipe dump of the live dev server feeds a reachability model (`tools/tiers.py`). For each voltage tier (ULV to MAX) it finds every item and fluid you can make when you may run recipes up to that voltage, on machines you can already build. It models:

- Two energy hatches let a multiblock run a recipe one tier above its hatches.
- EBF heat: coil temperature plus 100 K per voltage tier above MV.
- Cleanrooms, fusion start energy, microverse projector tiers and rockets for each dimension.
- Ores only once their vein's dimension is reachable (85 veins from the GTM registry).
- Items no recipe makes count as free from the start, apart from a hand-checked list of doubtful ones. A hand-seeded list of world items (logs, mob drops, stone) is also free.

"Tier X" below means "first obtainable with X power". The model checks whether a path exists, not how long it takes.

## Findings

### The pack is beatable without quest rewards

Every gate item and the creative chest are reachable from world resources alone. The only quest-only item is `trofers:large_pillar`, a cosmetic trophy. With Moni coins removed too, the pack is still beatable. Only a few early items move later (raw platinum is a coin trade, for example).

### Tier table: each tier's parts need the tier below it

| Tier | Machine hull | Energy hatch | First circuit of this tier | Motor, robot arm, assembler | Field generator |
|---|---|---|---|---|---|
| LV | ULV | LV | ULV | ULV | MV |
| MV | MV | MV | LV | MV | HV |
| HV | HV | HV | HV | HV | EV |
| EV | HV | EV | HV | HV | EV |
| IV | EV | IV | HV | EV | IV |
| LuV | IV | LuV | EV | IV | LuV |
| ZPM | LuV | ZPM | IV | LuV | ZPM |
| UV | ZPM | UV | LuV | ZPM | UV |
| UHV | UV | UHV | UV | UV | UV |
| UEV | UHV | UEV | UEV | UEV | UEV |
| MAX | UEV | UIV | UEV | none | none |

- From EV to UHV, a tier's parts need the tier below it. Circuits run about two tiers ahead (an IV circuit is first made with HV power).
- MV, HV and UEV are the hard steps: there, a tier's parts need that tier's own power.
- UIV, UXV and OpV have no content. You go from UEV straight to MAX through MAX hatches.

### Content per tier

New items (excluding material forms, tools and decor) and newly runnable GT recipes:

| | ULV | LV | MV | HV | EV | IV | LuV | ZPM | UV | UHV | UEV |
|---|---|---|---|---|---|---|---|---|---|---|---|
| New items | 2218 | 835 | 623 | 473 | 283 | 213 | 160 | 188 | 149 | 80 | 117 |
| New GT recipes | 4903 | 9082 | 3617 | 3166 | 2863 | 2646 | 1391 | 2044 | 954 | 450 | 351 |

HV and ZPM are content crunches. LuV is light, and the amount of new content keeps falling after ZPM.

### Gates

- Coils: cupronickel LV, kanthal HV, nichrome and RTM both EV, HSS-G IV, naquadah LuV, trinium ZPM, tritanium UV, omnic matrix UHV.
- Dimensions: Nether LV, End MV (cakes), Moon HV, Mars IV (the tier 2 rocket needs signalum), Venus and Mercury IV, Glacio ZPM.
- Microverse projectors: basic HV, advanced EV, elite LuV, hyperbolic UV. Microminers: T1 MV, T2 HV, T3 EV, T4 and T5 IV, T6 LuV, T7 to T9 ZPM, T10 and T11 UV, T12 UEV.
- Other machines: cleanroom, vacuum freezer, LCR, distillation tower and cracker HV; assembly line IV; research station, sterilizing cleanroom, sculk vat, discharger, omnic synthesizer and quintessence infuser ZPM; naquadah refinery and antimatter manipulator UV; prismatic crucible UHV; dimensional superassembler UIV; creative chest MAX.

### Power

- Steam, LV combustion, gas turbine and steam turbine at the start. Steel large boiler LV, solar panel MV.
- Large gas, steam and combustion engines, titanium boiler and the large lapotronic generator at HV. Extreme combustion engine, tungstensteel boiler and power substation at EV.
- Plasma large turbine and the extreme lapotronic generator at IV.
- Fusion: LuV reactor at LuV, ZPM reactor and naquadah reactor at ZPM, UV reactor, large naquadah reactor and antimatter manipulator at UV, antimatter collider at UHV, helical fusion at UEV.

### Resources

Ores unique to one dimension (other ores also come from microminers):

- Overworld: tin, galena, pentlandite, pyrochlore, malachite, azurite, almandine, pyrope and others.
- Nether: bastnasite, molybdenite, neodymium, powellite, saltpeter.
- End: cobalt, lithium, purpurite.
- Moon: anorthite, fluorite. Mars: wolframite, gallite, bismite, borax, carnotite, zincite. Venus: titanite, xenotime, cuprorhodsite. Mercury: plutonium, columbite, sperrylite. Glacio: naquadah, osmiridium, iridosmine.

Key materials: steel ULV, aluminium MV, stainless steel and titanium HV, tungsten and tungstensteel EV, iridium, naquadah and HSS-S IV, osmium, trinium, europium and naquadah alloy LuV, naquadria, tritanium, neutronium and darmstadtium ZPM, activated netherite UV, infinity UHV, monium UEV.

## Corrections made along the way

1. **Recycling "leaks" retracted.** An earlier pass claimed four recycling exploits (cleaning maintenance hatch, web hub, pyrolyse oven, assembly line unit). They do not exist in game. The recipe dump is taken inside the KubeJS recipes event, and GTM regenerates recycling recipes after that from the final crafting recipes. So the dump held GTM's default recycling outputs. In game, every output matches Monifactory's own recipe. The model now skips recycling of crafted items (`NOPARTRECYCLE=1`). Vanilla items and plain material forms still recycle.
2. **Free legacy items removed.** Legacy Thermal alloy wires and Chipped decor blocks have no producing recipe, so the model had treated them as free, which made signalum, enderium and lumium look free from the start. Fixed. Those alloys now land at EV (lumium), IV (signalum) and LuV (enderium and cryolobus), and the tier 2 rocket moves from HV to IV with signalum.

Known quirks still in the model: electrum flux shows as ULV through a nugget-ingot loop. Ore items show every stone variant as soon as one dimension has the vein.

## How to rerun

1. On the dev server, copy `tools/zz_recipe_dump.js` and `tools/zz_vein_dump.js` into `data/kubejs/server_scripts/`, run `docker compose exec -T mc rcon-cli reload`, and copy `data/kubejs/recipe_dump.json` and `vein_dump.json` into a local `dump/` folder. Then delete the scripts and dumps on the server and reload again. The recipe dump is about 50 MB.
2. Build the model: `NOPARTRECYCLE=1 python tiers.py dump/recipe_dump.json model.pkl` (a few minutes). `NOCOINS=1` removes Moni coins, `EXCLUDE=<id,id>` drops recipes by id.
3. Reports read `model.pkl` and `dump/` from the working folder:
   - `report.py`: the tier table, gates and per-tier counts.
   - `powres.py`: power items and key materials.
   - `chain.py <item>`: why an item lands at its tier.
   - `roots.py <item>`: why an item is never reached.
   - `recycled_firsts.py`: items first reached through recycling.
   - `quests.py`, `deps.py`, `qcheck.py <quests dir>`: the quest book parse and the quest reward check.
4. To read live recycling recipes, use `tools/zz_recipe_probe.js`: it reads the final recipe manager on the first server tick. Do not trust recycling outputs from the event dump.
