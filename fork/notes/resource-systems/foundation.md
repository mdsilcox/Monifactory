# Foundation (E0): answers and frozen interfaces

Status: 2026-12-07, branch `fork-res/e0-foundation`. Versions: Minecraft 1.20.1, Forge 47.4.28, GTM 7.5.3,
KubeJS 2001.6.5, LDLib 1.0.40.b, Ad Astra 1.15.21.

Evidence comes from the GTM 7.5.3 jar (`javap -p -c`) and its source at tag `v7.5.3-1.20.1`. Paths below are under
`src/main/java/com/gregtechceu/gtceu/` with line numbers at that tag. The long research notes, with more detail and
code sketches, are in the coordinator's shared notes folder: `e0-research-bedrock-ores.md` and
`e0-research-recipe-features.md`.

## 1. Renders need Java: the companion mod `fork/mod/` (forkres)

**Answer: Java.** A KubeJS multiblock can attach a GTM dynamic render, but the render itself has to be a Java class.

- GTM 7.5.3 machine renders are `client.renderer.machine.DynamicRender<T, S>`, an abstract class with a `Codec`
  (`getType()` returns a `DynamicRenderType`, which wraps the codec). Each type is registered by id with
  `DynamicRenderManager.register(ResourceLocation, DynamicRenderType)`; GTM's own (`impl/` fusion ring, fluid area,
  growing plant) register in `ClientProxy`. Rhino cannot subclass an abstract Java class, and the codec has to exist
  before models load, so a script cannot define one.
- What KubeJS *can* do is attach a registered render to a machine model. The pack already does this for MoniLabs'
  helical fusion reactor (`kubejs/startup_scripts/registry/multiblock_registry.js`, the `addDynamicRenderer` call):
  `.model(GTMachineModels.createWorkableCasingMachineModel(tex, overlay)["andThen(java.util.function.Consumer)"](b => b.addDynamicRenderer(() => Factory.make(...))))`.
  The supplier is only called on the client, when the model is built.
- So each system's render is a small Java class in the companion mod, and the KubeJS multiblock attaches it with a
  static factory. Everything else (blocks, machines, recipes, deposits) stays in KubeJS.

### The mod

- `fork/mod/`: Forge 1.20.1 mod `forkres` (Monifactory Fork Resources), ModDevGradle legacyforge 2.0.91 like
  MoniLabs, Java 17, compiles against GTM 7.5.3 (slim), LDLib 1.0.40.b and Registrate. `mods.toml` depends on
  `gtceu >= 7.5.3`, ordered after it.
- Build: `.\fork\mod\build.ps1` builds in Docker (`gradle:8.10.2-jdk21`; ModDevGradle needs Java 21 to run and
  fetches a 17 toolchain to compile). Output `fork/mod/build/libs/forkres-<version>.jar`. The first build sets up
  Minecraft and takes about 15 minutes; the Gradle cache lives in the Docker volume `forkres-gradle`, so later
  builds take about a minute. `-Install <game dir>` copies the jar into `<game dir>\mods`, replacing an older one.
- The mod is client-only in effect: on a dedicated server the constructor registers nothing, but the jar must be on
  both sides because the KubeJS startup scripts load the factory classes (`Java.loadClass`) on both. The factories
  take plain numbers and build nothing on the server, so the classes load safely there.

### How the jar reaches the client and the dev server

- **Owner's client.** `fork\mod\build.ps1 -Install "$env:APPDATA\PolyMC\instances\monifactory-fork\minecraft"`.
  The import zip (`fork/make-import-zip.ps1`) is a CurseForge manifest and carries no jars, so after re-importing
  the pack run the same command against the new instance. A merge that ships the first resource system must say
  so in its notes.
- **Dev server.** `fork\dev-server\push.ps1 --mods` sends the instance's non-client jars to the server, so once the
  jar is installed in `monifactory-fork` it travels with the next `--mods` push.
- **Test instance and harness.** `fork/test-instance/new-instance.ps1` and `fork/resource-checks/run.sh` take the jar
  straight from `fork/mod/build/libs`.

## 2. Bedrock ore veins

### What `doBedrockOres` turns on

