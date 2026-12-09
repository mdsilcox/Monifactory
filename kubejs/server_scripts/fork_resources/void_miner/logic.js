// priority: 600
/**
 * The void miner's brain: reads the deposit under the controller and turns a run mode recipe (recipes.js) into ore.
 *
 * The machines (startup_scripts/fork_resources/void_miner) call two globals defined here, so tuning them needs only
 * a /reload:
 *   global.voidMinerModify(machine, recipe)  the recipe modifier: checks the deposit, the Mk and the power, then
 *                                             fills in the chunk's ores, the power draw, parallels and render colors
 *   global.voidMinerDisplay(machine, lines)  extra lines in the controller's screen: what is below and why it idles
 *
 * Reading never depletes a deposit: only GT's depleteVein() or decreaseOperations() would, and nothing here calls
 * them (foundation.md section 2), so infiniteBedrockOresFluids and the bedrock fluid veins are untouched.
 */
const VoidMinerJava = {
    SavedData: Java.loadClass("com.gregtechceu.gtceu.api.data.worldgen.bedrockore.BedrockOreVeinSavedData"),
    GTRegistries: Java.loadClass("com.gregtechceu.gtceu.api.registry.GTRegistries"),
    ConfigHolder: Java.loadClass("com.gregtechceu.gtceu.config.ConfigHolder"),
    ChemicalHelper: Java.loadClass("com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper"),
    TagPrefix: Java.loadClass("com.gregtechceu.gtceu.api.data.tag.TagPrefix"),
    ModifierFunction: Java.loadClass("com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction"),
    ContentModifier: Java.loadClass("com.gregtechceu.gtceu.api.recipe.content.ContentModifier"),
    Content: Java.loadClass("com.gregtechceu.gtceu.api.recipe.content.Content"),
    SizedIngredient: Java.loadClass("com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient"),
    ItemRecipeCapability: Java.loadClass("com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability"),
    EURecipeCapability: Java.loadClass("com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability"),
    EnergyStack: Java.loadClass("com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack"),
    ArrayList: Java.loadClass("java.util.ArrayList"),
};

