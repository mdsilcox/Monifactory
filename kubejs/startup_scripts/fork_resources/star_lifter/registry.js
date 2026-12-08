/**
 * Star lifter registrations other than the controllers (machines.js): its tier casings and glass, the containment
 * fluid and the three stellar plasmas, the recipe type, and the EMI marker for Mercury orbit.
 * Like every registration, none of this depends on doForkResources (foundation.md, section 5).
 */

StartupEvents.registry("block", event => {
    // Mk I is built from activated netherite, Mk II from infinity (spec 5). Textures: fork/tools/casings.json.
    ForkRes.tierCasing(event, "star_lifter_casing", "activated_netherite", "robust", "Activated Netherite Stellar Casing");
    ForkRes.tierCasing(event, "star_lifter_glass", "activated_netherite", "glass", "Activated Netherite Containment Glass");
    ForkRes.tierCasing(event, "star_lifter_casing_mk2", "infinity", "sturdy", "Infinity Stellar Casing");
    ForkRes.tierCasing(event, "star_lifter_glass_mk2", "infinity", "glass", "Infinity Containment Glass");
});

StartupEvents.registry("fluid", event => {
    // GT's own fluid textures, tinted. KubeJS fluids rather than GT materials, so they add no generated recipes.
    event.create("stellar_containment_fluid")
        .displayName("Stellar Containment Fluid")
        .thinTexture(0x3FD9FF)
        .bucketColor(0x3FD9FF)
        .temperature(4);
    const plasmaColors = { shallow: 0xFFE38A, middle: 0xFF7A2E, deep: 0x8FB0FF };
    Object.keys(StarLifterConstants.depths).forEach(depth => {
        const d = StarLifterConstants.depths[depth];
        event.create(`stellar_plasma_${depth}`)
            .displayName(`${d.name} Stellar Plasma`)
            .stillTexture("gtceu:block/material_sets/dull/plasma")
            .flowingTexture("gtceu:block/material_sets/dull/plasma")
            .color(plasmaColors[depth])
            .bucketColor(plasmaColors[depth])
            .temperature(10000 * d.depth)
            .gaseous();
    });
});

GTCEuStartupEvents.registry("gtceu:dimension_marker", event => {
    // GregTech shows this marker on recipes that only run in Mercury orbit. The pack had none for orbits.
    event.create(StarLifterConstants.dimension)
        .iconSupplier(() => Item.of("ad_astra:mercury_globe").getItem())
        .tier(0)
        .overrideName("Mercury Orbit");
});

GTCEuStartupEvents.registry("gtceu:recipe_type", event => {
    event.create("star_lifter")
        .category("multiblock")
        .setEUIO("in")
        .setMaxIOSize(1, 0, 1, 1)
        .setProgressBar(GuiTextures.PROGRESS_BAR_FUSION, FillDirection.LEFT_TO_RIGHT)
        .setSound(GTSoundEntries.ARC);
});
