// priority: -10000
// TEMPORARY analysis script: dumps every loaded recipe as JSON plus the item tags they use.
// Dev server only: copy into data/kubejs/server_scripts, reload, then delete it and reload again.
ServerEvents.recipes(event => {
    let JsonArray = Java.loadClass("com.google.gson.JsonArray")
    let JsonObject = Java.loadClass("com.google.gson.JsonObject")
    let out = new JsonObject()
    let n = { c: 0 }
    let tags = {}
    let counts = { failed: 0 }
    let tagRe = /"tag":"([^"]+)"/g
    function dumpOne(r) {
        try {
            var rec = new JsonObject()
            rec.addProperty("id", String(r.getId()))
            rec.addProperty("type", String(r.getType()))
            try { r.serialize() } catch (e2) { counts.serr = (counts.serr || 0) + 1 }
            var js = r.json
            rec.add("json", js)
            out.add(String(r.getId()), rec)
            n.c++
            var str = String(js.toString())
            var mm
            tagRe.lastIndex = 0
            while ((mm = tagRe.exec(str)) !== null) tags[mm[1]] = true
        } catch (e) {
            if (counts.failed < 3) console.log("RECIPE_DUMP err " + r.getId() + ": " + e)
            counts.failed++
        }
    }
    event.forEachRecipe({}, dumpOne)
    let before = n.c
    let added = 0
    try { event.addedRecipes.forEach(r => { added++; dumpOne(r) }) } catch (e) { console.log("RECIPE_DUMP added err " + e) }
    let removed = new JsonObject()
    try { event.removedRecipes.forEach(r => removed.addProperty(String(r.getId()), true)) } catch (e) { console.log("RECIPE_DUMP removed err " + e) }
    console.log("RECIPE_DUMP original " + before + " added " + added)
    let tagObj = new JsonObject()
    Object.keys(tags).forEach(t => {
        var ids = []
        try {
            Ingredient.of("#" + t).getItemIds().forEach(id => ids.push(String(id)))
        } catch (e) { /* fluid or unknown tag */ }
        tagObj.addProperty(t, ids.join(" "))
    })
    let root = new JsonObject()
    root.add("recipes", out)
    root.add("tags", tagObj)
    root.add("removed", removed)
    root.addProperty("failed", counts.failed)
    JsonIO.write("kubejs/recipe_dump.json", root)
    console.log("RECIPE_DUMP done: " + n.c + " recipes, " + Object.keys(tags).length + " tags, " + counts.failed + " failed, serialize errors " + counts.serr)
})
