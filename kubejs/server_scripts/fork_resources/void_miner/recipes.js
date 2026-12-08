/**
 * Void miner recipes: the run modes, the casings, glass, drill head and the four controllers. All behind
 * doForkResources. Amounts and rates come from constants.js; the deposit reading is in logic.js.
 *
 * No .addMaterialInfo() anywhere: it would give these blocks recycling recipes, and the check harness compares the
 * pack's recycling with the flag off and on.
 */
if (doForkResources) {
    ServerEvents.recipes(event => {
        const gt = event.recipes.gtceu;
        const id = name => `kubejs:fork_resources/void_miner/${name}`;

        // Run modes. The recipe has no outputs of its own: the void miner's modifier fills in the chunk's ores,
        // its power and its parallels each run (logic.js). The circuit picks which boosters it uses.
        Object.keys(VoidMiner.MODES).forEach(n => {
            const mode = VoidMiner.MODES[n];
            const r = gt.void_miner(id(`mode_${n}`))
                .circuit(parseInt(n))
                .inputFluids(`gtceu:drilling_fluid ${VoidMiner.DRILLING_FLUID}`)
                .EUt(GTValues.VA[GTValues.HV])
                .duration(VoidMiner.DURATION)
                .addData("forkres_mode", parseInt(n))
                .addData("forkres_boost", Math.round(mode.boost * 100));
            if (mode.coolant > 0) r.inputFluids(`${VoidMiner.COOLANT} ${mode.coolant}`);
            if (mode.drillHead) r.chancedInput(VoidMiner.DRILL_HEAD, VoidMiner.DRILL_HEAD_WEAR, 0);
        });

        // The drill head booster: a diamond grinding head in a titanium housing.
        gt.assembler(id("void_drill_head"))
            .itemInputs("gtceu:diamond_grinding_head", "4x gtceu:titanium_plate", "2x gtceu:stainless_steel_screw")
            .itemOutputs(VoidMiner.DRILL_HEAD)
            .duration(200)
            .EUt(GTValues.VA[GTValues.HV]);

        // Casings: six plates on a frame, like GT's own. Glass: a pane of GT glass laminated with the tier metal.
        const casings = [
            ["void_miner_casing_mk1", "gtceu:stainless_steel_plate", "gtceu:stainless_steel_frame", GTValues.HV],
            ["void_miner_casing_mk2", "gtceu:tungsten_steel_plate", "gtceu:tungsten_steel_frame", GTValues.EV],
            ["void_miner_casing_mk3", "gtceu:hsss_plate", "gtceu:hsss_frame", GTValues.LuV],
            ["void_miner_casing_mk4", "gtceu:trinium_plate", "gtceu:europium_frame", GTValues.ZPM],
            ["void_miner_accent_mk4", "gtceu:darmstadtium_plate", "gtceu:europium_frame", GTValues.ZPM],
        ];
        casings.forEach(c => {
            gt.assembler(id(c[0]))
                .itemInputs(`6x ${c[1]}`, c[2])
                .itemOutputs(`2x kubejs:${c[0]}`)
                .circuit(6)
                .duration(50)
                .EUt(GTValues.VA[c[3] - 2]);
        });
        const glass = [
            ["void_miner_glass_mk1", "gtceu:tempered_glass", "gtceu:titanium_plate", GTValues.HV],
            ["void_miner_glass_mk2", "gtceu:laminated_glass", "gtceu:tungsten_plate", GTValues.EV],
            ["void_miner_glass_mk3", "gtceu:laminated_glass", "gtceu:osmium_plate", GTValues.LuV],
            ["void_miner_glass_mk4", "gtceu:fusion_glass", "gtceu:naquadria_plate", GTValues.ZPM],
        ];
        glass.forEach(g => {
            gt.assembler(id(g[0]))
                .itemInputs(g[1], `2x ${g[2]}`)
                .itemOutputs(`kubejs:${g[0]}`)
                .duration(100)
                .EUt(GTValues.VA[g[3] - 2]);
        });

        // Controllers: each Mk is built around the one before it, from its own tier's parts.
        event.shaped("gtceu:void_miner_mk1", ["MCM", "PHP", "GDG"], {
            M: "gtceu:hv_electric_motor",
            C: "#gtceu:circuits/hv",
            P: "gtceu:hv_electric_pump",
            H: "gtceu:hv_machine_hull",
            G: "gtceu:stainless_steel_gear",
            D: VoidMiner.DRILL_HEAD,
        }).id(id("controller_mk1"));
        event.shaped("gtceu:void_miner_mk2", ["FCF", "PVP", "GHG"], {
            F: "gtceu:ev_field_generator",
            C: "#gtceu:circuits/ev",
            P: "gtceu:ev_electric_pump",
            V: "gtceu:void_miner_mk1",
            G: "gtceu:tungsten_steel_gear",
            H: "gtceu:ev_machine_hull",
        }).id(id("controller_mk2"));
        event.shaped("gtceu:void_miner_mk3", ["FCF", "SVE", "GHG"], {
            F: "gtceu:luv_field_generator",
            C: "#gtceu:circuits/luv",
            S: "gtceu:luv_sensor",
            E: "gtceu:luv_emitter",
            V: "gtceu:void_miner_mk2",
            G: "gtceu:naquadah_alloy_gear",
            H: "gtceu:luv_machine_hull",
        }).id(id("controller_mk3"));
        event.shaped("gtceu:void_miner_mk4", ["FCF", "SVE", "GHG"], {
            F: "gtceu:zpm_field_generator",
            C: "#gtceu:circuits/zpm",
            S: "gtceu:zpm_sensor",
            E: "gtceu:zpm_emitter",
            V: "gtceu:void_miner_mk3",
            G: "gtceu:trinium_gear",
            H: "gtceu:zpm_machine_hull",
        }).id(id("controller_mk4"));
    });
}
