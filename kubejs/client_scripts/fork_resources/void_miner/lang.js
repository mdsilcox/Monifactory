/**
 * The void miner's English text, kept here rather than in the shared lang files so the resource system lanes never
 * edit the same file. Machine and block names come from langValue and displayName in the startup script; deposit
 * names follow VoidMiner.DEPOSITS (server_scripts/fork_resources/void_miner/constants.js), keyed by deposit id.
 */
const VoidMinerLang = {
    /** Deposit names, also used by GT's bedrock ore page in EMI (gtceu.jei.bedrock_ore.<id>), with the Mk they need. */
    DEPOSITS: {
        overworld_iron_deposit: ["Iron Deposit", "I"],
        overworld_copper_deposit: ["Copper Deposit", "I"],
        overworld_tin_deposit: ["Tin Deposit", "I"],
        overworld_carbon_deposit: ["Carbon Deposit", "I"],
        overworld_redstone_deposit: ["Redstone Deposit", "I"],
        overworld_nickel_deposit: ["Nickel Deposit", "I"],
        overworld_lapis_deposit: ["Lapis Deposit", "I"],
        overworld_uranium_deposit: ["Uranium Deposit", "I"],
        overworld_rare_earth_deposit: ["Rare Earth Deposit", "I"],
        nether_quartz_deposit: ["Quartz Deposit", "I"],
        nether_sulfur_deposit: ["Sulfur Deposit", "I"],
        nether_saltpeter_deposit: ["Saltpeter Deposit", "I"],
        nether_manganese_deposit: ["Manganese Deposit", "I"],
        nether_beryllium_deposit: ["Beryllium Deposit", "I"],
        nether_molybdenum_deposit: ["Molybdenum Deposit", "I"],
        nether_topaz_deposit: ["Topaz Deposit", "I"],
        end_bauxite_deposit: ["Bauxite Deposit", "I"],
        end_magnesite_deposit: ["Magnesite Deposit", "I"],
        end_pitchblende_deposit: ["Pitchblende Deposit", "I"],
        end_platinum_deposit: ["Sheldonite Deposit", "I"],
        end_purpurite_deposit: ["Purpurite Deposit", "I"],
        end_tungsten_deposit: ["Tungsten Deposit", "II"],
        moon_ilmenite_deposit: ["Ilmenite Deposit", "I"],
        moon_olivine_deposit: ["Olivine Deposit", "I"],
        moon_fluorite_deposit: ["Fluorite Deposit", "I"],
        moon_crystal_deposit: ["Crystal Deposit", "I"],
        moon_manganese_deposit: ["Manganese Deposit", "I"],
        mars_tungsten_deposit: ["Wolframite Deposit", "II"],
        mars_copper_deposit: ["Copper Deposit", "II"],
        mars_zinc_deposit: ["Zinc Deposit", "II"],
        mars_arsenic_deposit: ["Arsenic Deposit", "II"],
        mars_gallium_deposit: ["Gallium Deposit", "II"],
        mars_uranium_deposit: ["Carnotite Deposit", "II"],
        mars_borax_deposit: ["Borax Deposit", "II"],
        venus_tungsten_deposit: ["Tungstate Deposit", "II"],
        venus_rare_earth_deposit: ["Rare Earth Deposit", "II"],
        venus_copper_deposit: ["Rhodium Copper Deposit", "II"],
        venus_garnet_deposit: ["Garnet Deposit", "II"],
        venus_lithium_deposit: ["Lithium Deposit", "II"],
        mercury_silver_deposit: ["Silver Deposit", "II"],
        mercury_cinnabar_deposit: ["Cinnabar Deposit", "II"],
        mercury_emerald_deposit: ["Emerald Deposit", "II"],
        mercury_coltan_deposit: ["Coltan Deposit", "II"],
        mercury_platinum_deposit: ["Platinum Group Deposit", "III"],
        mercury_thorium_deposit: ["Thorium Deposit", "III"],
        glacio_osmium_deposit: ["Osmium Deposit", "IV"],
        glacio_platinum_deposit: ["Platinum Deposit", "IV"],
        glacio_stolzite_deposit: ["Stolzite Deposit", "IV"],
        glacio_trona_deposit: ["Trona Deposit", "IV"],
        glacio_energetic_deposit: ["Energetic Deposit", "IV"],
        glacio_corundum_deposit: ["Corundum Deposit", "IV"],
    },
};