const VoidMinerLogic = {
    /** GT voltage index of each tier name a Mk uses. */
    TIER_INDEX: { hv: 3, ev: 4, iv: 5, luv: 6, zpm: 7 },

    /** VoidMiner.DEPOSITS by vein id ("kubejs:overworld_iron_deposit"), with materials and colors resolved. */
    deposits: {},

    /** The Mk of a void miner controller, from its id (gtceu:void_miner_mk3 is 3). */
    mkOf: machine => {
        const path = String(machine.getDefinition().getId().getPath());
        const n = parseInt(path.substring(path.lastIndexOf("mk") + 2));
        return VoidMiner.MK[n] ? n : 1;
    },

    /**
     * The deposit in the chunk of a block, or null when the chunk has none: { def, yield, chunkX, chunkZ }, where
     * def is the deposit's entry of VoidMinerLogic.deposits (null for a vein that isn't the void miner's).
     */
    read: (level, pos) => {
        const J = VoidMinerJava;
        const data = J.SavedData.getOrCreate(level);
        const cx = pos.getX() >> 4;
        const cz = pos.getZ() >> 4;
        // GT fills a vein's chunks only when its center chunk is first asked for; until then they read empty. So
        // ask for the nearest center first (veins are smaller than the grid, so the nearest center is the only one
        // whose vein can reach this chunk).
        const d = J.ConfigHolder.INSTANCE.worldgen.oreVeins.bedrockOreDistance;
        data.getOreVeinWorldEntry(Math.round(cx / d) * d, Math.round(cz / d) * d);
        const entry = data.getOreVeinWorldEntry(cx, cz);
        const vein = entry.getDefinition();
        if (vein == null) return null;
        return { def: VoidMinerLogic.defOf(vein), yield: entry.getOreYield(), chunkX: cx, chunkZ: cz };
    },

    /** The entry of VoidMinerLogic.deposits for a GT vein definition, or null for a vein that isn't the miner's. */
    defOf: vein => {
        const key = VoidMinerJava.GTRegistries.BEDROCK_ORE_DEFINITIONS.getKey(vein);
        // A /reload refills GT's registry with new definitions, but chunks read before it keep the old objects, which
        // the registry no longer knows. Match those by their dimensions and ores instead.
        const def = key != null ? VoidMinerLogic.deposits[String(key)] : VoidMinerLogic.bySignature[VoidMinerLogic.signature(vein)];
        return def || null;
    },

    /**
     * The nearest deposit of another kind than the one here (VoidMinerRegions.nearestOther), cached per controller
     * for NEXT_TTL ticks: the screen asks every time it refreshes. Reading a grid center makes GT pick its deposit,
     * as the prospector would; at most NEXT_RINGS rings of regions around the miner, and nearly always just one.
     */
    next: (level, pos, here) => {
        const key = `${level.getDimension()}|${pos.getX()}|${pos.getZ()}`;
        const now = level.getServer().getTickCount();
        const cached = VoidMinerLogic.nextCache[key];
        if (cached && now - cached.time < VoidMinerLogic.NEXT_TTL) return cached.result;
        const data = VoidMinerJava.SavedData.getOrCreate(level);
        const result = VoidMinerRegions.nearestOther({
            x: pos.getX(),
            z: pos.getZ(),
            grid: VoidMinerJava.ConfigHolder.INSTANCE.worldgen.oreVeins.bedrockOreDistance,
            size: VoidMiner.DEPOSIT_SIZE,
            maxRings: VoidMinerLogic.NEXT_RINGS,
            here: here == null || here.def == null ? null : here.def.id,
            lookup: (cx, cz) => {
                const vein = data.getOreVeinWorldEntry(cx | 0, cz | 0).getDefinition();
                const def = vein == null ? null : VoidMinerLogic.defOf(vein);
                return def == null ? null : def.id;
            },
        });
        VoidMinerLogic.nextCache[key] = { time: now, result: result };
        return result;
    },
    nextCache: {},
    NEXT_TTL: 100,
    NEXT_RINGS: 3,

    /** Adds the next deposit's lines to the controller's screen: its name, how far and which way, and its Mk. */
    addNext: (lines, next, titleKey) => {
        if (next.found == null) {
            lines.add(Text.translatable("forkres.void_miner.display.next_none", [`${Math.floor(next.within)}`]).gray());
            return;
        }
        const def = VoidMinerLogic.deposits[`kubejs:${next.found.id}`];
        lines.add(Text.translatable(titleKey, [Text.translatable(`forkres.void_miner.deposit.${next.found.id}`).gold()]));
        lines.add(Text.translatable("forkres.void_miner.display.next_where", [`${next.found.blocks}`, next.found.dir,
            VoidMiner.MK[def.mk].roman]).gray());
    },

    /** VoidMinerLogic.deposits by signature(), for veins the registry no longer knows. */
    bySignature: {},

    /** A vein's dimensions and weighted ores as one string, for example "minecraft:overworld|goethite:5,hematite:3". */
    signature: vein => {
        const dims = [];
        const ores = [];
        vein.dimensionFilter().forEach(d => dims.push(String(d.location())));
        vein.materials().forEach(w => ores.push(`${w.material().getName()}:${w.weight()}`));
        return `${dims.sort().join(",")}|${ores.join(",")}`;
    },

    /** Splits a whole number of ores between weighted materials, largest remainders first, at least 1 each. */
    split: (total, ores) => {
        const sum = ores.reduce((a, o) => a + o.weight, 0);
        const exact = ores.map(o => total * o.weight / sum);
        const counts = exact.map(x => Math.max(1, Math.floor(x)));
        let left = total - counts.reduce((a, c) => a + c, 0);
        const order = exact.map((x, i) => i).sort((a, b) => (exact[b] - Math.floor(exact[b])) - (exact[a] - Math.floor(exact[a])));
        let k;
        for (k = 0; left > 0 && k < order.length; k++, left--) counts[order[k]]++;
        return counts;
    },

    cancel: (key, args) => VoidMinerJava.ModifierFunction.cancel(Text.translatable(key, args || [])),

    /**
     * Runs fn, and on a script error logs it (once until the next reload) and returns null, so a fault idles the
     * miner instead of crashing the server tick it runs in.
     */
    guard: fn => {
        try {
            return fn();
        } catch (e) {
            if (!VoidMinerLogic.warned) console.error(`void miner: ${e}`);
            VoidMinerLogic.warned = true;
            return null;
        }
    },
    warned: false,
};

