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
 *
 * Owner feedback round 1 (2026-12-08): output was far too weak for the tier and too narrow. The owner approved
 * these rates: 15 s trips of about 175 raw ores, 4 parallels per module, the orbit pump at 4x, a Moon route and a
 * planetary siphon for each planet's fluids.
 */
global.forkresElevatorRates = {
    /** Parallels each module item in the input bus adds to its own recipe set. */
    parallelsPerModule: 4,
    /** Most parallels by elevator tier (index 1 = Mk I, 2 = Mk II). */
    maxParallels: [1, 8, 32],

    freight: {
        /** Seconds per trip. */
        seconds: 15,
        /** Rocket fuel burned per trip, in mB. */
        fuel: 500,
        /**
         * One route per planet: circuit, tier needed (1 Mk I, 2 Mk II), the voltage it runs at, the sample that
         * opens it, raw ores per trip ([count, material]) and render colors (the planet's stone first). Every ore
         * here comes from that planet's own ore veins (server_scripts/worldgen/oreVeins.js). Circuits 1 to 4 keep
         * their old planets so a running setup keeps working; the Moon came later, on 5.
         */
        routes: [
            {
                planet: "mars", circuit: 1, tier: 1, voltage: "luv", colors: [0xC2643A, 0xE0A060, 0x8F3A1E],
                ores: [[24, "gallite"], [24, "arsenopyrite"], [16, "carnotite"], [16, "borax"], [16, "bismite"],
                    [16, "wolframite"], [16, "cassiterite"], [16, "cobaltite"], [8, "chromite"], [8, "kyanite"],
                    [8, "uraninite"], [8, "briartite"]],
            },
            {
                planet: "venus", circuit: 2, tier: 1, voltage: "luv", colors: [0xD8B354, 0xF0E08A, 0xB07A2A],
                ores: [[24, "cuprorhodsite"], [24, "titanite"], [16, "xenotime"], [16, "monazite"], [16, "dilithium"],
                    [16, "tungstate"], [16, "apatite"], [16, "spodumene"], [8, "lepidolite"], [8, "pollucite"],
                    [8, "opal"], [8, "bornite"]],
            },
            {
                planet: "mercury", circuit: 3, tier: 1, voltage: "luv", colors: [0x8E7C70, 0xC8B8A8, 0x5E4E44],
                ores: [[24, "argentite"], [24, "columbite"], [16, "laurite"], [16, "sperrylite"], [16, "cinnabar"],
                    [16, "stibnite"], [16, "tantalite"], [16, "cooperite"], [8, "emerald"], [8, "beryllium"],
                    [8, "realgar"], [8, "thorium"]],
            },
            {
                planet: "glacio", circuit: 4, tier: 2, voltage: "zpm", colors: [0x9CD3EA, 0xE8F8FF, 0x3A6FA0],
                ores: [[24, "osmiridium"], [16, "iridosmine"], [16, "stolzite"], [16, "kaemanite"], [16, "trona"],
                    [16, "zeolite"], [16, "platinum"], [16, "palladium"], [8, "electrotine"], [8, "ruby"],
                    [8, "sapphire"], [8, "wulfenite"]],
            },
            {
                planet: "moon", circuit: 5, tier: 1, voltage: "luv", colors: [0x9A9AA0, 0xD4D4D8, 0x55555C],
                ores: [[24, "ilmenite"], [24, "olivine"], [16, "chromite"], [16, "pyrolusite"], [16, "certus_quartz"],
                    [16, "fluorite"], [16, "nickel"], [16, "garnierite"], [8, "anorthite"], [8, "topaz"],
                    [8, "dilithium"], [8, "diamond"]],
            },
        ],
    },

    pump: {
        /** Seconds per run. */
        seconds: 10,
        /**
         * Orbit gas sets: circuit, tier, voltage, fluids per run (mB) and render colors. Circuits 11 to 13 so a bus
         * holding both modules never matches a freight route (circuits 1 to 5).
         *
         * A run costs 30720 EU/t for 200 ticks, 6,144,000 EU. The first tuning kept each headline gas no cheaper per
         * EU than main's cheapest route (helium-3 about 2,880 EU/mB by the helium separation centrifuge). At the
         * owner's 4x it is cheaper: helium-3 about 1,024 EU/mB, deuterium 768, argon 1,536, neon 6,144.
         * Parallels multiply EU and output alike, so 32 Mk II parallels give 19.2 B/s of helium-3 for ~983k EU/t.
         */
        sets: [
            { name: "helium", circuit: 11, tier: 1, voltage: "luv", colors: [0xFFF2B0, 0xFFFFFF],
                fluids: [["gtceu:helium_3", 6000], ["gtceu:helium", 8000]] },
            { name: "hydrogen", circuit: 12, tier: 1, voltage: "luv", colors: [0xA0C8FF, 0xE0F0FF],
                fluids: [["gtceu:deuterium", 8000], ["gtceu:hydrogen", 16000]] },
            { name: "noble", circuit: 13, tier: 1, voltage: "luv", colors: [0xFF5A2A, 0x9F7FFF, 0x7FD4FF],
                fluids: [["gtceu:neon", 1000], ["gtceu:argon", 4000], ["gtceu:krypton", 500], ["gtceu:xenon", 500]] },
        ],
    },

    siphon: {
        /** Seconds per run. */
        seconds: 10,
        /**
         * Planetary siphon: the pump module plus a planet's survey sample draws that planet's fluids. Every fluid
         * here comes from that planet's own bedrock fluid veins (server_scripts/worldgen/fluidVeins.js). Circuits 21
         * to 24, in the freight routes' planet order.
         */
        sets: [
            { planet: "mars", circuit: 21, tier: 1, voltage: "luv", colors: [0xC2643A, 0xE0A060],
                fluids: [["gtceu:ice", 8000], ["gtceu:fluorine", 2000], ["gtceu:ethylene", 2000]] },
            { planet: "venus", circuit: 22, tier: 1, voltage: "luv", colors: [0xD8B354, 0xF0E08A],
                fluids: [["gtceu:sulfuric_acid", 4000], ["gtceu:sulfuric_gas", 4000], ["gtceu:blaze", 1000]] },
            { planet: "mercury", circuit: 23, tier: 1, voltage: "luv", colors: [0x8E7C70, 0xFF7A2A],
                fluids: [["minecraft:lava", 8000], ["gtceu:mercury", 2000], ["gtceu:sodium_persulfate", 2000],
                    ["kubejs:molten_pyrotheum", 500]] },
            { planet: "glacio", circuit: 24, tier: 2, voltage: "zpm", colors: [0x9CD3EA, 0x3A6FA0],
                fluids: [["gtceu:oil_heavy", 8000], ["gtceu:chlorobenzene", 2000], ["kubejs:molten_cryotheum", 500]] },
        ],
    },
};
