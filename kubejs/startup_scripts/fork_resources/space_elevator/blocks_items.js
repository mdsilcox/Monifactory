/**
 * Space elevator: casings, module items and planetary samples.
 *
 * The look is the Lunar Gantry the owner picked in feedback round 1 (2026-12-08): regolith-gray casing, gold-foil
 * trim, a black anchor and dark solar glass (the textures come from fork/tools/draw_textures.py). Mk I is built
 * from osmium casings with gold-foiled trim, Mk II from naquadah alloy casings with trinium trim. Both share the
 * Zenithium tether anchor and the station glass. Registered whatever doForkResources says; the flag gates only
 * recipes and quests. Never remove or rename one of these (deprecation_pipeline.js), and keep the display names
 * apart from the ids.
 */
StartupEvents.registry("block", event => {
    ForkRes.tierCasing(event, "space_elevator_casing", "osmium", "plated", "Osmium Elevator Casing");
    ForkRes.tierCasing(event, "space_elevator_casing_mk2", "naquadah_alloy", "robust", "Naquadah Alloy Elevator Casing");
    ForkRes.tierCasing(event, "space_elevator_trim", "gold", "plated", "Gold-Foiled Elevator Trim");
    ForkRes.tierCasing(event, "space_elevator_trim_mk2", "trinium", "plated", "Trinium Elevator Trim");
    ForkRes.tierCasing(event, "space_elevator_anchor_casing", "zenithium", "sturdy", "Zenithium Tether Anchor");
    ForkRes.tierCasing(event, "space_elevator_glass", "europium", "glass", "Europium Station Glass");
});

StartupEvents.registry("item", event => {
    // Modules sit in the elevator's input bus and are never used up. Each one adds parallels to its recipe set.
    event.create("space_elevator_freight_module")
        .displayName("Planetary Freight Module")
        .texture("kubejs:item/space_elevator/freight_module")
        .maxStackSize(16);
    event.create("space_elevator_pump_module")
        .displayName("Space Pump Module")
        .texture("kubejs:item/space_elevator/pump_module")
        .maxStackSize(16);

    // One sample per planet, made from that planet's own stone, so a freight route or a siphon opens only once you
    // have been there. Never used up by the elevator.
    [
        ["moon", "Lunar"],
        ["mars", "Martian"],
        ["venus", "Venusian"],
        ["mercury", "Mercurian"],
        ["glacio", "Glacian"],
    ].forEach(planet => {
        event.create(`space_elevator_sample_${planet[0]}`)
            .displayName(`${planet[1]} Survey Sample`)
            .texture(`kubejs:item/space_elevator/sample_${planet[0]}`)
            .maxStackSize(16);
    });
});
