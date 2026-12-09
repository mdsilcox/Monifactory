/**
 * Space elevator: the recipe type, the recipe modifier and the two controllers (Mk I at LuV, Mk II at ZPM).
 *
 * The base station is the Lunar Gantry (geometry.js): a round walled pad, with pillars and halos bracing a
 * Zenithium tether. Module items in an input bus pick which recipe sets run and how many in parallel; a programmed
 * circuit picks the recipe. The companion mod draws the tether on into the sky, climber pods riding it while it runs
 * and the station's module rings. The controller's screen is the companion mod's SpaceElevatorMachine.
 *
 * Rates and parallels live in kubejs/server_scripts/fork_resources/space_elevator/constants.js.
 */
const SEModifierFunction = Java.loadClass("com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction");
const SEContentModifier = Java.loadClass("com.gregtechceu.gtceu.api.recipe.content.ContentModifier");
const SEParallelLogic = Java.loadClass("com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic");
const SEMultiblockController = Java.loadClass("com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine");
const SEIO = Java.loadClass("com.gregtechceu.gtceu.api.capability.recipe.IO");
const SEItemCap = Java.loadClass("com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability");

/** Module item per recipe set; the recipe's "forkres_module" data number indexes this list. */
global.forkresElevatorModules = ["kubejs:space_elevator_freight_module", "kubejs:space_elevator_pump_module"];

/** Elevator tier (1 or 2) from its controller id. */
global.forkresElevatorTier = machine => String(machine.getDefinition().getId().getPath()).endsWith("_mk2") ? 2 : 1;

/** How many of an item sit in the machine's item input buses. */
global.forkresElevatorCount = (machine, itemId) => {
    let total = 0;
    let handlers = machine.getCapabilitiesFlat(SEIO.IN, SEItemCap.CAP);
    for (let i = 0; i < handlers.size(); i++) {
        let contents = handlers.get(i).getContents();
        for (let j = 0; j < contents.size(); j++) {
            let stack = contents.get(j);
            if (stack != null && !stack.isEmpty() && String(stack.getId()) == itemId) {
                total += stack.getCount();
            }
        }
    }
    return total;
};

/**
 * Most parallels the machine may run for a recipe: modules of the recipe's set times the parallels each adds,
 * capped by the elevator's tier. Constants come from the server script, so /reload retunes them.
 */
global.forkresElevatorMaxParallel = (machine, recipe) => {
    const rates = global.forkresElevatorRates;
    if (!rates) return 1;
    const tier = global.forkresElevatorTier(machine);
    const module = global.forkresElevatorModules[recipe.data.getInt("forkres_module")];
    const modules = global.forkresElevatorCount(machine, module);
    return Math.max(1, Math.min(modules * rates.parallelsPerModule, rates.maxParallels[tier]));
};

/**
 * Recipe modifier: refuses to run outside the Overworld or above the elevator's tier (with a reason in the GUI), then
 * runs as many parallels as the modules allow and the inputs can feed. Placed before the overclock modifier.
 */
global.forkresElevatorModifier = (machine, recipe) => {
    // Declared up front: Rhino rejects a let or const declared inside try in a callback it runs many times.
    let dimension, parallels;
    if (!(machine instanceof SEMultiblockController) || !machine.isFormed()) return SEModifierFunction.IDENTITY;
    // A script error here would crash the server from the machine's tick, so it refuses the recipe instead.
    try {
        // The base station belongs on the ground: it forms anywhere, but runs only in the Overworld.
        // KubeJS exposes the level's dimension as a property (it shadows Level.dimension()), so read that.
        dimension = String(machine.getLevel().dimension);
        if (dimension != "minecraft:overworld" && !dimension.endsWith("/ minecraft:overworld]")) {
            return SEModifierFunction.cancel(Text.translatable("forkres.space_elevator.needs_overworld"));
        }
        if (recipe.data.getInt("forkres_min_tier") > global.forkresElevatorTier(machine)) {
            return SEModifierFunction.cancel(Text.translatable("forkres.space_elevator.needs_mk2"));
        }
        parallels = SEParallelLogic.getParallelAmount(machine, recipe,
            global.forkresElevatorMaxParallel(machine, recipe));
        if (parallels <= 1) return SEModifierFunction.IDENTITY;
        return SEModifierFunction.builder()
            .modifyAllContents(SEContentModifier.multiplier(parallels))
            .eutMultiplier(parallels)
            .parallels(parallels)
            .build();
    } catch (e) {
        console.error(`Space elevator recipe modifier failed, recipe refused: ${e}`);
        return SEModifierFunction.cancel(Text.of("Space elevator script error, see the KubeJS log"));
    }
};

