// TEMPORARY analysis script: dumps GT ore veins (dimension -> materials). Dev server only: copy into data/kubejs/server_scripts, reload, then delete it and reload again.
ServerEvents.recipes(event => {
    let lines = []
    try {
        let GTRegistries = Java.loadClass("com.gregtechceu.gtceu.api.registry.GTRegistries")
        let reg = GTRegistries.ORE_VEINS
        console.log("VEIN_DUMP registry class " + reg.getClass().getName())
        let keys = reg.keys()
        console.log("VEIN_DUMP keys " + keys.size())
        keys.forEach(k => {
            let def = reg.get(k)
            let dims = "?"
            let mats = "?"
            let w = "?"
            try { dims = String(def.dimensionFilter()) } catch (err) { dims = "?" + err }
            try { mats = String(def.veinGenerator().getAllEntries()) } catch (err) { mats = "?" + err }
            try { w = String(def.weight()) } catch (err) { w = "?" + err }
            lines.push(String(k) + "\t" + w + "\t" + dims + "\t" + mats)
        })
    } catch (err) {
        console.log("VEIN_DUMP error " + err)
    }
    JsonIO.write("kubejs/vein_dump.json", { veins: lines })
    console.log("VEIN_DUMP done " + lines.length)
})
