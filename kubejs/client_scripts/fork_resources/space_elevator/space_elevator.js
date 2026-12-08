/**
 * Space elevator tooltips: what to build, where, and why it isn't running. The text lives in the lane's own lang
 * file, kubejs/assets/forkres_space_elevator/lang/en_us.json, so no shared lang file is touched.
 */
ItemEvents.tooltip(event => {
    const key = k => `forkres.space_elevator.tooltip.${k}`;
    const lines = keys => keys.map(k => Text.translatable(key(k)).gray());
    const controller = ["controller.0", "controller.1", "controller.2", "controller.3"];

    event.add("gtceu:space_elevator", lines(controller.concat(["mk1"])));
    event.add("gtceu:space_elevator_mk2", lines(controller.concat(["mk2"])));
    event.add("kubejs:space_elevator_freight_module", lines(["freight.0", "freight.1", "freight.2"]));
    event.add("kubejs:space_elevator_pump_module", lines(["pump.0", "pump.1"]));
    ["mars", "venus", "mercury", "glacio"].forEach(planet => {
        const name = Text.translatable(`forkres.space_elevator.planet.${planet}`);
        event.add(`kubejs:space_elevator_sample_${planet}`, [
            Text.translatable(key("sample.0"), name).gray(),
            Text.translatable(key("sample.1"), name).gray(),
        ]);
    });
});
