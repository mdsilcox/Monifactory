# Void miner (server)

Owned by lane E1. Recipes, deposits, the recipe modifier and the prospecting helper. Everything that changes the game sits behind `doForkResources`. Rates and costs live in one constants file, `kubejs/startup_scripts/fork_resources/void_miner/constants.js` (a change there needs a restart, and the quest chapter repeats some of its numbers in prose).

Shared helpers and the interfaces between systems: `fork/notes/resource-systems/foundation.md`.

## Notes for the owner

- **Turning the flag on in an existing world:** with the flag off (and GT's `doBedrockOres` on), a deposit center that GT's prospector reads is stored empty and stays empty. Turning the flag on later leaves those regions without a deposit; new regions and new worlds are fine.
- **Deposits are fixed once visited:** `prospecting.js` makes GT pick a region's deposit as soon as a player comes within 13 chunks of its center. Later edits to `DEPOSITS` (`deposits.js`) change only regions no player has been near; visited regions keep what they got.
- **Dimensions that gain deposits later:** a region visited in a dimension that had no deposits then is stored empty and stays empty after a deposit is added for that dimension. Only unvisited regions get the new deposits.
- **A formed controller reads the regions around it:** to name the nearest deposit of another kind (`regions.js`), the controller's screen reads grid centers ring by ring until no unread ring could hold a nearer one, at most 3 rings (about 800 blocks out). That fixes those regions' deposits as a visit would; usually only the 8 neighbors are read.
- **The controller screen:** the controllers are the companion mod's `VoidMinerMachine` (picked with `.machine()` in `void_miner.js`), which draws its own page (`VoidMinerPanelWidget`; rules in `VoidMinerScreenModel`, unit tested) and keeps GT's text panel on a Details tab. What only this script knows (the deposit, the power check, the ore per run, the next deposit) comes from `voidMinerScreen` in `logic.js` as JSON, through `VoidMinerMachine.setScreenSource`, so `/reload` retunes it like the rest.
- **Saved data grows with the explored area:** GT stores an entry for every chunk of a resolved region (about 225 per region, one region per 16 by 16 chunks), so the bedrock ore saved data grows with how much of each dimension players have walked through.
- **Balance, left for your pass:**
  - Power follows the deposit's tier, not the Mk. A Mk IV on a Mk I deposit is very cheap: about 28.8 raw ore a second for about 3.8k EU/t.
  - The drill head wears out on one 2% roll per run, however many parallels run. That makes mode 3 (drill head) much better value than mode 2 (cryotheum).
