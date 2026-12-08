// priority: 650
/**
 * The void miner's deposits: one GregTech bedrock ore vein per entry of VoidMiner.DEPOSITS (constants.js), and its
 * minimum tier for the check harness (ForkResServer.depositMinTier, foundation.md section 5).
 *
 * Behind doForkResources like every recipe: with the flag off there are no deposits, so every chunk reads empty and
 * the prospector's bedrock ore mode shows nothing.
 */
if (doForkResources) {
    VoidMiner.DEPOSITS.forEach(d => {
        const mk = VoidMiner.MK[d.mk];
        ForkResServer.depositMinTier[`kubejs:${d.id}`] = { minTier: mk.tier, controller: `gtceu:void_miner_mk${d.mk}` };
    });

    GTCEuServerEvents.bedrockOreVeins(event => {
        VoidMiner.DEPOSITS.forEach(d => {
            event.add(`kubejs:${d.id}`, vein => {
                vein.weight(d.weight)
                    .size(VoidMiner.DEPOSIT_SIZE)
                    .yield(VoidMiner.YIELD_MIN, VoidMiner.YIELD_MAX)
                    // The void miner never depletes a deposit (foundation.md section 2); GT's own miners, which
                    // would, are never craftable. Zero depletion keeps the prospector's "left" at 100%.
                    .depletionAmount(0)
                    .depletionChance(0)
                    .depletedYield(VoidMiner.YIELD_MIN);
                d.ores.forEach(ore => vein.material(GTMaterials.get(ore[0]), ore[1]));
                // Always set: GT throws on a deposit without a dimension filter when it syncs them to players.
                vein.dimensions(d.dim);
            });
        });
    });
}
