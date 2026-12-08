// priority: 50
/**
 * Every rate and cost of the star lifter, in one place (spec 1.7: balance is tuned in play). Startup scripts read
 * it directly; server and client scripts read it as global.starLifter. A change needs a game restart, like any
 * startup script.
 *
 * Voltages are GT tier names; the scripts turn them into EU/t with GTValues.VA.
 */
const StarLifterConstants = {
    /** The only dimension the star lifter forms and runs in. */
    dimension: "ad_astra:mercury_orbit",

    /** The two controllers. maxDepth: the deepest layer each can lift from (1 shallow, 2 middle, 3 deep). */
    tiers: {
        1: { id: "star_lifter", name: "Star Lifter", voltage: "uhv", parallels: 2, maxDepth: 2 },
        2: { id: "star_lifter_mk2", name: "Star Lifter Mk II", voltage: "uev", parallels: 4, maxDepth: 3 },
    },

    /**
     * One recipe per depth, picked by programmed circuit. Per run: containment fluid burned (mB), plasma lifted
     * (mB), duration (ticks), voltage and amps. colors: the render's star, corona and stream colors (0xRRGGBB).
     */
    depths: {
        shallow: {
            depth: 1, circuit: 1, minTier: 1, name: "Photospheric",
            containment: 50, plasma: 2000, duration: 200, voltage: "uhv", amps: 1,
            colors: [0xFFE9A8, 0xFFB347, 0xBFE3FF, 0xFFF4D6, 0x9FD0FF],
        },
        // A bulk source of light elements at UHV: see the comparison at separation.middle.
        middle: {
            depth: 2, circuit: 2, minTier: 1, name: "Radiative",
            containment: 100, plasma: 8000, duration: 300, voltage: "uhv", amps: 2,
            colors: [0xFF8A3D, 0xFF4E1F, 0x7CFFB2, 0xFF5D7A, 0xFFC24D],
        },
        deep: {
            depth: 3, circuit: 3, minTier: 2, name: "Core",
            containment: 250, plasma: 1000, duration: 400, voltage: "uev", amps: 1,
            colors: [0xA8C4FF, 0x5A3BFF, 0xFFD34D, 0xD8E0E8, 0x7DFF6A],
        },
    },

    /**
     * Separation of 1000 mB of each plasma in a centrifuge: item outputs as [id, count, chance out of 10000
     * (10000 = always)], fluid outputs as [id, mB].
     */
    separation: {
        voltage: "uhv", duration: 200,
        shallow: {
            items: [],
            fluids: [["gtceu:hydrogen", 8000], ["gtceu:helium", 3000], ["gtceu:helium_3", 1000]],
        },
        /*
         * Middle is a bulk source, never a cheaper one. Per 1000 mB of radiative plasma: lifting costs
         * 2 A x 1,966,080 EU/t x 300 t / 8 = 147.5M EU and separating 1,966,080 x 200 = 393.2M, so 540.7M EU in all,
         * for 62 units (a dust or 1000 mB each), 8.72M EU a unit even split evenly. The cheapest existing machine
         * step for each, from the normal-mode recipe dump: carbon 160 (sugar electrolysis), magnesium 1,200
         * (magnesia), silicon 1,800 (silicon dioxide), oxygen 480 (hydrogen peroxide), nitrogen 480 (ammonia) and
         * neon 7.68M (liquid nether air distillation: 1,920 EU/t x 2,000 t for 500 mB). Every element costs more
         * here, neon included. What the lifter offers instead is volume with no feedstock: one Mk I run
         * (15 s, 2 parallel) gives 16,000 mB of plasma, 992 units once separated.
         */
        middle: {
            items: [["gtceu:carbon_dust", 16, 10000], ["gtceu:magnesium_dust", 8, 10000], ["gtceu:silicon_dust", 8, 10000]],
            fluids: [["gtceu:oxygen", 16000], ["gtceu:nitrogen", 12000], ["gtceu:neon", 2000]],
        },
        deep: {
            items: [
                ["gtceu:iron_dust", 8, 10000], ["gtceu:nickel_dust", 4, 10000],
                ["gtceu:platinum_group_sludge_dust", 2, 10000], ["gtceu:gold_dust", 2, 10000],
                ["gtceu:uranium_dust", 1, 10000],
                // "A little neutronium": a quarter of a dust, one run in four.
                ["gtceu:small_neutronium_dust", 1, 2500],
            ],
            fluids: [],
        },
    },

    /** Containment fluid, made in a mixer. */
    containment: {
        voltage: "uhv", duration: 200, output: 4000,
        items: ["gtceu:cryolobus_dust"],
        fluids: [["gtceu:liquid_helium", 4000], ["kubejs:molten_cryotheum", 1000]],
    },
};

global.starLifter = StarLifterConstants;