ClientEvents.lang("en_us", event => {
    const add = (key, text) => event.add(key, text);

    add("gtceu.void_miner", "Void Mining");

    // Controller tooltips, shared by the four Mks, plus one line each for what that Mk opens.
    add("forkres.void_miner.tooltip.what", "§7Drills into the void below the world and pulls up the §6bedrock ore deposit§7 of the chunk it stands in, as raw ore. Never runs a deposit dry.");
    add("forkres.void_miner.tooltip.where", "§7Find a deposit with a §bProspector (HV)§7 in bedrock ore mode (§fShift right click§7 to switch modes). Needs drilling fluid and power of the deposit's tier.");
    add("forkres.void_miner.tooltip.mk1", "§7Mines §fMk I§7 deposits (most of the Overworld, Nether, End and Moon). §fUp to 1 parallel§7, 2 energy hatches.");
    add("forkres.void_miner.tooltip.mk2", "§7Mines §fMk I and II§7 deposits (adds tungsten in the End, and Mars, Venus and Mercury). §fUp to 2 parallels§7, 2 energy hatches.");
    add("forkres.void_miner.tooltip.mk3", "§7Mines §fMk I to III§7 deposits (adds Mercury's platinum group and thorium). §fUp to 4 parallels§7, 4 energy hatches.");
    add("forkres.void_miner.tooltip.mk4", "§7Mines §fevery§7 deposit (adds Glacio). §fUp to 8 parallels§7, 4 energy hatches.");
    add("forkres.void_miner.tooltip.boost", "§7Programmed circuit picks the boosters: §f1§7 none, §f2§7 Gelid Cryotheum (x1.5 ore), §f3§7 Void Drill Head (x2), §f4§7 both (x3).");

    add("forkres.void_miner.drill_head.tooltip", "Boosts a void miner on circuit 3 or 4. Wears out now and then.");

    // EMI lines on the run mode recipes (startup script, addDataInfo).
    add("forkres.void_miner.emi.output", "Output: raw ores of the chunk's deposit");
    add("forkres.void_miner.emi.boost", "Ore per run: %s of base");
    add("forkres.void_miner.emi.power", "Power: 1A of the deposit's tier per parallel");

    // Why it idles (recipe modifier) and what it sees (controller screen), from logic.js.
    add("forkres.void_miner.fail.no_deposit", "No bedrock ore deposit in this chunk");
    add("forkres.void_miner.fail.needs_mk", "%s needs a Void Miner Mk %s or better");
    add("forkres.void_miner.fail.needs_voltage", "Needs a %s energy hatch for this deposit");
    add("forkres.void_miner.display.no_deposit", "No deposit in chunk %s, %s");
    add("forkres.void_miner.display.no_deposit_hint", "Prospect for one (HV Prospector, bedrock ore mode) and build there");
    add("forkres.void_miner.display.deposit", "Deposit: %s (Mk %s) in chunk %s, %s");
    add("forkres.void_miner.display.ore", "  %s: %s%%");
    add("forkres.void_miner.display.yield", "Yield: %s%% of full output");
    add("forkres.void_miner.display.needs_mk", "This deposit needs a Mk %s void miner");
    add("forkres.void_miner.display.parallels", "Up to %s parallels, 1A of %s each");

    Object.keys(VoidMinerLang.DEPOSITS).forEach(id => {
        const d = VoidMinerLang.DEPOSITS[id];
        add(`forkres.void_miner.deposit.${id}`, d[0]);
        add(`gtceu.jei.bedrock_ore.${id}`, `${d[0]} (Void Miner Mk ${d[1]})`);
    });
});
