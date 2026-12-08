// priority: -10000
/**
 * Check harness dump, copied into server_scripts by fork/resource-checks/run.sh on a throwaway server only.
 * Writes, under kubejs/forkres_dump/:
 *   recipe_dump.json  every recipe at the end of the KubeJS recipe event (format of progression/tools/zz_recipe_dump.js)
 *   vein_dump.json    GT ore veins (format of progression/tools/zz_vein_dump.js), for tiers.py
 *   world_dump.json   bedrock ore deposits, bedrock fluid veins, the bedrock config and casing material colors
 * then a done marker, which the harness waits for.
 */
const ForkResDumpJava = {
    JsonArray: Java.loadClass("com.google.gson.JsonArray"),
    JsonObject: Java.loadClass("com.google.gson.JsonObject"),
    GTRegistries: Java.loadClass("com.gregtechceu.gtceu.api.registry.GTRegistries"),
    ConfigHolder: Java.loadClass("com.gregtechceu.gtceu.config.ConfigHolder"),
    ChemicalHelper: Java.loadClass("com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper"),
    TagPrefix: Java.loadClass("com.gregtechceu.gtceu.api.data.tag.TagPrefix"),
};
const forkResDumpDir = "kubejs/forkres_dump";

ServerEvents.recipes(event => {
    const J = ForkResDumpJava;
    const out = new J.JsonObject();
    const tags = {};
    const counts = { n: 0, failed: 0, serr: 0 };
    const tagRe = /"tag":"([^"]+)"/g;
    // Declarations at the top of the callback, not inside the try: Rhino reports "redeclaration of var" for
    // block-scoped declarations inside a try block of a function it calls repeatedly.
    const dumpOne = r => {
        let rec = null;
        let js = null;
        let str = null;
        let m = null;
        try {
            rec = new J.JsonObject();
            rec.addProperty("id", String(r.getId()));
            rec.addProperty("type", String(r.getType()));
            try { r.serialize(); } catch (e2) { counts.serr++; }
            js = r.json;
            rec.add("json", js);
            out.add(String(r.getId()), rec);
            counts.n++;
            str = String(js.toString());
            tagRe.lastIndex = 0;
            while ((m = tagRe.exec(str)) !== null) tags[m[1]] = true;
        } catch (e) {
            if (counts.failed < 3) console.log(`FORKRES_DUMP recipe error ${r.getId()}: ${e}`);
            counts.failed++;
        }
    };
    event.forEachRecipe({}, dumpOne);
    try { event.addedRecipes.forEach(dumpOne); } catch (e) { console.log(`FORKRES_DUMP added error ${e}`); }
    const removed = new J.JsonObject();
    try { event.removedRecipes.forEach(r => removed.addProperty(String(r.getId()), true)); } catch (e) { console.log(`FORKRES_DUMP removed error ${e}`); }
    const tagObj = new J.JsonObject();
    Object.keys(tags).forEach(t => {
        const ids = [];
        try { Ingredient.of(`#${t}`).getItemIds().forEach(id => ids.push(String(id))); } catch (e) { /* fluid or unknown tag */ }
        tagObj.addProperty(t, ids.join(" "));
    });
    const root = new J.JsonObject();
    root.add("recipes", out);
    root.add("tags", tagObj);
    root.add("removed", removed);
    root.addProperty("failed", counts.failed);
    JsonIO.write(`${forkResDumpDir}/recipe_dump.json`, root);
    console.log(`FORKRES_DUMP recipes: ${counts.n}, failed ${counts.failed}, serialize errors ${counts.serr}`);
});

ServerEvents.loaded(event => {
    try {
        forkResDumpWorld();
    } catch (e) {
        console.error(`FORKRES_DUMP world error: ${e}`);
        JsonIO.write(`${forkResDumpDir}/world_error.json`, { error: String(e) });
    }
    // Always mark done, so the harness stops waiting; checks.py fails on a missing or broken dump.
    JsonIO.write(`${forkResDumpDir}/done.json`, { ok: true });
});

