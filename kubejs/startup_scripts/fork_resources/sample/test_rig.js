/**
 * Sample render test rig: a 5 by 5 by 5 titanium cage whose controller draws the companion mod's sample vortex
 * in the hollow middle while it runs. It proves the pipeline (KubeJS multiblock, tier casing, Java render) and is
 * the template the three systems copy. Registers only in a test instance (ForkRes.dev), never in a real one.
 *
 * It needs no power or maintenance, only an input bus and an output bus, so a test server can build and feed it
 * with commands (fork/test-instance/build-rig.txt) and screenshots need no setup by hand.
 */
if (ForkRes.dev) {
    StartupEvents.registry("block", event => {
        ForkRes.tierCasing(event, "forkres_test_casing", "titanium", "plated", "Test Rig Casing");
        ForkRes.tierCasing(event, "forkres_test_glass", "tungsten_steel", "glass", "Test Rig Glass");
    });

    GTCEuStartupEvents.registry("gtceu:recipe_type", event => {
        event.create("forkres_test_rig")
            .category("multiblock")
            .setEUIO("in")
            .setMaxIOSize(1, 3, 0, 0)
            .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, FillDirection.LEFT_TO_RIGHT)
            .setSound(GTSoundEntries.ARC);
    });

    GTCEuStartupEvents.registry("gtceu:machine", event => {
        const SampleRenders = Java.loadClass("dev.monifork.forkres.client.render.sample.SampleRenders");
        const casing = "kubejs:forkres_test_casing";
        // Two controllers for the same cage, so the effect can be compared at its lowest and highest tier.
        [["forkres_test_rig", 1, "Render Test Rig"], ["forkres_test_rig_mk4", 4, "Render Test Rig Mk4"]].forEach(rig => {
            const id = rig[0];
            const tier = rig[1];
            event.create(id, "multiblock")
                // langValue feeds KubeJS's generated lang, so the controller has a name without a shared lang file.
                .langValue(rig[2])
                .rotationState(RotationState.NON_Y_AXIS)
                .recipeTypes("forkres_test_rig")
                .recipeModifiers([])
                .appearanceBlock(() => Block.getBlock(casing))
                // Aisles run from the back to the front (start() is LEFT, UP, FRONT), so the controller's aisle is
                // last; in each aisle the first string is the bottom row.
                .pattern(definition => FactoryBlockPattern.start()
                    .aisle("CCCCC", "FGGGF", "FGGGF", "FGGGF", "CCCCC")
                    .aisle("CCCCC", "G   G", "G   G", "G   G", "CCCCC")
                    .aisle("CCCCC", "G   G", "G   G", "G   G", "CCCCC")
                    .aisle("CCCCC", "G   G", "G   G", "G   G", "CCCCC")
                    .aisle("CC@CC", "FGGGF", "FGGGF", "FGGGF", "CCCCC")
                    .where("@", Predicates.controller(Predicates.blocks(definition.get())))
                    .where("C", Predicates.blocks(casing).setMinGlobalLimited(30)
                        // Item buses only: no energy hatch, no maintenance hatch. Named abilities, not the flag form
                        // of autoAbilities: Rhino picks its varargs overload and passes the flags as recipe types.
                        .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.EXPORT_ITEMS).setPreviewCount(1)))
                    .where("G", Predicates.blocks("kubejs:forkres_test_glass"))
                    .where("F", Predicates.frames(GTMaterials.Titanium))
                    .where(" ", Predicates.air())
                    .build())
                .model(GTMachineModels.createWorkableCasingMachineModel(ForkRes.casingTexture("forkres_test_casing"),
                    GTCEu.id("block/multiblock/fusion_reactor"))
                    // The vortex sits in the middle of the hollow: 2 up and 2 back from the controller.
                    ["andThen(java.util.function.Consumer)"](b => b.addDynamicRenderer(() => SampleRenders.vortex(tier, 0, 2, 2, 0.5))));
        });
    });
}
