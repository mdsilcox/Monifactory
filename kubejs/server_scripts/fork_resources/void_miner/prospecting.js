// priority: 590
/**
 * Lets GT's own prospector see a deposit from anywhere in it, not only near its center.
 *
 * GT fills a bedrock ore vein's chunks only when its center chunk is first read. Until then every other chunk of
 * the region reads empty, and it stores that empty entry, so a prospector map away from the center showed nothing.
 * This reads, for each player, the grid centers whose deposit could reach the largest prospector map around them
 * (LuV: 5 chunks, plus one chunk of margin for a player moving between reads, plus half a deposit). That is at most
 * four per player, and a center already read is one map lookup. GT's createVein then overwrites the stored empty
 * entries of that region. It runs once a second, and at once when a player logs in, respawns or changes dimension,
 * so a prospector opened right after arriving is not partly empty.
 *
 * With the flag off nothing here runs. A center that GT's prospector reads while the flag is off is stored empty and
 * stays empty, so turning the flag on later leaves those regions without a deposit (a new world has none).
 */
// Top level, not inside the if: Rhino reports a const in a block as a redeclaration when the script runs again.
const VoidMinerProspecting = {
    /** Chunks from a player to the farthest center worth reading: LuV prospector radius 5, 1 margin, half a deposit. */
    REACH: 5 + 1 + Math.floor(VoidMiner.DEPOSIT_SIZE / 2),

    /** Each online player's dimension at the last read, by UUID, to catch a dimension change on the next tick. */
    lastDimension: {},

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

    /** Reads the centers around one player and remembers the dimension it did so in. */
    resolvePlayer: player => {
        const level = player.serverLevel();
        VoidMinerProspecting.lastDimension[String(player.getProfile().getId())] = String(level.getDimension());
        if (!VoidMinerJava.ConfigHolder.INSTANCE.machines.doBedrockOres) return;
        VoidMinerProspecting.resolveCenters(level, Math.floor(player.getX()) >> 4, Math.floor(player.getZ()) >> 4);
    },
};

if (doForkResources) {
    // Every tick costs one string compare per player; the centers are read once a second or on a dimension change.
    ServerEvents.tick(event => {
        const server = event.server;
        const everySecond = server.getTickCount() % 20 == 0;
        VoidMinerLogic.guard(() => server.getPlayerList().getPlayers().forEach(p => {
            const last = VoidMinerProspecting.lastDimension[String(p.getProfile().getId())];
            if (everySecond || last != String(p.serverLevel().getDimension())) VoidMinerProspecting.resolvePlayer(p);
        }));
    });

    PlayerEvents.loggedIn(event => VoidMinerLogic.guard(() => VoidMinerProspecting.resolvePlayer(event.player)));
    PlayerEvents.respawned(event => VoidMinerLogic.guard(() => VoidMinerProspecting.resolvePlayer(event.player)));
    PlayerEvents.loggedOut(event => {
        delete VoidMinerProspecting.lastDimension[String(event.player.getProfile().getId())];
    });
}
