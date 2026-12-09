/**
 * Space elevator: Zenithium, the tether material.
 *
 * A LuV alloy of naquadah alloy, osmium, europium and graphene (the mixer recipe is in the server scripts, behind
 * doForkResources). GT makes its forms and the blast furnace and vacuum freezer steps from the flags below.
 *
 * Registered whatever the flag says, like every registration: a material that came and went would take its items
 * out of saved worlds. With the flag off nothing makes the dust, so GT's own recipes for it are dead ends.
 * Decomposition is off, so no GT recipe turns it back into the metals it is made of.
 */
GTCEuStartupEvents.registry("gtceu:material", event => {
    event.create("zenithium")
        .ingot()
        // Silver white, the tether of the Lunar Gantry look the owner picked (feedback round 1, 2026-12-08).
        .color(0xE4E8EC).secondaryColor(0x9AA8B8)
        .iconSet("shiny")
        .components("4x naquadah_alloy", "2x osmium", "1x europium", "2x graphene")
        .blastTemp(7200, "higher", GTValues.VA[GTValues.LuV], 1200)
        .flags(
            GTMaterialFlags.DISABLE_DECOMPOSITION,
            GTMaterialFlags.GENERATE_PLATE,
            GTMaterialFlags.GENERATE_DENSE,
            GTMaterialFlags.GENERATE_ROD,
            GTMaterialFlags.GENERATE_LONG_ROD,
            GTMaterialFlags.GENERATE_FINE_WIRE,
            GTMaterialFlags.GENERATE_FRAME);
});
