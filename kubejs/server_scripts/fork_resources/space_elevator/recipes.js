/**
 * Space elevator recipes, all behind doForkResources: the Zenithium tether alloy, the station's blocks, the module
 * items, the planetary samples, both controllers, and the elevator's own recipes (planetary freight, the orbit pump
 * and the planetary siphon). Rates come from constants.js.
 *
 * GT makes Zenithium's forms (ingot, plates, rods, fine wire, frame) and its blast furnace step from the material
 * itself; with the flag off nothing makes Zenithium dust, so those recipes never run.
 */
if (doForkResources) {
    ServerEvents.recipes(event => {
        const id = name => `kubejs:fork_resources/space_elevator/${name}`;
        const gt = event.recipes.gtceu;
        const volts = { iv: GTValues.VA[GTValues.IV], luv: GTValues.VA[GTValues.LuV], zpm: GTValues.VA[GTValues.ZPM] };
        const rates = global.forkresElevatorRates;

        // Zenithium: LuV metals and graphene, blasted by GT at naquadah alloy's heat.
        gt.mixer(id("zenithium_dust"))
            .itemInputs("4x gtceu:naquadah_alloy_dust", "2x gtceu:osmium_dust", "gtceu:europium_dust",
                "2x gtceu:graphene_dust")
            .itemOutputs("9x gtceu:zenithium_dust")
            .circuit(4)
            .duration(30 * 20)
            .EUt(volts.luv);

        // Station blocks, like GT's own casings: plates around a frame of the tier's metal.
        gt.assembler(id("casing"))
            .itemInputs("6x gtceu:osmium_plate", "gtceu:europium_frame")
            .itemOutputs("2x kubejs:space_elevator_casing")
            .circuit(6)
            .duration(50)
            .EUt(volts.luv);
        gt.assembler(id("casing_mk2"))
            .itemInputs("6x gtceu:naquadah_alloy_plate", "gtceu:naquadah_alloy_frame")
            .itemOutputs("2x kubejs:space_elevator_casing_mk2")
            .circuit(6)
            .duration(50)
            .EUt(volts.zpm);
        gt.assembler(id("trim"))
            .itemInputs("4x gtceu:osmium_plate", "8x gtceu:gold_foil", "gtceu:europium_frame")
            .itemOutputs("2x kubejs:space_elevator_trim")
            .circuit(7)
            .duration(50)
            .EUt(volts.luv);
        gt.assembler(id("trim_mk2"))
            .itemInputs("4x gtceu:trinium_plate", "2x gtceu:naquadah_alloy_plate", "gtceu:naquadah_alloy_frame")
            .itemOutputs("2x kubejs:space_elevator_trim_mk2")
            .circuit(7)
            .duration(50)
            .EUt(volts.zpm);
        gt.assembler(id("anchor_casing"))
            .itemInputs("2x gtceu:dense_zenithium_plate", "4x gtceu:zenithium_plate", "gtceu:zenithium_frame")
            .itemOutputs("kubejs:space_elevator_anchor_casing")
            .circuit(6)
            .duration(100)
            .EUt(volts.luv);
        gt.assembler(id("glass"))
            .itemInputs("gtceu:laminated_glass", "4x gtceu:europium_foil")
            .inputFluids("gtceu:polybenzimidazole 144")
            .itemOutputs("2x kubejs:space_elevator_glass")
            .duration(100)
            .EUt(volts.luv);

        // Modules: the freight module moves cargo, the pump module draws gas from orbit.
        gt.assembler(id("freight_module"))
            .itemInputs("2x gtceu:luv_conveyor_module", "2x gtceu:luv_robot_arm", "4x gtceu:long_zenithium_rod",
                "4x gtceu:osmium_plate", "2x #gtceu:circuits/luv")
            .inputFluids("gtceu:soldering_alloy 576")
            .itemOutputs("kubejs:space_elevator_freight_module")
            .duration(30 * 20)
            .EUt(volts.luv);
        gt.assembler(id("pump_module"))
            .itemInputs("2x gtceu:luv_electric_pump", "gtceu:luv_sensor", "16x gtceu:fine_zenithium_wire",
                "4x gtceu:osmium_plate", "2x #gtceu:circuits/luv")
            .inputFluids("gtceu:soldering_alloy 576")
            .itemOutputs("kubejs:space_elevator_pump_module")
            .duration(30 * 20)
            .EUt(volts.luv);

        // Samples: a sealed cell of the planet's own stone. The stone exists only on that planet, so a freight
        // route opens only once you have been there (the Moon, Mars, Venus and Mercury by IV, Glacio by ZPM).
        [
            ["moon", "ad_astra:moon_stone", "ad_astra:moon_sand"],
            ["mars", "ad_astra:mars_stone", "ad_astra:mars_sand"],
            ["venus", "ad_astra:venus_stone", "ad_astra:venus_sand"],
            ["mercury", "ad_astra:mercury_stone", "ad_astra:mercury_cobblestone"],
            ["glacio", "ad_astra:glacio_stone", "ad_astra:permafrost"],
        ].forEach(s => {
            gt.assembler(id(`sample_${s[0]}`))
                .itemInputs("gtceu:fluid_cell", `16x ${s[1]}`, `16x ${s[2]}`)
                .itemOutputs(`kubejs:space_elevator_sample_${s[0]}`)
                .duration(10 * 20)
                .EUt(volts.iv);
        });

        // Controllers: Mk I from LuV parts, Mk II from a Mk I and ZPM parts.
        gt.assembler(id("controller"))
            .itemInputs("gtceu:luv_machine_hull", "4x kubejs:space_elevator_anchor_casing", "2x gtceu:luv_field_generator",
                "2x gtceu:luv_sensor", "2x gtceu:luv_emitter", "16x gtceu:long_zenithium_rod", "4x #gtceu:circuits/luv")
            .inputFluids("gtceu:soldering_alloy 1152")
            .itemOutputs("gtceu:space_elevator")
            .duration(60 * 20)
            .EUt(volts.luv);
        gt.assembler(id("controller_mk2"))
            .itemInputs("gtceu:space_elevator", "gtceu:zpm_machine_hull", "2x gtceu:zpm_field_generator",
                "2x gtceu:zpm_sensor", "2x gtceu:zpm_emitter", "8x gtceu:trinium_plate", "4x #gtceu:circuits/zpm")
            .inputFluids("gtceu:soldering_alloy 2304")
            .itemOutputs("gtceu:space_elevator_mk2")
            .duration(90 * 20)
            .EUt(volts.zpm);

        // Planetary freight: one route per planet. The sample and the module stay in the bus.
        rates.freight.routes.forEach(route => {
            const recipe = gt.space_elevator(id(`freight_${route.planet}`))
                .notConsumable("kubejs:space_elevator_freight_module")
                .notConsumable(`kubejs:space_elevator_sample_${route.planet}`)
                .circuit(route.circuit)
                .inputFluids(`gtceu:rocket_fuel ${rates.freight.fuel}`);
            // One call per output: GT's itemOutputs appends, and a JS array can reach the wrong overload.
            route.ores.forEach(ore => recipe.itemOutputs(`${ore[0]}x gtceu:raw_${ore[1]}`));
            recipe.addDataNumber("forkres_module", 0)
                .addDataNumber("forkres_min_tier", route.tier)
                .addData("forkres_colors", route.colors)
                .duration(rates.freight.seconds * 20)
                .EUt(volts[route.voltage]);
        });

        // Space pump: gases from orbit, picked by circuit.
        rates.pump.sets.forEach(set => {
            const recipe = gt.space_elevator(id(`pump_${set.name}`))
                .notConsumable("kubejs:space_elevator_pump_module")
                .circuit(set.circuit);
            set.fluids.forEach(f => recipe.outputFluids(`${f[0]} ${f[1]}`));
            recipe.addDataNumber("forkres_module", 1)
                .addDataNumber("forkres_min_tier", set.tier)
                .addData("forkres_colors", set.colors)
                .duration(rates.pump.seconds * 20)
                .EUt(volts[set.voltage]);
        });

        // Planetary siphon: the pump module and a planet's sample draw that planet's own fluids.
        rates.siphon.sets.forEach(set => {
            const recipe = gt.space_elevator(id(`siphon_${set.planet}`))
                .notConsumable("kubejs:space_elevator_pump_module")
                .notConsumable(`kubejs:space_elevator_sample_${set.planet}`)
                .circuit(set.circuit);
            set.fluids.forEach(f => recipe.outputFluids(`${f[0]} ${f[1]}`));
            recipe.addDataNumber("forkres_module", 1)
                .addDataNumber("forkres_min_tier", set.tier)
                .addData("forkres_colors", set.colors)
                .duration(rates.siphon.seconds * 20)
                .EUt(volts[set.voltage]);
        });
    });
}
