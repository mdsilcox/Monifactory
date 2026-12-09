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
     *
     * Owner feedback, 2026-12-08: far more output, more variety, far quicker, for the same or less power. A full
     * Mk I (2 parallels) lifts 120 buckets a minute at 2 UHV amps; a full Mk II on the core, 240 at 4 UEV amps.
     */
    depths: {
        shallow: {
            depth: 1, circuit: 1, minTier: 1, name: "Photospheric",
            containment: 10, plasma: 2000, duration: 40, voltage: "uhv", amps: 1,
            colors: [0xFFE9A8, 0xFFB347, 0xBFE3FF, 0xFFF4D6, 0x9FD0FF],
        },
        middle: {
            depth: 2, circuit: 2, minTier: 1, name: "Radiative",
            containment: 10, plasma: 2000, duration: 40, voltage: "uhv", amps: 1,
            colors: [0xFF8A3D, 0xFF4E1F, 0x7CFFB2, 0xFF5D7A, 0xFFC24D],
        },
        deep: {
            depth: 3, circuit: 3, minTier: 2, name: "Core",
            containment: 20, plasma: 2000, duration: 40, voltage: "uev", amps: 1,
            colors: [0xA8C4FF, 0x5A3BFF, 0xFFD34D, 0xD8E0E8, 0x7DFF6A],
        },
    },

    /**
     * Separation of 1000 mB of each plasma in a centrifuge, in two fractions picked by the centrifuge's programmed
     * circuit: the bulk elements of that layer (circuit 1) or its plasmas and rare outputs (circuit 2). Item outputs
     * as [id, count, chance out of 10000 (10000 = always)], fluid outputs as [id, mB].
     *
     * Separation is cheap (ZPM, 1 s) so the lift is the running cost; one UHV centrifuge keeps up with a full Mk I.
     * The GT plasmas are a trickle: burned in a plasma turbine they give back at most about a quarter of the EU it
     * took to lift and separate them. The elements it makes can still feed GT's fusion reactor like any other source
     * of them (silicon and magnesium into iron plasma, tritium into helium plasma), which spec section 5 leaves
     * unguarded at this tier.
     */
    separation: {
        voltage: "zpm", duration: 20,
        shallow: {
            bulk: {
                circuit: 1,
                items: [["gtceu:lithium_dust", 4, 10000], ["gtceu:beryllium_dust", 2, 10000], ["gtceu:boron_dust", 2, 10000]],
                fluids: [["gtceu:hydrogen", 16000], ["gtceu:helium", 8000], ["gtceu:helium_3", 2000], ["gtceu:deuterium", 2000]],
            },
            rare: {
                circuit: 2,
                items: [],
                fluids: [["gtceu:helium_plasma", 200], ["gtceu:tritium", 1000], ["gtceu:helium_3", 4000], ["gtceu:deuterium", 4000]],
            },
        },
        middle: {
            bulk: {
                circuit: 1,
                items: [
                    ["gtceu:carbon_dust", 16, 10000], ["gtceu:magnesium_dust", 8, 10000], ["gtceu:silicon_dust", 8, 10000],
                    ["gtceu:sodium_dust", 4, 10000], ["gtceu:aluminium_dust", 4, 10000], ["gtceu:sulfur_dust", 4, 10000],
                ],
                fluids: [["gtceu:oxygen", 16000], ["gtceu:nitrogen", 12000], ["gtceu:neon", 2000], ["gtceu:argon", 1000]],
            },
            rare: {
                circuit: 2,
                items: [],
                fluids: [
                    ["gtceu:oxygen_plasma", 50], ["gtceu:nitrogen_plasma", 25], ["gtceu:neon", 4000], ["gtceu:argon", 2000],
                    ["gtceu:krypton", 1000], ["gtceu:xenon", 500],
                ],
            },
        },
        deep: {
            bulk: {
                circuit: 1,
                items: [
                    ["gtceu:iron_dust", 16, 10000], ["gtceu:nickel_dust", 8, 10000], ["gtceu:cobalt_dust", 4, 10000],
                    ["gtceu:chromium_dust", 4, 10000], ["gtceu:titanium_dust", 4, 10000], ["gtceu:manganese_dust", 4, 10000],
                ],
                fluids: [["gtceu:iron_plasma", 50], ["gtceu:nickel_plasma", 25]],
            },
            rare: {
                circuit: 2,
                items: [
                    ["gtceu:gold_dust", 8, 10000], ["gtceu:platinum_group_sludge_dust", 8, 10000], ["gtceu:uranium_dust", 4, 10000],
                    ["gtceu:iridium_dust", 2, 5000], ["gtceu:naquadah_dust", 4, 5000],
                    // Neutronium stays the rarest output: a dust (4 small dusts) in one run of four.
                    ["gtceu:small_neutronium_dust", 4, 2500],
                ],
                fluids: [],
            },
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