VoidMiner.DEPOSITS.forEach(d => {
    const ores = d.ores.map(o => {
        const material = GTMaterials.get(o[0]);
        return { material: material, weight: o[1], color: material.getMaterialRGB() & 0xFFFFFF };
    });
    const entry = { id: d.id, mk: d.mk, ores: ores };
    VoidMinerLogic.deposits[`kubejs:${d.id}`] = entry;
    VoidMinerLogic.bySignature[`${d.dim}|${ores.map(o => `${o.material.getName()}:${o.weight}`).join(",")}`] = entry;
});

const voidMinerModify = (machine, recipe) => {
    const J = VoidMinerJava;
    const L = VoidMinerLogic;
    const level = machine.getLevel();
    if (level == null || level.isClientSide()) return J.ModifierFunction.NULL;

    const here = L.read(level, machine.getPos());
    if (here == null || here.def == null) return L.cancel("forkres.void_miner.fail.no_deposit");
    const dep = here.def;
    const mk = L.mkOf(machine);
    if (dep.mk > mk) {
        return L.cancel("forkres.void_miner.fail.needs_mk", [VoidMiner.MK[dep.mk].roman]);
    }

    // Power: one amp of the deposit's tier per parallel, so a stronger deposit costs more and more energy hatches
    // run more parallels, up to the Mk's limit.
    const tierName = VoidMiner.MK[dep.mk].tier;
    const eut = GTValues.VA[L.TIER_INDEX[tierName]];
    const energy = machine.getEnergyContainer();
    if (energy.getHighestInputVoltage() < eut) {
        return L.cancel("forkres.void_miner.fail.needs_voltage", [tierName.toUpperCase()]);
    }
    const budget = energy.getInputVoltage() * energy.getInputAmperage();
    const parallels = Math.min(VoidMiner.MK[mk].parallels, Math.floor(budget / eut));
    if (parallels < 1) return L.cancel("forkres.void_miner.fail.needs_voltage", [tierName.toUpperCase()]);

    const mode = VoidMiner.MODES[recipe.data.getInt("forkres_mode")] || VoidMiner.MODES[1];
    const total = Math.max(1, Math.round(VoidMiner.ORES_PER_RUN * mode.boost * here.yield / 100));
    const counts = L.split(total, dep.ores);
    const rawPrefix = J.TagPrefix.get(String(J.ConfigHolder.INSTANCE.machines.bedrockOreDropTagPrefix));

    // The run as this chunk makes it: the deposit's raw ores, the deposit tier's power and its colors for the
    // rift render (RecipeColors reads forkres_colors from the synced recipe data).
    const fillIn = r => VoidMinerLogic.guard(() => {
        const out = r.copy();
        const items = new J.ArrayList();
        dep.ores.forEach((o, i) => {
            const stack = J.ChemicalHelper.get(rawPrefix, o.material, counts[i]);
            // The overload by name: an ItemStack also passes for an Ingredient, and Rhino won't choose.
            if (!stack.isEmpty()) {
                items.add(new J.Content(J.SizedIngredient["create(net.minecraft.world.item.ItemStack)"](stack),
                    10000, 10000, 0));
            }
        });
        out.outputs.put(J.ItemRecipeCapability.CAP, items);
        J.EURecipeCapability.putEUContent(out.tickInputs, new J.EnergyStack(eut, parallels));
        // copy() shares the data tag with the original recipe: give this run its own.
        out.data = r.data.copy();
        out.data.put("forkres_colors", NBT.intArrayTag(dep.ores.map(o => o.color)));
        out.data.putInt("forkres_mk", dep.mk);
        return out;
    });
    // Parallels multiply the fluids and the ores; the circuit isn't consumed and the drill head wears by one roll a
    // run, so neither grows. The power is already set per parallel above.
    return J.ModifierFunction.builder()
        .modifyAllContents(J.ContentModifier.multiplier(parallels))
        .parallels(parallels)
        .build()
        .compose(fillIn);
};

