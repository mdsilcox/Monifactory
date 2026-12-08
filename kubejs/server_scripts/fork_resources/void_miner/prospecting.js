// priority: 590
/**
 * Lets GT's own prospector see a deposit from anywhere in it, not only near its center.
 *
 * GT fills a bedrock ore vein's chunks only when its center chunk is first read. Until then every other chunk of
 * the region reads empty, and it stores that empty entry, so a prospector map away from the center showed nothing.
 * Once a second this reads, for each player, the grid centers whose deposit could reach the largest prospector map
 * around them (LuV: 6 chunks, plus half a deposit). That is at most four per player, and a center already read is
 * one map lookup. GT's createVein then overwrites the stored empty entries of that region.
 *
 * With the flag off nothing here runs. A center that GT's prospector reads while the flag is off is stored empty and
 * stays empty, so turning the flag on later leaves those regions without a deposit (a new world has none).
 */
// Top level, not inside the if: Rhino reports a const in a block as a redeclaration when the script runs again.
const VoidMinerProspecting = {
    /** Chunks from a player to the farthest center worth reading: the LuV prospector's radius plus half a deposit. */
    REACH: 6 + Math.floor(VoidMiner.DEPOSIT_SIZE / 2),

    /** Reads every grid center within REACH chunks of a chunk, so GT creates those veins. */
    resolveCenters: (level, cx, cz) => {
        const J = VoidMinerJava;
        const d = J.ConfigHolder.INSTANCE.worldgen.oreVeins.bedrockOreDistance;
        const R = VoidMinerProspecting.REACH;
        const data = J.SavedData.getOrCreate(level);
        let x, z;
        for (x = Math.ceil((cx - R) / d) * d; x <= cx + R; x += d) {
            for (z = Math.ceil((cz - R) / d) * d; z <= cz + R; z += d) data.getOreVeinWorldEntry(x, z);
        }
    },
};

if (doForkResources) {
    ServerEvents.tick(event => {
        const server = event.server;
        if (server.getTickCount() % 20 != 0 || !VoidMinerJava.ConfigHolder.INSTANCE.machines.doBedrockOres) return;
        VoidMinerLogic.guard(() => server.getPlayerList().getPlayers().forEach(p =>
            VoidMinerProspecting.resolveCenters(p.serverLevel(), Math.floor(p.getX()) >> 4, Math.floor(p.getZ()) >> 4)));
    });
}
