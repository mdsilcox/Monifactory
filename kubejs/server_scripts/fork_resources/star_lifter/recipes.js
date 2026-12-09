/**
 * Star lifter recipes, all behind doForkResources: lifting stellar plasma (one recipe per depth, Mercury orbit
 * only), separating each plasma in a centrifuge (circuit 1 its bulk elements, 2 its plasmas and rare outputs), the
 * containment fluid, and the casings, glass and controllers. Every rate comes from
 * startup_scripts/fork_resources/star_lifter/constants.js (global.starLifter).
 *
 * Recipe data read elsewhere: forkres_depth (render and EMI), forkres_min_tier (the controllers' recipe modifier
 * refuses the deep layer on a Mk I), forkres_colors (the render's star, corona and stream colors).
 */
if (doForkResources) {
    ServerEvents.recipes(event => {
        const SL = global.starLifter;
        const TIER_NAMES = ["ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "uhv", "uev", "uiv", "uxv", "opv", "max"];
        const va = (voltage) => GTValues.VA[TIER_NAMES.indexOf(voltage)];
        const id = (name) => `kubejs:fork_resources/star_lifter/${name}`;

        // Lifting: containment fluid in, one depth's stellar plasma out.
        Object.keys(SL.depths).forEach(depth => {
            const d = SL.depths[depth];
            event.recipes.gtceu.star_lifter(id(depth))
                .circuit(d.circuit)
                .inputFluids(`kubejs:stellar_containment_fluid ${d.containment}`)
                .outputFluids(`kubejs:stellar_plasma_${depth} ${d.plasma}`)
                .duration(d.duration)
                .EUt(va(d.voltage), d.amps)
                .dimension(SL.dimension)
                .addDataNumber("forkres_depth", d.depth)
                .addDataNumber("forkres_min_tier", d.minTier)
                .addData("forkres_colors", d.colors);
        });

        // Separation: 1000 mB of plasma into one fraction of its layer (bulk or rare), picked by circuit.
        Object.keys(SL.depths).forEach(depth => {
            Object.keys(SL.separation[depth]).forEach(fraction => {
                const s = SL.separation[depth][fraction];
                const recipe = event.recipes.gtceu.centrifuge(id(`separate_${depth}_${fraction}`))
                    .circuit(s.circuit)
                    .inputFluids(`kubejs:stellar_plasma_${depth} 1000`)
                    .duration(SL.separation.duration)
                    .EUt(va(SL.separation.voltage));
                s.items.forEach(out => {
                    if (out[2] >= 10000) recipe.itemOutputs(`${out[1]}x ${out[0]}`);
                    else recipe.chancedOutput(`${out[1]}x ${out[0]}`, out[2], 0);
                });
                if (s.fluids.length > 0) recipe.outputFluids(s.fluids.map(f => `${f[0]} ${f[1]}`));
            });
        });

        event.recipes.gtceu.mixer(id("containment_fluid"))
            .itemInputs(SL.containment.items)
            .inputFluids(SL.containment.fluids.map(f => `${f[0]} ${f[1]}`))
            .outputFluids(`kubejs:stellar_containment_fluid ${SL.containment.output}`)
            .duration(SL.containment.duration)
            .EUt(va(SL.containment.voltage));

        // Casings and glass: Mk I activated netherite, Mk II infinity.
        event.recipes.gtceu.assembler(id("casing"))
            .itemInputs("6x gtceu:activated_netherite_plate", "gtceu:activated_netherite_frame")
            .circuit(6)
            .itemOutputs("2x kubejs:star_lifter_casing")
            .duration(50)
            .EUt(va("uv"));
        event.recipes.gtceu.assembler(id("glass"))
            .itemInputs("2x gtceu:fusion_glass", "4x gtceu:activated_netherite_plate")
            .circuit(6)
            .itemOutputs("2x kubejs:star_lifter_glass")
            .duration(50)
            .EUt(va("uv"));
        event.recipes.gtceu.assembler(id("casing_mk2"))
            .itemInputs("6x gtceu:infinity_plate", "gtceu:infinity_frame")
            .circuit(6)
            .itemOutputs("2x kubejs:star_lifter_casing_mk2")
            .duration(50)
            .EUt(va("uhv"));
        event.recipes.gtceu.assembler(id("glass_mk2"))
            .itemInputs("2x gtceu:fusion_glass", "4x gtceu:infinity_plate")
            .circuit(6)
            .itemOutputs("2x kubejs:star_lifter_glass_mk2")
            .duration(50)
            .EUt(va("uhv"));

        // Controllers.
        event.recipes.gtceu.assembly_line(id("controller"))
            .itemInputs("gtceu:uhv_machine_hull", "4x #gtceu:circuits/uhv", "4x gtceu:uhv_field_generator",
                "4x gtceu:uhv_emitter", "4x gtceu:uhv_sensor", "4x gtceu:uhv_electric_pump",
                "8x gtceu:double_activated_netherite_plate", "4x kubejs:omnic_matrix_coil_block")
            .inputFluids("gtceu:living_soldering_alloy 2304", "gtceu:omnium 576")
            .itemOutputs("gtceu:star_lifter")
            .duration(1200)
            .EUt(va("uhv"))
            .stationResearch(b => b
                .researchStack("kubejs:omnic_matrix_coil_block")
                .CWUt(128, 512000)
                .EUt(va("uhv")));
        event.recipes.gtceu.assembly_line(id("controller_mk2"))
            .itemInputs("gtceu:star_lifter", "gtceu:uev_machine_hull", "4x #gtceu:circuits/uev",
                "4x gtceu:uev_field_generator", "4x gtceu:uev_emitter", "4x gtceu:uev_sensor",
                "4x gtceu:uev_electric_pump", "8x gtceu:double_infinity_plate", "8x kubejs:omnic_matrix_coil_block")
            .inputFluids("gtceu:living_soldering_alloy 4608", "gtceu:infinity 1152")
            .itemOutputs("gtceu:star_lifter_mk2")
            .duration(1200)
            .EUt(va("uev"))
            .stationResearch(b => b
                .researchStack("gtceu:star_lifter")
                .CWUt(160, 640000)
                .EUt(va("uev")));
    });
}
