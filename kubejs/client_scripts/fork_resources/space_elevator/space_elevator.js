/**
 * Space elevator, client side: names that live in lang keys (the Zenithium material, the modifier's messages)
 * and the tooltips that teach what to build, where, and why it isn't running. Kept here instead of the pack's
 * shared lang files, so the lane touches no shared file.
 */
ClientEvents.lang("en_us", event => {
    event.add("material.gtceu.zenithium", "Zenithium");
    event.add("forkres.space_elevator.needs_overworld", "The base station must stand in the Overworld");
    event.add("forkres.space_elevator.needs_mk2", "This route needs a Space Elevator Mk II");
});

ItemEvents.tooltip(event => {
    const gray = text => Text.gray(text);
    const tip = (id, lines) => event.add(id, lines.map(gray));

    const controller = [
        "A base station that sends climber pods up a Zenithium tether.",
        "Put module items in an input bus: each one unlocks its recipe set and adds parallels. They are never used up.",
        "A programmed circuit picks the planet or the gas set.",
        "Runs only in the Overworld.",
    ];
    tip("gtceu:space_elevator", controller.concat(["Mk I: planetary freight to Mars, Venus and Mercury, and the space pump. Up to 8 parallels."]));
    tip("gtceu:space_elevator_mk2", controller.concat(["Mk II: adds the Glacio route. Up to 32 parallels."]));

    tip("kubejs:space_elevator_freight_module", [
        "Space elevator module: planetary freight.",
        "Brings back raw ores from a planet you hold a survey sample for. Burns rocket fuel.",
        "Circuit 1 Mars, 2 Venus, 3 Mercury, 4 Glacio (Mk II). Each module adds 2 parallels.",
    ]);
    tip("kubejs:space_elevator_pump_module", [
        "Space elevator module: space pump.",
        "Circuit 1 helium-3 and helium, 2 deuterium and hydrogen, 3 noble gases. Each module adds 2 parallels.",
    ]);
    [["mars", "Mars"], ["venus", "Venus"], ["mercury", "Mercury"], ["glacio", "Glacio"]].forEach(p => {
        tip(`kubejs:space_elevator_sample_${p[0]}`, [
            `Opens the space elevator's freight route to ${p[1]}. Stays in the input bus.`,
            `Made from ${p[1]}'s own stone, so you have to go there first.`,
        ]);
    });
});