Less than its config comment says ("also enables bedrock ore generation"). Every reader of the field (byte grep of
the jar for `doBedrockOres`):

| Class | Effect |
| --- | --- |
| `common/data/GTItems.java:2150,2158` | adds `ProspectorMode.BEDROCK_ORE` to `prospector.hv` and `prospector.luv` |
| `integration/emi/GTEMIPlugin.java:51,74,84` (and the JEI, REI plugins) | the bedrock ore category |

It does **not** gate vein generation, the saved data, the loader, the KubeJS event or the miners. It needs a restart
(read once at item registration). E0 sets it to `true` in all three `config-overrides/<mode>/gtceu.yaml`, which is
what gives players the prospector readout (section 3).

GTM's own `gtceu:{mv,hv,ev}_bedrock_ore_miner` are registered unconditionally
(`common/data/machines/GTMultiMachines.java:1077-1111`) and have no recipe. E0 hides them in EMI
(`kubejs/client_scripts/fork_resources/bedrock_ore_miners.js`) and removes any recipe that outputs them
(`kubejs/server_scripts/fork_resources/_fork_resources.js`), so they stay unobtainable even if a later GTM adds one.
Nothing found argues for keeping them: they only read the vein the void miner also reads.

### Layout per chunk

`api/data/worldgen/bedrockore/BedrockOreVeinSavedData.java`, saved per dimension as `gtceu_bedrock_ore`:

- GTM 7.5.3 ships **no** vein definitions. Until E1 adds some, every chunk reads "no vein".
- Veins are generated lazily on first query (`getOreVeinWorldEntry`, lines 86-128), never at chunk generation.
- Only chunks whose coordinates are both multiples of `bedrockOreDistance` (pack: 16) are vein centers (lines 89-94).
  A center picks a definition by weight among those whose `dimensions` match (biome weight modifiers apply) and
  fills a `size x size` square of chunks around itself (`createVein`, lines 130-157). Every other chunk is empty.
  With distance 16, a size 3 vein covers 9 of every 256 chunks; **E1 must pick sizes (up to 15) or a smaller
  distance so deposits are findable.** `bedrockOreDistance` is used only by ore veins, not fluid veins.
- Each chunk of a vein has its own entry: yield `clamp((yield.sample + yield.min) / d, min, max)` with
  `d = max(1, |dx| + |dz|)^2`, and `operationsRemaining` starting at 100000.
- Quirk: a non-center chunk queried before its center is cached empty, and fills in only when the center is first
  queried. A reader should query the nearest grid center first.

### Can a custom multiblock read a chunk's vein? Yes

From a server-side KubeJS hook (a recipe modifier, where `machine.getLevel()` is the `ServerLevel`):

```js
const data = BedrockOreVeinSavedData.getOrCreate(level);   // Java.loadClass(...bedrockore.BedrockOreVeinSavedData)
data.getOreVeinWorldEntry(centerX, centerZ);              // the quirk above
const entry = data.getOreVeinWorldEntry(chunkX, chunkZ);
entry.getDefinition();       // BedrockOreDefinition or null; materials() -> WeightedMaterial(material(), weight())
entry.getOreYield(); entry.getOperationsRemaining();
GTRegistries.BEDROCK_ORE_DEFINITIONS.getKey(def);        // the vein id (Java.loadClass(...api.registry.GTRegistries))
```

Signatures confirmed by `javap -p`. The full sketch is in `e0-research-bedrock-ores.md`, Q3.

### Can it skip depletion without touching `infiniteBedrockOresFluids`? Yes

