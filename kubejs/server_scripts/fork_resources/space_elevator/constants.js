// priority: 700
/**
 * Space elevator rates: every number that sets how fast or how costly it is. Tuned in play (spec rule 7);
 * /reload picks up a change. recipes.js builds the recipes from these, and the recipe modifier
 * (startup_scripts/fork_resources/space_elevator/machines.js) reads the parallels from global.forkresElevatorRates.
 *
 * The tooltips (kubejs/assets/forkres_space_elevator/lang/en_us.json) and the quest chapter quote the parallels
 * per module and per tier, and the circuit numbers: update them with these.
 *
 * Parallels also need the power: each one multiplies the recipe's EU/t, so 8 Mk I freight parallels draw 8 LuV amps.
 */
global.forkresElevatorRates = {
    /** Parallels each module item in the input bus adds to its own recipe set. */
    parallelsPerModule: 2,
    /** Most parallels by elevator tier (index 1 = Mk I, 2 = Mk II). */
    maxParallels: [1, 8, 32],

    freight: {
        /** Seconds per trip. */
        seconds: 20,
        /** Rocket fuel burned per trip, in mB. */
        fuel: 500,
        /**
         * One route per planet: circuit, tier needed (1 Mk I, 2 Mk II), the voltage it runs at, the sample that
         * opens it, raw ores per trip (count, id, chance out of 10000 when below 10000) and render colors (the
         * planet's stone first). Every ore here comes from that planet's own ore veins.
         */
        routes: [
            {
                planet: "mars", circuit: 1, tier: 1, voltage: "luv", colors: [0xC2643A, 0xE0A060, 0x8F3A1E],
                ores: [[6, "gallite"], [6, "arsenopyrite"], [4, "carnotite"], [4, "borax"], [4, "bismite"],
                    [4, "wolframite"], [2, "briartite", 5000]],
            },
            {
                planet: "venus", circuit: 2, tier: 1, voltage: "luv", colors: [0xD8B354, 0xF0E08A, 0xB07A2A],
                ores: [[6, "cuprorhodsite"], [6, "titanite"], [4, "xenotime"], [4, "monazite"], [4, "dilithium"],
                    [4, "tungstate"]],
            },
            {
                planet: "mercury", circuit: 3, tier: 1, voltage: "luv", colors: [0x8E7C70, 0xC8B8A8, 0x5E4E44],
                ores: [[6, "argentite"], [6, "columbite"], [4, "laurite"], [4, "sperrylite"], [4, "cinnabar"],
                    [4, "stibnite"]],
            },
            {
                planet: "glacio", circuit: 4, tier: 2, voltage: "zpm", colors: [0x9CD3EA, 0xE8F8FF, 0x3A6FA0],
                ores: [[6, "naquadah"], [4, "osmiridium"], [4, "iridosmine"], [4, "stolzite"], [4, "kaemanite"],
                    [4, "trona"]],
            },
        ],
    },

    pump: {
        /** Seconds per run. */
        seconds: 10,
        /** Gas sets: circuit, tier, voltage, fluids per run (mB) and render colors. */
        sets: [
            { name: "helium", circuit: 1, tier: 1, voltage: "luv", colors: [0xFFF2B0, 0xFFFFFF],
                fluids: [["helium_3", 2000], ["helium", 4000]] },
            { name: "hydrogen", circuit: 2, tier: 1, voltage: "luv", colors: [0xA0C8FF, 0xE0F0FF],
                fluids: [["deuterium", 2000], ["hydrogen", 4000]] },
            { name: "noble", circuit: 3, tier: 1, voltage: "luv", colors: [0xFF5A2A, 0x9F7FFF, 0x7FD4FF],
                fluids: [["neon", 1000], ["argon", 1000], ["krypton", 500], ["xenon", 250]] },
        ],
    },
};
