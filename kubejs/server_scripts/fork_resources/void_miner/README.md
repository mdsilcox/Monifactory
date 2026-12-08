# Void miner (server)

Owned by lane E1. Recipes, deposits, the recipe modifier and the prospecting helper. Everything that changes the game sits behind `doForkResources`. Rates and costs live in one constants file, `kubejs/startup_scripts/fork_resources/void_miner/constants.js` (a change there needs a restart, and the quest chapter repeats some of its numbers in prose).

Shared helpers and the interfaces between systems: `fork/notes/resource-systems/foundation.md`.

## Notes for the owner

- **Turning the flag on in an existing world:** with the flag off (and GT's `doBedrockOres` on), a deposit center that GT's prospector reads is stored empty and stays empty. Turning the flag on later leaves those regions without a deposit; new regions and new worlds are fine.
- **Balance, left for your pass:**
  - Power follows the deposit's tier, not the Mk. A Mk IV on a Mk I deposit is very cheap: about 28.8 raw ore a second for about 3.8k EU/t.
  - The drill head wears out on one 2% roll per run, however many parallels run. That makes mode 3 (drill head) much better value than mode 2 (cryotheum).
