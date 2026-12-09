/**
 * The star lifter controllers: gtceu:star_lifter (Mk I, UHV) and gtceu:star_lifter_mk2 (Mk II, UEV). Each holds a
 * miniature star in a gyroscope of containment rings (geometry.js) and lifts stellar plasma off it; the programmed
 * circuit picks the depth. It forms only in Mercury orbit. Rates: constants.js. Render: the companion mod's
 * StarLifterRender (fork/mod), drawn while it runs. Screen: the companion mod's StarLifterMachine.
 */
const StarLifterRenders = Java.loadClass("dev.monifork.forkres.client.render.starlifter.StarLifterRenders");
// The controller class gives the star lifter its own screen (live star, depth gauge, yield, containment).
const StarLifterMachine = Java.loadClass("dev.monifork.forkres.machine.starlifter.StarLifterMachine");
const StarLifterModifierFunction = Java.loadClass("com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction");
const StarLifterContentModifier = Java.loadClass("com.gregtechceu.gtceu.api.recipe.content.ContentModifier");
const StarLifterParallelLogic = Java.loadClass("com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic");
const StarLifterPatternError = Java.loadClass("com.gregtechceu.gtceu.api.pattern.error.PatternStringError");

/** Per tier: casing, glass and frame material. Both use omnic matrix coils for the stream nodes. */
const StarLifterParts = {
    1: { casing: "kubejs:star_lifter_casing", glass: "kubejs:star_lifter_glass", frame: "activated_netherite" },
    2: { casing: "kubejs:star_lifter_casing_mk2", glass: "kubejs:star_lifter_glass_mk2", frame: "infinity" },
};

/** True if a level is Mercury orbit. */
const starLifterInOrbit = (level) => level != null && `${level.getDimension()}` == StarLifterConstants.dimension;

/**
 * Recipe modifier: refuses depths deeper than this tier reaches, then runs as many parallels as the tier has and
 * the hatches allow. GT's overclock runs after it.
 */
const starLifterModifier = (tier) => (machine, recipe) => {
    const minTier = recipe.data.contains("forkres_min_tier") ? recipe.data.getInt("forkres_min_tier") : 1;
    if (minTier > tier) {
        return StarLifterModifierFunction.cancel(Text.translatable("forkres.star_lifter.needs_mk2"));
    }
    const parallels = StarLifterParallelLogic.getParallelAmount(machine, recipe, StarLifterConstants.tiers[tier].parallels);
    if (parallels <= 1) return StarLifterModifierFunction.IDENTITY;
    return StarLifterModifierFunction.builder()
        .modifyAllContents(StarLifterContentModifier.multiplier(parallels))
        .eutMultiplier(parallels)
        .parallels(parallels)
        .build();
};

GTCEuStartupEvents.registry("gtceu:machine", event => {
    // EMI: each star lifter recipe says which depth it lifts from and which tier it needs. GregTech draws the
    // Mercury orbit marker at the bottom right of the page, so these lines stay short and an empty last line
    // leaves the marker a row to itself.
    GTRecipeTypes.get("star_lifter")
        .addDataInfo(data => LocalizationUtils.format(`forkres.star_lifter.emi.depth.${data.getInt("forkres_depth")}`))
        .addDataInfo(data => LocalizationUtils.format(data.getInt("forkres_min_tier") >= 2 ?
            "forkres.star_lifter.emi.needs_mk2" : "forkres.star_lifter.emi.needs_mk1"))
        .addDataInfo(data => "");

    [1, 2].forEach(tier => {
        const t = StarLifterConstants.tiers[tier];
        const parts = StarLifterParts[tier];
        const layout = StarLifterGeometry.layout(tier);
        const depthNames = Object.keys(StarLifterConstants.depths)
            .filter(d => StarLifterConstants.depths[d].depth <= t.maxDepth)
            .map(d => `${StarLifterConstants.depths[d].circuit}: ${StarLifterConstants.depths[d].name}`)
            .join(", ");

        event.create(t.id, "multiblock")
            .machine(holder => new StarLifterMachine(holder, tier))
            .langValue(t.name)
            .rotationState(RotationState.NON_Y_AXIS)
            .recipeTypes("star_lifter")
            .recipeModifiers([starLifterModifier(tier), GTRecipeModifiers.OC_NON_PERFECT_SUBTICK])
            .appearanceBlock(() => Block.getBlock(parts.casing))
            .tooltips(
                Text.translatable("forkres.star_lifter.tooltip.what"),
                Text.translatable("forkres.star_lifter.tooltip.where").red(),
                Text.translatable("forkres.star_lifter.tooltip.depths", depthNames),
                Text.translatable("forkres.star_lifter.tooltip.parallels", `${t.parallels}`),
                Text.translatable("forkres.star_lifter.tooltip.fluid"))
            .additionalDisplay((controller, list) => {
                const level = controller.self().getLevel();
                if (!starLifterInOrbit(level)) {
                    list.add(Text.translatable("forkres.star_lifter.display.not_in_orbit",
                        level == null ? "?" : `${level.getDimension()}`).red());
                } else if (controller.isFormed()) {
                    list.add(Text.translatable("forkres.star_lifter.display.depths", depthNames).gray());
                }
            })
            .pattern(definition => {
                const controllerBlock = Predicates.blocks(definition.get());
                const pattern = FactoryBlockPattern.start();
                layout.aisles.forEach(rows => pattern.aisle(rows));
                return pattern
                    // The controller only matches in Mercury orbit; elsewhere the structure never forms and the
                    // controller's screen says why (additionalDisplay above). Real checks run on the server only;
                    // a client-side level is GT's EMI preview (LDLib's DummyWorld), which must form, or clicking a
                    // block in the preview crashes the client (null predicateMap in PatternPreviewWidget).
                    .where("@", Predicates.controller(Predicates.custom(state => {
                        if (!controllerBlock.test(state)) return false;
                        if (state.getWorld().isClientSide()) return true;
                        if (starLifterInOrbit(state.getWorld())) return true;
                        state.setError(new StarLifterPatternError("forkres.star_lifter.display.needs_orbit"));
                        return false;
                    }, controllerBlock.common.get(0).candidates)))
                    .where("C", Predicates.blocks(parts.casing).setMinGlobalLimited(Math.floor(layout.baseCells * 0.6))
                        .or(Predicates.abilities(PartAbility.INPUT_ENERGY)
                            .setMinGlobalLimited(1)
                            .setMaxGlobalLimited(4)
                            .setPreviewCount(2))
                        .or(Predicates.abilities(PartAbility.INPUT_LASER).setMaxGlobalLimited(1))
                        .or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(1).setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.IMPORT_ITEMS)
                            .setMinGlobalLimited(1)
                            .setMaxGlobalLimited(2)
                            .setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.MAINTENANCE).setExactLimit(1)))
                    .where("R", Predicates.blocks(parts.casing))
                    .where("K", Predicates.blocks("kubejs:omnic_matrix_coil_block"))
                    .where("G", Predicates.blocks(parts.glass))
                    .where("F", Predicates.frames(GTMaterials.get(parts.frame)))
                    .where(" ", Predicates.air())
                    .where("#", Predicates.any())
                    .build();
            })
            .model(GTMachineModels.createWorkableCasingMachineModel(ForkRes.casingTexture(parts.casing.split(":")[1]),
                GTCEu.id("block/multiblock/fusion_reactor"))
                ["andThen(java.util.function.Consumer)"](b => b.addDynamicRenderer(() => StarLifterRenders.star(tier,
                    layout.anchor.x, layout.anchor.y, layout.anchor.z, layout.ringRadius))));
    });
});
