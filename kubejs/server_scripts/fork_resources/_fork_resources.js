// priority: 800
/**
 * Server-side shared pieces for the fork's optional resource systems. Each system lives in its own folder beside
 * this file. Interfaces: fork/notes/resource-systems/foundation.md.
 *
 * Every recipe and deposit a system adds must sit behind doForkResources (from _packmode.js), so that turning the
 * flag off gives back the pack exactly as it was. The check harness (fork/resource-checks) compares the two.
 */
const ForkResServer = {
    /**
     * The void miner's minimum tier for each bedrock ore deposit, by vein id:
     *   depositMinTier["kubejs:overworld/tungsten_deposit"] = { minTier: "ev", controller: "gtceu:void_miner_mk2" }
     * minTier is the lowercase GT voltage name ("ulv", "lv", "mv", "hv", "ev", "iv", ...), not a number.
     * Optional "outputs" (item ids) overrides what the deposit gives; by default it is the raw ore of each vein
     * material. The check harness models every deposit at this tier and fails on a deposit with no entry.
     */
    depositMinTier: {},
};

// GregTech's own bedrock ore miners always exist, have no recipe and aren't part of this design (spec 3).
// Make sure no recipe ever makes them; they are hidden in EMI by client_scripts/fork_resources.
ServerEvents.recipes(event => {
    event.remove({ output: /^gtceu:(mv|hv|ev)_bedrock_ore_miner$/ });
});