None of the getters change `operationsRemaining`. Depletion happens only through `depleteVein(...)`,
`OreVeinWorldEntry.decreaseOperations(...)` or `setOperationsRemaining(...)`, and GTM's miner is the only caller
(`common/machine/trait/BedrockOreMinerLogic.java:165-174`). `infiniteBedrockOresFluids` is read only inside
`decreaseOperations` of `OreVeinWorldEntry` (lines 36-39) and `FluidVeinWorldEntry` (lines 57-60), so a void miner
that never calls them never depletes, and the flag (which also governs the pack's bedrock fluid veins) stays
untouched. **Decision: the void miner does not deplete deposits** (the spec's default).

### Defining deposits

Server script, reloaded on `/reload` (`data/loader/BedrockOreLoader.java`):
`GTCEuServerEvents.bedrockOreVeins(event => event.add(id, vein => vein.weight(w).size(s).yield(min, max).material(GTMaterials.X, w).dimensions("minecraft:overworld")))`.
Always set `dimensions(...)`: a null filter throws when GTM syncs definitions to clients. Weight changes need a world
reload (the per-biome weight cache is never cleared).

## 3. The stock prospector in bedrock ore mode

With `doBedrockOres: true`, `gtceu:prospector.hv` (radius 3 chunks) and `gtceu:prospector.luv` (radius 5) gain a
bedrock ore mode (shift right click cycles modes, `common/item/ProspectorScannerBehavior.java:77-83`). It shows a
chunk map (`ProspectingMapWidget`), one cell per chunk, with the raw ore icon of each material in the chunk's vein
(fallback crushed, gem, ore, dust) in the material's color. Hovering a cell lists, per material,
`<material> (<weight chance>%) --- <yield> (<left>%)` (`api/gui/misc/ProspectorMode.java:286-367`). Scanning also
triggers the lazy generation, so it fixes the center quirk for the chunks it covers. There is no JourneyMap layer
for bedrock ores. That readout is clear enough to find a deposit; E1 should still show the deposit (name, ores,
yield) in the void miner's own GUI text, so a player learns why it idles.

## 4. GTM KubeJS recipe features

All present in GTM 7.5.3 KubeJS (`integration/kjs/recipe/GTRecipeSchema.java`):

| Feature | Syntax | Notes |
| --- | --- | --- |
| Non-consumed input | `.notConsumable("kubejs:x")`, `.notConsumableFluid("gtceu:y 100")` (lines 446-481) | chance 0; never multiplied by parallels; needs to sit in the same bus group as the other inputs |
| Chanced input | `.chancedInput("kubejs:x", 500, 0)`, `.chancedFluidInput(...)` (lines 483-518) | chance out of 10000, plus boost per overclock; one roll covers all parallel runs, but the parallel limit counts the full stack |
| Parallels | `.recipeModifiers([...])` on the machine with a JS arrow returning `ModifierFunction.builder().modifyAllContents(ContentModifier.multiplier(p)).eutMultiplier(p).parallels(p).build()` | pack precedent `startup_scripts/discharger_modifier.js:16-28`; put it before the overclock modifier; always call `.parallels(p)`; `accurateParallel` does not exist in 7.5.3 |
| Dimension | `.dimension("ad_astra:mercury_orbit")` (lines 972-977), `DimensionCondition` | EMI shows a dimension marker; the pack has none for orbits, so E3 adds one |

Gating by machine tier (Mk I to IV) or casing tier: put the tier in recipe data with `.addDataNumber("forkres_min_tier", n)`
and cancel in the machine's recipe modifier with `ModifierFunction.cancel(Text.of(...))` when the formed tier is
lower. KubeJS cannot add new recipe condition types. To make a structure form only in one dimension, use a
`Predicates.custom` controller predicate that checks `state.getWorld().dimension()`; there is no structure formed
hook in KubeJS.

**Mercury orbit id: `ad_astra:mercury_orbit`**, confirmed from `data/ad_astra/dimension/mercury_orbit.json` in
`ad_astra-forge-1.20.1-1.15.21.jar` (and `planets/mercury.json` names it as Mercury's orbit). The pack's
`server_scripts/mods/Ad_Astra.js:434-438` already makes a Mercury space station craftable. The progression model
(`fork/notes/progression/tools/tiers.py`, `DIM_ROCKET`) gates `ad_astra:mercury_orbit` behind the tier 3 rocket,
as for Mercury itself (one planet entry, `"tier": 3`), so check 2 models an E3 recipe with that dimension
correctly.

## 5. Frozen interfaces for E1 to E3

Change these only through the coordinator.

### Flag and pack modes

- `global.doForkResources` in `kubejs/startup_scripts/_packmode.js`, on in all modes. The exact line
  `global.doForkResources = true;` is what the harness flips; keep it as it is. Server and client scripts have the
  const `doForkResources`; the server also sets the gamestage `doForkResources` / `dontForkResources` for quests.
- The flag gates recipes, deposits and quests. **Registrations never depend on it** (blocks, items, machines,
  fluids, materials, dimension markers): they would vanish from saved worlds.

### Files and ids

- Each system lives in its own folder: `kubejs/{startup,server,client}_scripts/fork_resources/{void_miner,space_elevator,star_lifter}/`
  (E1, E2, E3), plus its Java renders in `fork/mod/src/main/java/dev/monifork/forkres/client/render/{voidminer,elevator,starlifter}/`.
  Shared files (`_fork_resources.js`, the render base classes) belong to E0.
- Recipe ids: write `kubejs:fork_resources/<system>/<name>`. GTM inserts the recipe type into the id, so the
  recipe ends up as `kubejs:<recipe type>/fork_resources/<system>/<name>` (the sample's is
  `kubejs:forkres_test_rig/fork_resources/sample/metals`); search dumps and EMI for that form. Block and item ids:
  plain `kubejs:<name>`; machines `gtceu:<name>` (GTM's namespace for KubeJS machines), named with
  `.langValue("...")` on the machine builder (it feeds KubeJS's generated lang, so no shared lang file is touched).
- Every id a system adds that is output by its recipes or deposits must match a line in
  `fork/resource-checks/fork_ids.txt` (a regular expression); append one per system (for example
  `^kubejs:void_`). Check 3 uses it to tell new ids from existing ones.

### Casings (`kubejs/startup_scripts/fork_resources/_fork_resources.js`)

- `ForkRes.tierCasing(event, id, material, style, displayName)` registers `kubejs:<id>` from a baked texture; call it
  inside `StartupEvents.registry("block", ...)`. Styles: `plated` (GT stable titanium casing), `robust` (robust
  tungstensteel), `sturdy` (sturdy HSS-E), `glass` (laminated glass, translucent). It cannot check the material
  itself, because blocks register before GT materials exist; harness check "casing materials exist" fails a
  casing whose `casings.json` material is not a GT material.
- `ForkRes.casingTexture(id)` gives the texture id for the controller model.
- Before registering, add `{"id", "style", "material", "rgb"}` to `fork/tools/casings.json`, draw the casing in
  `casing_designs()` of `fork/tools/draw_textures.py` (an interior that tiles plus a frame; the shading ramp comes
  from `rgb`) and run `uv run --with pillow python fork\tools\draw_textures.py <ad_astra jar> . --preview <png>`.
  It writes the texture, its connected texture and the `.mcmeta` (LDLib connection) to
  `kubejs/assets/kubejs/textures/block/forkres/casing/`; the preview shows each casing alone and as a connected
  wall. Use the material's own GT color (`material.getMaterialRGB()`) unless there is a reason not to; the harness
  notes any drift. Commit the PNGs. The style now only picks glass or metal; the E0 test casings keep their old
  recolors.
- Frames: use GT's own `Predicates.frames(GTMaterials.X)` of the tier material; no new frame blocks.
- `ForkRes.dev` (`global.forkResDev`) is true only with `kubejs/config/forkres_dev.json` (gitignored). Test pieces
  register only then.

### Deposits (`kubejs/server_scripts/fork_resources/_fork_resources.js`)

- `ForkResServer.depositMinTier[veinId] = { minTier: "hv", controller: "gtceu:<machine id>", outputs: [optional item ids] }`
  for every bedrock ore vein E1 defines. `minTier` is the lowercase GT voltage **name** (`"ulv"`, `"lv"`, `"mv"`,
  `"hv"`, `"ev"`, `"iv"`, ...), not a number. The harness reads it to model each deposit at its minimum tier
  (check 2), and fails a deposit without it or with any other form.
- Deposits are gated by `doForkResources` like recipes: check 1b fails any deposit that exists with the flag off.
- Deposit outputs are computed by the harness as GTM's miner would (raw ore by the config's
  `bedrockOreDropTagPrefix`); list `outputs` only if the void miner makes something else.

### Renders (Java, `dev.monifork.forkres.client.render`)

- `ForkRender<S>` (extends GTM's `DynamicRender<IMachineFeature, S>`): subclass it, give a codec and a
  `DynamicRenderType`, and implement `anchor()` (render origin in local space), `reach()` (bounding box half
  size), `fallbackColors()` and `draw(RenderContext)`. The base handles: form and work checks, a fade in and out
  (`fadeTicks`, 30) so the idle state is never a hard cut, frustum culling via the bounding box, view distance
  (160 blocks by default), three levels of detail (`lodNear` 32, `lodMid` 80 blocks), and the machine's facing,
  upward facing and flip (local space: +Y machine up, +Z back into the structure, +X right when facing the front).
- `RenderContext`: pose, buffers, time, fade, lod, camera distance, recipe progress, the running recipe, its
  colors, camera billboard vectors, the raw `gameTime` (long) and `partialTick`; `ctx.byLod(near, mid, far)`
  picks a detail level.
- Animate with `ctx.phase(periodTicks)`: where this frame is in a loop of that many ticks, 0 up to (not
  including) 1, for example `rotateY(ctx.phase(200) * Mth.TWO_PI)` (one turn per 10 s) or
  `Mth.sin(ctx.phase(40) * Mth.TWO_PI)` (a 2 s pulse). It reduces the game time with integer math before the
  partial tick is added, so it is exact in a world of any age and loops with no jump. Why: past about 8M ticks
  (under 5 real days of world time) `gameTime + partialTick` as a float drops the partial tick, so motion moved
  only once per tick, and past 2^24 ticks only every other tick. `Mth.sin` fails much sooner: its table lookup
  casts `value * 10430` to int, which saturates once the argument passes about 205,900, so the sample's
  `Mth.sin(time * 0.15f)` pulse stopped dead after about 1.4M ticks (19 hours). Keep `Mth.sin` arguments small;
  `phase * Mth.TWO_PI` always is.
  `ctx.time()` is kept for code that uses it: it is now the game time wrapped every 72000 ticks (one real hour)
  plus the partial tick, identical to before in a new world. Motion whose period divides 72000 stays seamless;
  anything else jumps once an hour, so new code uses `phase`. The math is `RenderTime` (plain Java), and
  `fork/mod/src/test/.../RenderTimeTest` proves it at gameTime 2e9: the old float time is frozen there, while
  `phase` and `time` still rise at partial ticks 0, 0.25, 0.5 and 0.75 and loop seamlessly. `.\fork\mod\build.ps1` runs the tests.
- `RenderKit`: glow sprites, rings, beams, spheres, color mixing; `ForkRenderTypes.GLOW` (additive) and `TINT`.
- `RecipeColors.of(recipe, fallback)`: colors of what the running recipe makes, from its output materials, or
  from recipe data `forkres_colors` when set: `.addData("forkres_colors", [0xFF00FF, 0x00FFFF])` (any list of
  numbers: int array, long array or list tag). The running recipe, data tag included, is synced to the client
  (`GTRecipeSerializer.toNetwork` writes `GTRecipe.data`), and the data colors are read on every frame, never
  cached, so a recipe modifier can give each run its own colors. This is how a void miner shows the chunk's ore
  colors without the client knowing the deposit: put the colors on the recipe the modifier returns. Output colors
  are cached per recipe object (identity, not `GTRecipe.equals`, which compares only the id). The sample recipe
  `kubejs:fork_resources/sample/data_colors` (gravel) proves the data path.
- `ForkRender` defaults lanes may override (none of its methods are final): the effect draws only while the
  machine is formed and working, fading out when it stops (override `isWorking(machine)` for an effect that must
  also show while idle, such as E2's tether, and check the machine's `RecipeLogic` in `draw` to tell the states apart); the culling box is a cube of half size `reach()`
  around `anchor()` (override `getRenderBoundingBox` for a tall or long effect).
- Each lane registers its types in its own `<Lane>Renders.register()` (already called from `ForkResClient`) and
  exposes static factories taking plain numbers, used from KubeJS like the sample:
  `const Renders = Java.loadClass("dev.monifork.forkres.client.render.sample.SampleRenders");`
  then in the machine `.model(... b.addDynamicRenderer(() => Renders.vortex(tier, x, y, z, scale)))`.

### The sample

`kubejs/startup_scripts/fork_resources/sample/test_rig.js` (dev only): two 5x5x5 test multiblocks,
`gtceu:forkres_test_rig` (tier 1) and `gtceu:forkres_test_rig_mk4` (tier 4), built from two tier casings
(`forkres_test_casing`, titanium plated; `forkres_test_glass`, tungstensteel glass) and titanium frames, with
`SampleVortexRender`: a breathing core, one ring more per tier, a beam and rising motes in the colors of the
recipe's outputs. No power needed, so a hopper is enough to run it. It is the template for E1 to E3, not shipped
content.

Multiblock pitfalls the sample hit, so lanes don't hit them again:

- `FactoryBlockPattern.start()` is (LEFT, UP, FRONT): aisles run from the **back** to the front, so the
  controller's aisle is the **last** one, and the first string of each aisle is the bottom row. With the controller
  in the first aisle the structure never forms and the error names a block one layer off.
- Don't use the flag form `Predicates.autoAbilities(definition.getRecipeTypes(), true, false, ...)`: Rhino picks the
  `GTRecipeType...` varargs overload, passes the booleans as recipe types and the check throws "type is null" on
  every structure check. Use `Predicates.abilities(PartAbility.X)` for each part you want.
- An unformed structure is rechecked about once a second, off the main thread, so a fix in the world shows within
  a second or two; a startup script change still needs a restart of both server and client.

## 6. The check harness (spec section 8)

**Lanes submit with the baseline run:**

```
.\fork\resource-checks\run.ps1 --baseline      # submit with this: main, then the branch off and on, 3 modes, about 16 minutes
.\fork\resource-checks\run.ps1 --baseline <ref> --mode normal   # another ref, one mode
.\fork\resource-checks\run.ps1                 # quicker, flag off against on only (misses startup changes, below)
.\fork\resource-checks\run.ps1 --checks-only [--baseline]       # rerun the checks on the last dumps
.\fork\resource-checks\run.ps1 --selftest      # prove the checks still catch what they are for
```

Per mode it boots a throwaway dedicated server in local Docker, once per state: the dev server's image, its own
volume `forkres-harness-data`, a fresh Lost Cities world each boot (Lost Cities cannot place a spawn in a flat
world). Each boot dumps recipes, ore veins, bedrock ore deposits, fluid veins and the relevant config
(`zz_forkres_dump.js`, always the branch's copy).

- Without `--baseline`: two boots, the branch with the flag off and on. The flag-off boot is the "before".
- With `--baseline [<ref>]` (default `main`): first `<ref>` as it is (its own scripts, configs and flag state; the
  mods and the companion jar are the branch's), then the branch off and on. `<ref>` is the "before".

**Why the baseline matters.** Whatever a startup script registers exists whatever the flag: a new GT material and
the recipes GTM generates for it, a flag added to an existing material (which changes or adds that material's
recipes), recycling changes, fluid veins defined outside the flag. All of it is in both of the branch's boots, so
off against on never shows it. Against `<ref>` it shows: a changed or removed existing recipe fails check 1, a
new recipe goes through checks 2 to 4, and a new fluid vein fails check 5.

`checks.py` then runs (before = `<ref>` or the flag-off boot):

0. Dumps complete, for every boot: at least 20000 recipes (the pack has 68911 in Normal), none failed to dump,
   ore veins present, no dump error, and **no KubeJS ERROR or FATAL line** in the boot's startup and server logs
   (the pack's baseline is 0 in every mode; a lane script that throws loses its recipes, and checks 1 to 4 would
   then pass on nothing). Without check 0 an empty dump passes everything (it did, once, before the dump was fixed).
1. Nothing changed: every recipe from before is in the flag-on dump, unchanged, ignoring list order and which of
   two equivalent tags an ingredient names. New recipes may appear. GTM's generated recycling recipes
   (`*_recycling`, about 11600) are compared on the recycled item only: their output amounts, and the arc
   furnace's oxygen, come from material info that GTM works out differently on each boot. Measured: two Normal
   boots with the flag off differed in 605 recipes compared raw, in 205 after normalizing order and tags (all
   recycling), and in 0 with the rule above. **So lanes must not call `.addMaterialInfo(...)` on recipes for
   existing items**: a change to an existing item's recycling amounts would not be caught.
   1a (baseline only). The same from the branch's flag-off boot to its flag-on boot.
   1b. No deposits with the flag off.
   With the baseline the report also lists the recipes that are in the branch with the flag off but not in
   `<ref>`: a new material's own generated recipes belong there; a lane recipe there is one the flag fails to gate.
2. Never earlier: `fork/notes/progression/tools/tiers.py` on before and on the flag-on dump, deposits modeled as
   recipes at their minimum tier; no item's first tier may drop. The model seeds world items per dimension behind
   its rocket (`DIM_ROCKET`): ore veins, and the planet surface blocks (`ad_astra:<planet>_stone`, `_cobblestone`,
   `_sand`, Glacio's `permafrost`). Before E0.1 the surface blocks were never reached (recipes make them only from
   each other), so check 2 passed vacuously on anything built from them. Their first tiers follow the rockets:
   Moon HV; Mars IV; Venus and Mercury IV in Normal, LuV in Hard and Expert; Glacio ZPM. Adding the seeds changed
   no flag-off item's first tier in any mode and made 119 more items reachable per mode.
3. Never the only source: every output of a new recipe or deposit has a producer before, unless it is one of the
   fork's own new items (`fork_ids.txt`) that no recipe from before names. Outputs are read from `item`/`id` and
   `fluid` fields only, so GT's `gtceu:sized` ingredient type and fluid ids are not mistaken for items. A new
   material's items count as the fork's own only if `fork_ids.txt` matches them.
4. No progression items: no new recipe or deposit outputs anything matching `forbidden.txt`.
5. Bedrock fluids unchanged: fluid vein definitions equal before, off and on, and `infiniteBedrockOresFluids` in
   every boot equal to `<ref>`'s `gtceu.yaml` (`main`'s without the baseline).

Each mode also gets "casing materials exist" (every `casings.json` material is a GT material) and warnings, not
failures, when a casing's baked `rgb` differs from its material's color in game. Colors are compared as 6
uppercase hex digits (`hex_color`): KubeJS turns an `rgb` made only of decimal digits, such as naquadah alloy's
"323232", into the number 323232 in the dump (the digits read as decimal, not the RGB value 0x323232), so an int
up to 999999 is read back as its digits and a larger one as RGB. Each mode ends with "all checks ran": PASS when
it got to the end, FAIL naming the exception and its `checks.py` line when anything crashed, so a crash is always
a failed run. `report.txt` is deleted before the checks start, so an earlier PASS is never left in its place.

The report goes to `%TEMP%\forkres-harness\out\report.txt`; the exit code is the result. Server and KubeJS logs
of every boot are kept beside the dumps (`out\<mode>\<base|off|on>\logs`), and the run prints each boot's KubeJS
error count. `out\<mode>\base\ref.txt` names the ref and commit the baseline was booted from. A run without
`--baseline` deletes old baseline dumps, and `--checks-only --baseline <ref>` stops with an error unless `<ref>`
still resolves to the commit in `ref.txt` (the base `gtceu.yaml` is read from that commit too), so it never
compares against a stale or different baseline.

`--checks-only` reads `fork_ids.txt`, `forbidden.txt` and `tiers.py` from the current checkout; run it from the
branch that produced the dumps.

Rebase (or merge `main` into) the branch before submitting: the baseline is `main` as it is at run time, so if
another lane merged first, its recipes are "missing" from the branch and check 1 fails until the branch has them.

`selftest.py` (`--selftest`) first checks `hex_color` on 13 raw values (hex strings, digits as numbers, RGB
ints, junk), then runs `checks.py` on 35 doctored copies of the last Normal dumps and expects each to pass or
fail one named check:

- 0 fails on a KubeJS error line.
- 1 fails on a changed duration, a changed recycled item and a removed recipe; it passes a recycling amount change.
- 1b fails on a flag-off deposit.
- 2 fails on a late item made from nothing at ULV, a deposit of it and a numeric `minTier`; 2 and 3 pass a raw
  iron deposit at HV.
- 3 passes copies of real GT recipes (sized items, fluid outputs) and a fork's own item; it fails an item nothing
  else makes.
- 4 fails on a dragon egg output.
- 2 fails on Mars stone made into a ZPM item at ULV (not vacuous: the stone is reached) and passes on Mars stone
  made into an item first made at IV (gated: the stone is not free at ULV).
- 5 fails on a changed fluid vein yield and a flipped `infiniteBedrockOresFluids`; it passes the untouched dumps.
- "all checks ran" passes the untouched dumps and a casing color that arrives as the number 323232, and fails when
  `checks.py` crashes (a `casingColors` that is not an object).
- The blind spot, shown both ways: the same change to an existing recipe in both of the branch's boots passes
  off against on, and fails with the baseline. With the baseline (an untouched copy of the flag-off boot standing
  in for `<ref>`), an existing recipe changed or removed in both boots fails 1, a new material's recipe in both
  boots passes 1 and 3, a fluid vein added in both boots fails 5, and a change to the flag-off boot alone fails 1a.
  A late item from nothing at ULV in both boots fails 2, and an item nothing else makes in both boots fails 3:
  these keep checks 2 and 3 reading the base, since the branch's flag-off boot has the same recipe and would pass.

Run it after any change to `checks.py`.

Harness pitfalls found while building it (fixed, noted for whoever edits it): the work folder must not be under
`%LOCALAPPDATA%` (the Claude app's sandbox virtualizes it, so Docker sees empty folders); files copied into the
volume must belong to uid 1000 (the server user); and in KubeJS, a `let` or `const` inside a `try` block of a
callback that Rhino calls many times fails with "redeclaration of var", so declare at the top of the callback.
Mod loading on the server is threaded and occasionally races (Extreme Sound Muffler threw a
`ConcurrentModificationException` once in about ten boots); the harness spots a failed start and retries a boot once.

## 7. Test instance and screenshots

See `fork/test-instance/README.md`: a throwaway PolyMC instance from `new-instance.ps1`, a local test server from
`run.ps1 --serve` with the sample rigs built by `build-rig.txt`, fixed camera positions for near and far shots,
and how to measure TPS and FPS.

### Measured on the sample (2026-12-07)

Both rigs (tier 1 and tier 4) side by side, client on the owner's PC (uncapped frame rate, render distance 12,
full-screen ultrawide window), server in local Docker. Screenshots are in the coordinator's shared notes folder,
`e0-screenshots/`: `e0-rigA-running-near.jpg`, `e0-rigB-running-near.jpg`, `e0-rigA-running-rigB-idle-near.jpg`,
`e0-both-running-far.jpg`, `e0-both-idle-near.jpg`, `e0-both-idle-far.jpg`.

| State | Server (`forge tps`, overworld) | Client FPS near (6 blocks) | Client FPS far (about 40 blocks) |
| --- | --- | --- | --- |
| both running | 20.0 TPS, 1.94 ms a tick | 1761 to 1771 | 1776 |
| both idle | 20.0 TPS, 1.88 ms a tick | 2633 to 2653 | 2595 to 2659 |

The server cost is noise: the render is client-only and the recipe logic is GTM's own. On the client the two
running rigs cost about 0.19 ms a frame (1/1766 s minus 1/2643 s), near and far alike. That includes GTM's own
active controller model, not only the render, but it is the same at the far detail level, which draws far less, so
most of it is a fixed cost per render rather than geometry. At 60 FPS (16.7 ms a frame) a dozen running machines
in view would cost about 1 ms. **Lanes with many machines in one base should measure a dozen** before shipping.

Looks: in daylight the additive glow washes toward white where the sky is behind it; against the casing and
glass it reads (see the near shots; night was not tested). A dark `TINT` backdrop behind the core is the cheap fix if a lane's effect needs contrast by day.
