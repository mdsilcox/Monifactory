// priority: 795
/**
 * Void miner: every rate, cost and deposit in one place (spec 3, rule 7: balance is tuned in play, here).
 *
 * The void miner reads the chunk it stands in. GregTech's bedrock ore saved data gives each chunk a deposit (a
 * bedrock ore vein, defined in deposits.js from DEPOSITS below), and the miner turns that deposit's ores into raw
 * ore. It never depletes a deposit. server_scripts/fork_resources/void_miner/logic.js holds the recipe modifier
 * that does the reading.
 *
 * A startup script, so the machine tooltips (built at startup) read the same numbers as the recipes and the
 * modifier; server scripts take it from global.VoidMiner. A change here needs a game restart. The quest chapter
 * (config/ftbquests/quests/chapters/void_mining.snbt) repeats the rates in prose: keep it in step.
 */
const VoidMiner = {
    /**
     * Machine tiers: Mk I to Mk IV. "tier" is the GT voltage name a Mk is built at (and the deposits it opens);
     * "energyHatches" the most energy hatches its structure takes.
     */
    MK: {
        1: { tier: "hv", parallels: 1, energyHatches: 2, roman: "I" },
        2: { tier: "ev", parallels: 2, energyHatches: 2, roman: "II" },
        3: { tier: "luv", parallels: 4, energyHatches: 4, roman: "III" },
        4: { tier: "zpm", parallels: 8, energyHatches: 4, roman: "IV" },
    },

    /** One run: this many ticks, this many raw ores at full yield, split between the deposit's ores by weight. */
    DURATION: 100,
    ORES_PER_RUN: 8,
    /** Drilling fluid per run, in mB; multiplied by parallels like everything else. */
    DRILLING_FLUID: 100,

    /**
     * Run modes, picked with a programmed circuit. Boosters are optional: each raises the ore per run.
     * The coolant is used per run (times parallels); the drill head wears out by chance, one roll a run.
     */
    MODES: {
        1: { boost: 1.0, coolant: 0, drillHead: false },
        2: { boost: 1.5, coolant: 50, drillHead: false },
        3: { boost: 2.0, coolant: 0, drillHead: true },
        4: { boost: 3.0, coolant: 50, drillHead: true },
    },
    COOLANT: "kubejs:molten_cryotheum",
    DRILL_HEAD: "kubejs:void_drill_head",
    /** Chance out of 10000 that a run wears the drill head out. */
    DRILL_HEAD_WEAR: 200,

    /**
     * Deposit shape, shared by every deposit. GregTech starts a vein only at chunks whose coordinates are both
     * multiples of bedrockOreDistance (16 in this pack), so size 15 makes each vein fill the 15 by 15 chunks around
     * its center: almost every chunk has a deposit. Yield (75, 100) reads 100 at the center chunk and its four
     * neighbors and 75 everywhere else; the miner makes yield percent of the full ore count.
     */
    DEPOSIT_SIZE: 15,
    YIELD_MIN: 75,
    YIELD_MAX: 100,

    /**
     * Every deposit: id (under kubejs:), dimension, the Mk it needs, weight (how often it is picked among its
     * dimension's deposits) and its ores with their weights. Names are in assets/forkres_void_miner/lang/
     * en_us.json, keyed by id; keep the Mk there in step. A deposit's Mk never lets an ore arrive
     * earlier than it does today (spec rule 2, harness check 2): Mk I deposits hold only ores a player has by HV,
     * the tungsten deposit waits for Mk II, and Mercury's platinum and thorium for Mk III.
     */
    DEPOSITS: [
        // Overworld
        { id: "overworld_iron_deposit", dim: "minecraft:overworld", mk: 1, weight: 40,
            ores: [["goethite", 5], ["yellow_limonite", 3], ["hematite", 3], ["magnetite", 2]] },
        { id: "overworld_copper_deposit", dim: "minecraft:overworld", mk: 1, weight: 30,
            ores: [["chalcopyrite", 4], ["tetrahedrite", 2], ["malachite", 2], ["pyrite", 2]] },
        { id: "overworld_tin_deposit", dim: "minecraft:overworld", mk: 1, weight: 25,
            ores: [["cassiterite", 4], ["tin", 2], ["cassiterite_sand", 2]] },
        { id: "overworld_carbon_deposit", dim: "minecraft:overworld", mk: 1, weight: 25,
            ores: [["coal", 6], ["graphite", 3], ["diamond", 1]] },
        { id: "overworld_redstone_deposit", dim: "minecraft:overworld", mk: 1, weight: 20,
            ores: [["redstone", 5], ["ruby", 2], ["cinnabar", 2]] },
        { id: "overworld_nickel_deposit", dim: "minecraft:overworld", mk: 1, weight: 20,
            ores: [["pentlandite", 4], ["garnierite", 3], ["nickel", 2], ["cobaltite", 1]] },
        { id: "overworld_lapis_deposit", dim: "minecraft:overworld", mk: 1, weight: 15,
            ores: [["lazurite", 3], ["sodalite", 3], ["lapis", 2], ["calcite", 2]] },
        { id: "overworld_uranium_deposit", dim: "minecraft:overworld", mk: 1, weight: 10,
            ores: [["uraninite", 3], ["pitchblende", 3]] },
        { id: "overworld_rare_earth_deposit", dim: "minecraft:overworld", mk: 1, weight: 10,
            ores: [["bastnasite", 4], ["monazite", 2], ["neodymium", 1]] },
        // Nether
        { id: "nether_quartz_deposit", dim: "minecraft:the_nether", mk: 1, weight: 30,
            ores: [["nether_quartz", 5], ["certus_quartz", 2], ["quartzite", 2]] },
        { id: "nether_sulfur_deposit", dim: "minecraft:the_nether", mk: 1, weight: 30,
            ores: [["sulfur", 4], ["pyrite", 3], ["sphalerite", 3]] },
        { id: "nether_saltpeter_deposit", dim: "minecraft:the_nether", mk: 1, weight: 20,
            ores: [["saltpeter", 3], ["diatomite", 2], ["electrotine", 2], ["alunite", 1]] },
        { id: "nether_manganese_deposit", dim: "minecraft:the_nether", mk: 1, weight: 20,
            ores: [["pyrolusite", 3], ["grossular", 3], ["spessartine", 2], ["tantalite", 1]] },
        { id: "nether_beryllium_deposit", dim: "minecraft:the_nether", mk: 1, weight: 15,
            ores: [["beryllium", 3], ["emerald", 2]] },
        { id: "nether_molybdenum_deposit", dim: "minecraft:the_nether", mk: 1, weight: 15,
            ores: [["molybdenite", 3], ["wulfenite", 2], ["powellite", 2], ["molybdenum", 1]] },
        { id: "nether_topaz_deposit", dim: "minecraft:the_nether", mk: 1, weight: 15,
            ores: [["topaz", 3], ["blue_topaz", 3], ["chalcocite", 2], ["bornite", 2]] },
        // The End
        { id: "end_bauxite_deposit", dim: "minecraft:the_end", mk: 1, weight: 30,
            ores: [["bauxite", 4], ["ilmenite", 3], ["aluminium", 2]] },
        { id: "end_magnesite_deposit", dim: "minecraft:the_end", mk: 1, weight: 25,
            ores: [["magnesite", 3], ["cobaltite", 2], ["cobalt", 2], ["chromite", 2], ["vanadium_magnetite", 2]] },
        { id: "end_pitchblende_deposit", dim: "minecraft:the_end", mk: 1, weight: 20,
            ores: [["pitchblende", 4], ["uraninite", 3]] },
        { id: "end_platinum_deposit", dim: "minecraft:the_end", mk: 1, weight: 15,
            ores: [["bornite", 3], ["cooperite", 3], ["platinum", 2], ["palladium", 2]] },
        { id: "end_purpurite_deposit", dim: "minecraft:the_end", mk: 1, weight: 15,
            ores: [["purpurite", 3], ["tricalcium_phosphate", 2]] },
        { id: "end_tungsten_deposit", dim: "minecraft:the_end", mk: 2, weight: 15,
            ores: [["tungstate", 4], ["scheelite", 3], ["wolframite", 2], ["lithium", 2]] },
        // Moon
        { id: "moon_ilmenite_deposit", dim: "ad_astra:moon", mk: 1, weight: 25,
            ores: [["ilmenite", 4], ["anorthite", 3], ["aluminium", 2]] },
        { id: "moon_olivine_deposit", dim: "ad_astra:moon", mk: 1, weight: 20,
            ores: [["olivine", 3], ["hematite", 3], ["chromite", 2]] },
        { id: "moon_fluorite_deposit", dim: "ad_astra:moon", mk: 1, weight: 15,
            ores: [["fluorite", 3], ["topaz", 2], ["blue_topaz", 2]] },
        { id: "moon_crystal_deposit", dim: "ad_astra:moon", mk: 1, weight: 15,
            ores: [["nether_quartz", 3], ["certus_quartz", 3], ["dilithium", 2]] },
        { id: "moon_manganese_deposit", dim: "ad_astra:moon", mk: 1, weight: 15,
            ores: [["pyrolusite", 3], ["grossular", 2], ["spessartine", 2]] },
        // Mars
        { id: "mars_tungsten_deposit", dim: "ad_astra:mars", mk: 2, weight: 20,
            ores: [["wolframite", 4], ["cassiterite", 3], ["bismite", 2]] },
        { id: "mars_copper_deposit", dim: "ad_astra:mars", mk: 2, weight: 20,
            ores: [["chalcopyrite", 4], ["tetrahedrite", 3], ["pyrite", 2]] },
        { id: "mars_zinc_deposit", dim: "ad_astra:mars", mk: 2, weight: 15,
            ores: [["sphalerite", 4], ["zincite", 2], ["tetrahedrite", 2]] },
        { id: "mars_arsenic_deposit", dim: "ad_astra:mars", mk: 2, weight: 15,
            ores: [["arsenopyrite", 3], ["cobaltite", 3], ["pyrite", 2]] },
        { id: "mars_gallium_deposit", dim: "ad_astra:mars", mk: 2, weight: 10,
            ores: [["sphalerite", 3], ["gallite", 2], ["briartite", 2], ["chalcopyrite", 2]] },
        { id: "mars_uranium_deposit", dim: "ad_astra:mars", mk: 2, weight: 10,
            ores: [["carnotite", 3], ["uraninite", 3], ["alunite", 2]] },
        { id: "mars_borax_deposit", dim: "ad_astra:mars", mk: 2, weight: 10,
            ores: [["borax", 3], ["salt", 3], ["rock_salt", 2]] },
        // Venus
        { id: "venus_tungsten_deposit", dim: "ad_astra:venus", mk: 2, weight: 20,
            ores: [["tungstate", 4], ["titanite", 2], ["calcite", 2]] },
        { id: "venus_rare_earth_deposit", dim: "ad_astra:venus", mk: 2, weight: 15,
            ores: [["apatite", 3], ["monazite", 3], ["xenotime", 2]] },
        { id: "venus_copper_deposit", dim: "ad_astra:venus", mk: 2, weight: 15,
            ores: [["chalcocite", 3], ["bornite", 3], ["cuprorhodsite", 2]] },
        { id: "venus_garnet_deposit", dim: "ad_astra:venus", mk: 2, weight: 15,
            ores: [["red_garnet", 3], ["yellow_garnet", 3], ["opal", 2]] },
        { id: "venus_lithium_deposit", dim: "ad_astra:venus", mk: 2, weight: 15,
            ores: [["spodumene", 3], ["lepidolite", 3], ["dilithium", 2], ["pollucite", 1]] },
        // Mercury
        { id: "mercury_silver_deposit", dim: "ad_astra:mercury", mk: 2, weight: 15,
            ores: [["chalcocite", 3], ["argentite", 3]] },
        { id: "mercury_cinnabar_deposit", dim: "ad_astra:mercury", mk: 2, weight: 15,
            ores: [["cinnabar", 3], ["stibnite", 3], ["realgar", 2], ["barite", 2]] },
        { id: "mercury_emerald_deposit", dim: "ad_astra:mercury", mk: 2, weight: 15,
            ores: [["emerald", 3], ["beryllium", 3], ["quartzite", 2]] },
        { id: "mercury_coltan_deposit", dim: "ad_astra:mercury", mk: 2, weight: 15,
            ores: [["columbite", 3], ["tantalite", 3]] },
        { id: "mercury_platinum_deposit", dim: "ad_astra:mercury", mk: 3, weight: 10,
            ores: [["cooperite", 3], ["pyrite", 3], ["laurite", 2], ["sperrylite", 2]] },
        { id: "mercury_thorium_deposit", dim: "ad_astra:mercury", mk: 3, weight: 10,
            ores: [["thorium", 4], ["plutonium", 1]] },
        // Glacio
        { id: "glacio_osmium_deposit", dim: "ad_astra:glacio", mk: 4, weight: 15,
            ores: [["osmiridium", 3], ["iridosmine", 3]] },
        { id: "glacio_platinum_deposit", dim: "ad_astra:glacio", mk: 4, weight: 15,
            ores: [["nickel", 3], ["platinum", 3], ["cooperite", 2], ["palladium", 2]] },
        { id: "glacio_stolzite_deposit", dim: "ad_astra:glacio", mk: 4, weight: 15,
            ores: [["stolzite", 3], ["wulfenite", 3], ["pyrolusite", 2], ["lead", 2]] },
        { id: "glacio_trona_deposit", dim: "ad_astra:glacio", mk: 4, weight: 15,
            ores: [["trona", 3], ["gypsum", 3], ["zeolite", 2], ["sulfur", 2]] },
        { id: "glacio_energetic_deposit", dim: "ad_astra:glacio", mk: 4, weight: 15,
            ores: [["electrotine", 3], ["redstone", 3], ["silver", 2]] },
        { id: "glacio_corundum_deposit", dim: "ad_astra:glacio", mk: 4, weight: 15,
            ores: [["ruby", 3], ["sapphire", 3], ["kyanite", 2], ["quartzite", 2]] },
    ],
};

global.VoidMiner = VoidMiner;
