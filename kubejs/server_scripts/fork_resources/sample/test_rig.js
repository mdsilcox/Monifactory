/**
 * Recipes for the sample render test rig (startup_scripts/fork_resources/sample/test_rig.js). Test instance only.
 * Each recipe makes dusts of three colorful materials, so the vortex's motes and rings show what it makes:
 * cobblestone gives metals, sand gives gems, and gravel shows colors set in recipe data. No power, so a hopper on
 * the input bus is all a test needs.
 */
if (global.forkResDev) {
    ServerEvents.recipes(event => {
        event.recipes.gtceu.forkres_test_rig("kubejs:fork_resources/sample/metals")
            .itemInputs("minecraft:cobblestone")
            .itemOutputs("gtceu:gold_dust", "gtceu:copper_dust", "gtceu:cobalt_dust")
            .duration(200);
        event.recipes.gtceu.forkres_test_rig("kubejs:fork_resources/sample/gems")
            .itemInputs("minecraft:sand")
            .itemOutputs("gtceu:emerald_dust", "gtceu:sapphire_dust", "gtceu:ruby_dust")
            .duration(200);
        // Colors from recipe data instead of the outputs (RecipeColors.DATA_KEY): flint is grey, so magenta, cyan
        // and yellow in the vortex prove the data path. A void miner sets the chunk's ore colors the same way.
        event.recipes.gtceu.forkres_test_rig("kubejs:fork_resources/sample/data_colors")
            .itemInputs("minecraft:gravel")
            .itemOutputs("minecraft:flint")
            .addData("forkres_colors", [0xFF00FF, 0x00FFFF, 0xFFFF00])
            .duration(200);
    });
}