GTCEuStartupEvents.registry("gtceu:recipe_type", event => {
    event.create("space_elevator")
        .category("multiblock")
        .setEUIO("in")
        .setMaxIOSize(3, 12, 1, 6)
        .setSlotOverlay(false, false, GuiTextures.MOLECULAR_OVERLAY_1)
        .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW_MULTIPLE, FillDirection.DOWN_TO_UP)
        .setSound(GTSoundEntries.ELECTROLYZER);
});

GTCEuStartupEvents.registry("gtceu:machine", event => {
    const Renders = Java.loadClass("dev.monifork.forkres.client.render.elevator.SpaceElevatorRenders");
    // The controller's screen: a tether view, the cargo and the modules, with GT's own text one tab away.
    const ElevatorMachine = Java.loadClass("dev.monifork.forkres.machine.elevator.SpaceElevatorMachine");

    // The Lunar Gantry (geometry.js): Mk I in osmium, Mk II in naquadah alloy. Both stand on gray steel pillars (the
    // owner's palette; ruridit and iridium frames render teal) and share the anchor, the glass and the tether.
    [
        {
            id: "space_elevator", tier: 1, name: "Space Elevator",
            casing: "kubejs:space_elevator_casing", trim: "kubejs:space_elevator_trim", pillar: GTMaterials.Steel,
        },
        {
            id: "space_elevator_mk2", tier: 2, name: "Space Elevator Mk II",
            casing: "kubejs:space_elevator_casing_mk2", trim: "kubejs:space_elevator_trim_mk2",
            pillar: GTMaterials.Steel,
        },
    ].forEach(spec => {
        const casingId = spec.casing.split(":")[1];
        const layout = SpaceElevatorGeometry.layout(spec.tier);
        event.create(spec.id, "multiblock")
            .langValue(spec.name)
            .machine(holder => new ElevatorMachine(holder))
            .rotationState(RotationState.NON_Y_AXIS)
            // The tether always points up: no tipping the controller over with a wrench.
            .allowExtendedFacing(false)
            .allowFlip(false)
            .recipeTypes("space_elevator")
            .recipeModifiers([
                (machine, recipe) => global.forkresElevatorModifier(machine, recipe),
                GTRecipeModifiers.OC_NON_PERFECT_SUBTICK,
            ])
            .appearanceBlock(() => Block.getBlock(spec.casing))
            .pattern(definition => {
                const pattern = FactoryBlockPattern.start();
                layout.aisles.forEach(rows => pattern.aisle(rows));
                return pattern
                    .where("@", Predicates.controller(Predicates.blocks(definition.get())))
                    .where("C", Predicates.blocks(spec.casing).setMinGlobalLimited(layout.minCasings)
                        .or(Predicates.autoAbilities(definition.getRecipeTypes()))
                        .or(Predicates.abilities(PartAbility.MAINTENANCE).setExactLimit(1)))
                    .where("S", Predicates.blocks(spec.casing))
                    .where("X", Predicates.blocks(spec.trim))
                    .where("A", Predicates.blocks("kubejs:space_elevator_anchor_casing"))
                    .where("G", Predicates.blocks("kubejs:space_elevator_glass"))
                    .where("T", Predicates.frames(GTMaterials.get("zenithium")))
                    .where("F", Predicates.frames(spec.pillar))
                    .where("#", Predicates.any())
                    .build();
            })
            .model(GTMachineModels.createWorkableCasingMachineModel(ForkRes.casingTexture(casingId),
                GTCEu.id("block/multiblock/fusion_reactor"))
                // The render's anchor is the tether's foot: the middle of the pad, level with the controller.
                ["andThen(java.util.function.Consumer)"](b => b.addDynamicRenderer(() =>
                    Renders.elevator(spec.tier, layout.anchor.x, layout.anchor.y, layout.anchor.z, layout.columnTop))));
    });
});
