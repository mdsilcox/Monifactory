/**
 * The void miner (spec section 3): Mk I to Mk IV multiblocks that mine the bedrock ore deposit of the chunk they
 * stand in. This file registers what they are made of and the machines; recipes, deposits and the deposit reading
 * are in server_scripts/fork_resources/void_miner, and the rift render in the companion mod
 * (fork/mod, dev.monifork.forkres.client.render.voidminer).
 *
 * Registrations never depend on doForkResources (foundation.md section 5): the flag only takes the recipes and
 * deposits away, so a world keeps its blocks whatever the flag says.
 */
const VoidMinerStartup = {
    Renders: Java.loadClass("dev.monifork.forkres.client.render.voidminer.VoidMinerRenders"),
    ModifierFunction: Java.loadClass("com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction"),
    Localization: Java.loadClass("com.lowdragmc.lowdraglib.utils.LocalizationUtils"),
    // The controller class gives the void miner its own screen (drill, rift, ore per run, boosters, next deposit).
    Machine: Java.loadClass("dev.monifork.forkres.machine.voidminer.VoidMinerMachine"),
    /** GT voltage index of each Mk's tier, for the screen's badge color. */
    TIER_INDEX: { hv: 3, ev: 4, luv: 6, zpm: 7 },

    /** Per Mk: casing, glass and frame material. Rates, parallels and hatch limits are in constants.js. */
    /**
     * Adds one aisle with its rows passed one by one: given a JS array, Rhino picks the wrong aisle overload and the
     * structure never forms. One case per Mk height in shape.js (8, 10, 12, 15 rows).
     */
    aisle: (p, r) => {
        switch (r.length) {
        case 8: return p.aisle(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7]);
        case 10: return p.aisle(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9]);
        case 12: return p.aisle(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], r[10], r[11]);
        case 15: return p.aisle(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], r[10], r[11], r[12],
            r[13], r[14]);
        default: throw new Error(`void miner: no aisle call for ${r.length} rows`);
        }
    },

    MK: {
        1: { casing: "void_miner_casing_mk1", glass: "void_miner_glass_mk1", frame: "titanium" },
        2: { casing: "void_miner_casing_mk2", glass: "void_miner_glass_mk2", frame: "tungsten_steel" },
        3: { casing: "void_miner_casing_mk3", glass: "void_miner_glass_mk3", frame: "naquadah_alloy" },
        4: { casing: "void_miner_casing_mk4", glass: "void_miner_glass_mk4", frame: "europium" },
    },
};

StartupEvents.registry("block", event => {
    // Each Mk is made of its own tier's metals (spec section 3 table): a casing, a laminated glass and, for Mk IV,
    // a darmstadtium trim. Textures are drawn by fork/tools/draw_textures.py.
    ForkRes.tierCasing(event, "void_miner_casing_mk1", "stainless_steel", "plated", "Stainless Void Miner Casing");
    ForkRes.tierCasing(event, "void_miner_glass_mk1", "titanium", "glass", "Titanium Void Miner Glass");
    ForkRes.tierCasing(event, "void_miner_casing_mk2", "tungsten_steel", "robust", "Tungstensteel Void Miner Casing");
    ForkRes.tierCasing(event, "void_miner_glass_mk2", "tungsten", "glass", "Tungsten Void Miner Glass");
    ForkRes.tierCasing(event, "void_miner_casing_mk3", "hsss", "sturdy", "HSS-S Void Miner Casing");
    ForkRes.tierCasing(event, "void_miner_glass_mk3", "osmium", "glass", "Osmium Void Miner Glass");
    ForkRes.tierCasing(event, "void_miner_casing_mk4", "trinium", "robust", "Trinium Void Miner Casing");
    ForkRes.tierCasing(event, "void_miner_glass_mk4", "naquadria", "glass", "Naquadria Void Miner Glass");
    ForkRes.tierCasing(event, "void_miner_accent_mk4", "darmstadtium", "plated", "Darmstadtium Void Miner Trim");
});

StartupEvents.registry("item", event => {
    event.create("void_drill_head")
        .displayName("Void Drill Head")
        .texture("kubejs:item/forkres/void_drill_head")
        .tooltip(Text.translatable("forkres.void_miner.drill_head.tooltip", [`${VoidMiner.DRILL_HEAD_WEAR / 100}`]).gray());
});

