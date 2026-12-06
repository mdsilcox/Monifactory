// TEMPORARY analysis script: on the first server tick after load, print the FINAL recipes for a few ids.
// Dev server only: copy into data/kubejs/server_scripts, reload, then delete it and reload again.
let probeDone = false
function describeContents(map) {
    let parts = []
    try {
        map.forEach((cap, list) => {
            list.forEach(c => {
                let inner = c.content
                let s = "?"
                try {
                    let amt = inner.getAmount()
                    let its = inner.getInner().getItemIds().toArray()
                    s = amt + "x " + (its.length > 0 ? its[0] : "(empty)")
                } catch (e) {
                    try { s = inner.getAmount() + "mB " + inner.getFluid().getFluidType() } catch (e2) { s = "?" + e }
                }
                parts.push(s + (c.chance < 10000 ? " (chance " + c.chance + ")" : ""))
            })
        })
    } catch (err) { parts.push("err " + err) }
    return parts.join(", ")
}
ServerEvents.tick(event => {
    if (probeDone) return
    probeDone = true
    let ids = [
        "gtceu:arc_furnace/arc_cleaning_maintenance_hatch",
        "gtceu:macerator/macerate_cleaning_maintenance_hatch",
        "gtceu:arc_furnace/arc_web_hub",
        "gtceu:arc_furnace/arc_pyrolyse_oven",
        "gtceu:macerator/macerate_pyrolyse_oven",
        "gtceu:arc_furnace/arc_assembly_line_unit"
    ]
    let rm = event.server.getRecipeManager()
    ids.forEach(id => {
        try {
            let opt = rm.byKey(id)
            if (!opt.isPresent()) { console.log("RECIPE_PROBE " + id + " => ABSENT"); return }
            let r = opt.get()
            console.log("RECIPE_PROBE " + id + " IN: " + describeContents(r.inputs) + " | OUT: " + describeContents(r.outputs) + " | EUt-ish " + String(r.tickInputs))
        } catch (err) {
            console.log("RECIPE_PROBE " + id + " error " + err)
        }
    })
    ;["moni:shaped/cleaning_maintenance_hatch", "gtceu:shaped/pyrolyse_oven"].forEach(id => {
        let opt = rm.byKey(id)
        if (!opt.isPresent()) { console.log("RECIPE_PROBE " + id + " => ABSENT"); return }
        let r = opt.get()
        let ings = []
        try {
        r.getIngredients().forEach(ing => { let it = ing.getItemIds().toArray(); if (it.length > 0) ings.push(String(it[0])) })
        } catch (err) { ings.push("err " + err) }
        console.log("RECIPE_PROBE " + id + " CRAFT from: " + ings.join(", "))
    })
})