// Numbers go into Text.translatable as strings: Rhino hands a bare JS number to Object... as a Double ("3.0").
global.voidMinerModify = (machine, recipe) =>
    VoidMinerLogic.guard(() => voidMinerModify(machine, recipe)) || VoidMinerJava.ModifierFunction.NULL;

const voidMinerDisplay = (machine, lines) => {
    const L = VoidMinerLogic;
    const level = machine.getLevel();
    if (level == null || level.isClientSide() || !machine.isFormed()) return;
    const here = L.read(level, machine.getPos());
    const pos = machine.getPos();
    if (here == null || here.def == null) {
        lines.add(Text.translatable("forkres.void_miner.display.no_deposit", [`${pos.getX() >> 4}`, `${pos.getZ() >> 4}`]).red());
        L.addNext(lines, L.next(level, pos, here), "forkres.void_miner.display.nearest");
        return;
    }
    // Short lines: the controller's display panel clips a line's last characters where it wraps.
    const dep = here.def;
    const mk = L.mkOf(machine);
    const name = Text.translatable(`forkres.void_miner.deposit.${dep.id}`).gold();
    lines.add(Text.translatable("forkres.void_miner.display.deposit", [name]));
    lines.add(Text.translatable("forkres.void_miner.display.where", [VoidMiner.MK[dep.mk].roman, `${here.chunkX}`, `${here.chunkZ}`]));
    const sum = dep.ores.reduce((a, o) => a + o.weight, 0);
    dep.ores.forEach(o => {
        lines.add(Text.translatable("forkres.void_miner.display.ore", [o.material.getLocalizedName(), `${Math.round(100 * o.weight / sum)}`])
            .color(o.color));
    });
    lines.add(Text.translatable("forkres.void_miner.display.yield", [`${here.yield}`]));
    if (dep.mk > mk) {
        lines.add(Text.translatable("forkres.void_miner.display.needs_mk", [VoidMiner.MK[dep.mk].roman]).red());
    } else {
        lines.add(Text.translatable("forkres.void_miner.display.parallels", [`${VoidMiner.MK[mk].parallels}`,
            VoidMiner.MK[dep.mk].tier.toUpperCase()]).gray());
    }
    L.addNext(lines, L.next(level, pos, here), "forkres.void_miner.display.next");
};

// Guarded like the modifier: a script error leaves the extra lines out instead of breaking the screen.
global.voidMinerDisplay = (machine, lines) => {
    VoidMinerLogic.guard(() => voidMinerDisplay(machine, lines));
};

/**
 * What the controller's own screen (the companion mod's VoidMinerPanelWidget) shows that only this script knows:
 * the deposit, whether the hatches reach its tier, what the circuit's mode needs, the ore per run and the next
 * deposit. Returned as JSON; the controller sends it to the screen once a second when it changes.
 */