GTCEuStartupEvents.registry("gtceu:recipe_type", event => {
    event.create("void_miner")
        .category("multiblock")
        .setEUIO("in")
        // Items: circuit and drill head in, a deposit's raw ores out (up to five). Fluids: drilling fluid, coolant.
        .setMaxIOSize(2, 6, 2, 0)
        .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, FillDirection.LEFT_TO_RIGHT)
        .setSound(GTSoundEntries.MINER);
});

GTCEuStartupEvents.registry("gtceu:machine", event => {
    const S = VoidMinerStartup;
    const L = S.Localization;

    // The run mode recipes have no outputs of their own (the chunk decides), so EMI says what they do. Short lines:
    // the recipe panel doesn't wrap them. No "%" in a line either: GT formats each line once more, and a "%" there
    // turns the line into "Format error".
    GTRecipeTypes.get("void_miner")
        .addDataInfo(data => L.format("forkres.void_miner.emi.output"))
        .addDataInfo(data => L.format("forkres.void_miner.emi.boost", `${data.getInt("forkres_boost") / 100}`, `${VoidMiner.ORES_PER_RUN}`))
        .addDataInfo(data => L.format("forkres.void_miner.emi.power"))
        .addDataInfo(data => L.format("forkres.void_miner.emi.power_tier"));

    [1, 2, 3, 4].forEach(mk => {
        const m = S.MK[mk];
        const rates = VoidMiner.MK[mk];
        const casing = `kubejs:${m.casing}`;
        const size = VoidMinerShape.SIZES[mk];
        // Most of the casing count must be casing, so hatches can't replace the floor.
        const minCasings = Math.floor(VoidMinerShape.count(mk, "C") * 0.6);
        event.create(`void_miner_mk${mk}`, "multiblock")
            .machine(holder => new S.Machine(holder, mk, S.TIER_INDEX[rates.tier]))
            .langValue(`Void Miner Mk ${rates.roman}`)
            // A few short lines, the essentials only (owner feedback): the quest chapter and EMI hold the rest.
            .tooltips(
                Text.translatable("forkres.void_miner.tooltip.what"),
                Text.translatable("forkres.void_miner.tooltip.where"),
                Text.translatable(`forkres.void_miner.tooltip.mk${mk}`, [`${rates.parallels}`, `${rates.energyHatches}`]),
                Text.translatable("forkres.void_miner.tooltip.boost", [2, 3, 4].map(n => `${VoidMiner.MODES[n].boost}`)))
            .rotationState(RotationState.NON_Y_AXIS)
            .recipeTypes("void_miner")
            // The deposit reading lives in a server script (server_scripts/fork_resources/void_miner/logic.js), so
            // /reload retunes it. Until it has loaded the miner simply finds nothing to do.
            .recipeModifiers((machine, recipe) => global.voidMinerModify ? global.voidMinerModify(machine, recipe) : S.ModifierFunction.NULL)
            .additionalDisplay((controller, lines) => {
                if (global.voidMinerDisplay) global.voidMinerDisplay(controller, lines);
            })
            .appearanceBlock(() => Block.getBlock(casing))
            .pattern(definition => {
                const pattern = FactoryBlockPattern.start();
                VoidMinerShape.aisles(mk).forEach(rows => S.aisle(pattern, rows));
                pattern.where("@", Predicates.controller(Predicates.blocks(definition.get())))
                    .where("C", Predicates.blocks(casing).setMinGlobalLimited(minCasings)
                        // Named abilities, not the flag form of autoAbilities (foundation.md section 5).
                        .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(2).setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(2).setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(2).setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.INPUT_ENERGY)
                            .setMinGlobalLimited(1)
                            .setMaxGlobalLimited(rates.energyHatches)
                            .setPreviewCount(1))
                        .or(Predicates.abilities(PartAbility.MAINTENANCE).setExactLimit(1)))
                    .where("G", Predicates.blocks(`kubejs:${m.glass}`))
                    .where("F", Predicates.frames(GTMaterials.get(m.frame)))
                    .where(" ", Predicates.air())
                    .where("#", Predicates.any());
                if (size.accent) pattern.where("A", Predicates.blocks("kubejs:void_miner_accent_mk4"));
                return pattern.build();
            })
            .model(GTMachineModels.createWorkableCasingMachineModel(ForkRes.casingTexture(m.casing),
                GTCEu.id("block/multiblock/large_miner"))
                // The rift fills the chamber (its center is R back and halfway up the chamber); the motes rise up
                // the shaft to the cap.
                ["andThen(java.util.function.Consumer)"](b => b.addDynamicRenderer(() => S.Renders.rift(mk,
                    0, (size.H + 1) / 2, size.R, size.R - 0.5, size.H, size.H + size.S + 2, size.W))));
    });
});
