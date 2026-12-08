# E0: foundation (runs first, alone)

Read `common.md`. Answer the unknowns and build what E1 to E3 share. Freeze the interfaces before handing back.

## Decide, with evidence (write to `../foundation.md`)

1. Renders: can a KubeJS multiblock use GTM's `DynamicRender`, or does it need Java? If Java, set up `fork/mod/` (Forge 1.20.1, depends on GTM 7.5.3) and how its jar reaches the client import zip and the dev server.
2. Bedrock ore veins: what `doBedrockOres` turns on, how veins are laid out per chunk, whether a custom multiblock can read a chunk's vein, and whether it can skip depletion without touching `infiniteBedrockOresFluids`.
3. What the stock prospector shows in bedrock ore mode.
4. GTM KubeJS support for non-consumed inputs, chanced inputs, parallels and a dimension condition. Confirm the Mercury orbit dimension id.

## Build

- `doForkResources` flag in `_packmode.js`, on in all modes. `doBedrockOres: true` in all three `config-overrides/<mode>/gtceu.yaml`, with GTM's own bedrock ore miners hidden.
- Skeleton folders and a helper to register a tiered casing from a GT material.
- One sample animated render on a test multiblock, proving the pipeline end to end.
- The spec section 8 check harness (recipe dumps flag off and on, the tier model run, the five checks) as one command.
- A throwaway test instance recipe and a screenshot procedure.

**Done:** `foundation.md` answers 1 to 4, the harness runs green on the empty feature, the sample render shows in game, and the rubric passes (visuals judged on the pipeline, not art).