function forkResDumpWorld() {
    const J = ForkResDumpJava;
    // GT ore veins, for tiers.py (same lines as zz_vein_dump.js). Here, not in the recipe event: on a first boot
    // the ore vein registry is still empty when recipes load.
    const lines = [];
    const veinReg = J.GTRegistries.ORE_VEINS;
    veinReg.keys().forEach(k => {
        let def = veinReg.get(k);
        lines.push(`${k}\t${def.weight()}\t${def.dimensionFilter()}\t${def.veinGenerator().getAllEntries()}`);
    });
    JsonIO.write(`${forkResDumpDir}/vein_dump.json`, { veins: lines });

    const cfg = J.ConfigHolder.INSTANCE;
    const rawPrefix = J.TagPrefix.get(String(cfg.machines.bedrockOreDropTagPrefix));
    const tiers = (typeof ForkResServer !== "undefined") ? ForkResServer.depositMinTier : {};
    const deposits = [];
    // keys() then get(): Rhino cannot iterate the registry's unmodifiable entrySet().
    const oreReg = J.GTRegistries.BEDROCK_ORE_DEFINITIONS;
    oreReg.keys().forEach(key => {
        const id = String(key);
        const def = oreReg.get(key);
        const materials = [];
        const outputs = [];
        def.materials().forEach(wm => {
            const mat = wm.material();
            materials.push({ material: String(mat.getResourceLocation()), weight: wm.weight() });
            const stack = J.ChemicalHelper.get(rawPrefix, mat, 1);
            if (!stack.isEmpty()) outputs.push(String(stack.getId()));
        });
        const dims = [];
        // dimensionFilter is both a public field and a method: Rhino hands back a method object for the bare name,
        // with the field only as its default value, so call the method.
        const filter = def.dimensionFilter();
        if (filter != null) filter.forEach(d => dims.push(String(d.location())));
        const info = tiers[id] || {};
        deposits.push({
            id: id, dimensions: dims, materials: materials, outputs: info.outputs || outputs,
            // Passed through as written; checks.py rejects anything but a tier name ("hv").
            minTier: info.minTier === undefined ? null : info.minTier, controller: info.controller || null,
            weight: def.weight(), size: def.size(), depletionAmount: def.depletionAmount(),
            depletionChance: def.depletionChance(), depletedYield: def.depletedYield(),
        });
    });
    const fluidVeins = [];
    const fluidReg = J.GTRegistries.BEDROCK_FLUID_DEFINITIONS;
    fluidReg.keys().forEach(key => {
        const def = fluidReg.get(key);
        const dims = [];
        if (def.getDimensionFilter() != null) def.getDimensionFilter().forEach(d => dims.push(String(d.location())));
        fluidVeins.push({
            id: String(key), fluid: String(Fluid.getId(def.getStoredFluid().get())),
            weight: def.getWeight(), minimumYield: def.getMinimumYield(), maximumYield: def.getMaximumYield(),
            depletionAmount: def.getDepletionAmount(), depletionChance: def.getDepletionChance(),
            depletedYield: def.getDepletedYield(), dimensions: dims.sort(),
        });
    });
    const colors = {};
    const casings = JsonIO.read("kubejs/forkres_casings.json");
    if (casings) {
        casings.casings.forEach(c => {
            const mat = GTMaterials.get(c.material);
            colors[c.id] = { material: c.material, expected: c.rgb, actual: mat == null ? null : (mat.getMaterialRGB() & 0xFFFFFF).toString(16).toUpperCase() };
        });
    }
    JsonIO.write(`${forkResDumpDir}/world_dump.json`, {
        doForkResources: !!global.doForkResources,
        packMode: String(global.packmode),
        config: {
            doBedrockOres: cfg.machines.doBedrockOres,
            infiniteBedrockOresFluids: cfg.worldgen.oreVeins.infiniteBedrockOresFluids,
            bedrockOreDistance: cfg.worldgen.oreVeins.bedrockOreDistance,
            bedrockOreDropTagPrefix: String(cfg.machines.bedrockOreDropTagPrefix),
        },
        deposits: deposits,
        fluidVeins: fluidVeins.sort((a, b) => a.id < b.id ? -1 : 1),
        casingColors: colors,
    });
    console.log(`FORKRES_DUMP world: ${deposits.length} deposits, ${fluidVeins.length} fluid veins`);
}
