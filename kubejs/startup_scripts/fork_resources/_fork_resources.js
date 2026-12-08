// priority: 800
/**
 * Shared pieces for the fork's optional resource systems: the void miner, the space elevator and the star lifter.
 * Each system lives in its own folder beside this file. The interfaces they share are written up in
 * fork/notes/resource-systems/foundation.md.
 *
 * Everything here registers whatever the pack mode and whatever doForkResources says: registrations must never
 * come and go, or blocks vanish from saved worlds. The flag only gates recipes, deposits and quests.
 */

/**
 * True when kubejs/config/forkres_dev.json exists. Test pieces (the sample render rig) register only then.
 * The file is gitignored and made by fork/test-instance/new-instance.ps1, so it never exists in a real instance.
 */
global.forkResDev = JsonIO.read("kubejs/config/forkres_dev.json") != null;

const ForkRes = {
    dev: !!global.forkResDev,

    /** Casing looks, each a GT casing texture recolored to a material. See fork/tools/make_casing_textures.py. */
    CASING_STYLES: ["plated", "robust", "sturdy", "glass"],

    /**
     * Registers a tier casing, kubejs:<id>, from its baked texture (kubejs:block/forkres/casing/<id>).
     * Add the casing to fork/tools/casings.json and run make_casing_textures.py first: that bakes the GT casing
     * texture of the chosen style in the material's color, connected textures included.
     *
     * The glass style registers as translucent glass, the others as metal casings like GT's own.
     *
     * @param {Registry.Block} event the StartupEvents.registry("block") event
     * @param {string} id block id path, e.g. "void_miner_casing_mk1"
     * @param {string} material GT material the casing is made of, e.g. "stainless_steel"; must match casings.json
     * @param {string} style one of CASING_STYLES; must match casings.json
     * @param {string} displayName English name, e.g. "Stainless Void Miner Casing"
     * @returns the block builder, for further tweaks
     */
    tierCasing: (event, id, material, style, displayName) => {
        if (ForkRes.CASING_STYLES.indexOf(style) < 0) {
            throw new Error(`ForkRes.tierCasing ${id}: unknown style ${style}`);
        }
        // The material can't be checked here: blocks register before GT materials do. The check harness checks
        // it instead (casings.json against GTMaterials, fork/resource-checks/checks.py).
        const block = event.create(id)
            .displayName(displayName)
            .textureAll(`kubejs:block/forkres/casing/${id}`)
            .tagBlock("mineable/pickaxe")
            .tagBlock("forge:mineable/wrench")
            .requiresTool(true);
        if (style == "glass") {
            block.soundType("glass")
                .resistance(2).hardness(2)
                .defaultTranslucent();
        } else {
            block.soundType("metal")
                .resistance(6).hardness(5);
        }
        return block;
    },

    /** Texture id of a tier casing, for a controller's workableCasingModel(). */
    casingTexture: (id) => `kubejs:block/forkres/casing/${id}`,
};