/** The screen reading's deposit part: the power check, the parallels and the ore per run (as voidMinerModify has them). */
const voidMinerScreenDeposit = (out, machine, here, boost, mk) => {
    const J = VoidMinerJava;
    const dep = here.def;
    const tierName = VoidMiner.MK[dep.mk].tier;
    const eut = GTValues.VA[VoidMinerLogic.TIER_INDEX[tierName]];
    const energy = machine.getEnergyContainer();
    out.powerOk = energy.getHighestInputVoltage() >= eut;
    out.needsTier = tierName.toUpperCase();
    out.parallels = Math.max(1, Math.min(VoidMiner.MK[mk].parallels,
        Math.floor(energy.getInputVoltage() * energy.getInputAmperage() / eut)));
    // voidMinerModify multiplies the fluids by the parallels, and GT checks the hatches against that.
    out.mode.fluid *= out.parallels;
    out.mode.coolant *= out.parallels;
    const counts = VoidMinerLogic.split(Math.max(1, Math.round(VoidMiner.ORES_PER_RUN * boost * here.yield / 100)), dep.ores);
    const sum = dep.ores.reduce((a, o) => a + o.weight, 0);
    const rawPrefix = J.TagPrefix.get(String(J.ConfigHolder.INSTANCE.machines.bedrockOreDropTagPrefix));
    dep.ores.forEach((o, i) => {
        const stack = J.ChemicalHelper.get(rawPrefix, o.material, 1);
        if (!stack.isEmpty()) {
            out.ores.push({ item: String(stack.getId()), share: Math.round(100 * o.weight / sum), count: counts[i],
                color: o.color });
        }
    });
};

const voidMinerScreen = machine => {
    const J = VoidMinerJava;
    const L = VoidMinerLogic;
    const level = machine.getLevel();
    const pos = machine.getPos();
    const here = L.read(level, pos);
    const dep = here == null ? null : here.def;
    const mk = L.mkOf(machine);
    const grid = J.ConfigHolder.INSTANCE.worldgen.oreVeins.bedrockOreDistance;
    const half = Math.floor(VoidMiner.DEPOSIT_SIZE / 2);
    const cx = pos.getX() >> 4;
    const cz = pos.getZ() >> 4;
    const circuit = machine.circuitInBuses();
    const mode = VoidMiner.MODES[circuit];
    const out = {
        dep: dep == null ? "" : dep.id,
        depMk: dep == null ? 0 : dep.mk,
        // No vein reaches this chunk: it lies on the one chunk wide seam between two regions.
        seam: dep == null && (Math.abs(cx - Math.round(cx / grid) * grid) > half || Math.abs(cz - Math.round(cz / grid) * grid) > half),
        yield: dep == null ? 0 : here.yield,
        powerOk: true,
        needsTier: "",
        mode: {
            known: mode != null,
            fluid: VoidMiner.DRILLING_FLUID,
            coolant: mode == null ? 0 : mode.coolant,
            head: mode != null && mode.drillHead,
        },
        cryoBoost: `${VoidMiner.MODES[2].boost}`,
        headBoost: `${VoidMiner.MODES[3].boost}`,
        parallels: 1,
        ores: [],
        next: null,
        nearest: dep == null,
        within: 0,
    };
    if (dep != null) voidMinerScreenDeposit(out, machine, here, mode == null ? 1 : mode.boost, mk);
    const next = L.next(level, pos, here);
    out.within = Math.floor(next.within);
    if (next.found != null) {
        out.next = { dep: next.found.id, blocks: next.found.blocks, dir: next.found.dir,
            mk: L.deposits[`kubejs:${next.found.id}`].mk };
    }
    return JSON.stringify(out);
};

// The controller class asks for the reading through this; set again on every load, so /reload retunes it.
Java.loadClass("dev.monifork.forkres.machine.voidminer.VoidMinerMachine")
    .setScreenSource(machine => VoidMinerLogic.guard(() => voidMinerScreen(machine)) || "");
