"""Self-test for checks.py, on the last Normal mode dumps of run.sh.

    python selftest.py <out dir> <repo>

Each case doctors a copy of the real dumps (a changed recipe, a new recipe or deposit, an error in a log) and runs
checks.py on it. A case names the check it is about and whether that check must pass or fail: the bad changes must
fail, and the harmless ones (boot noise, a legitimate new recipe or deposit) must pass. Prints one line per case,
"ok" or "BAD", and exits 1 if any case is BAD. run.sh runs it in Docker with --selftest.

Baseline cases run checks.py --baseline, with an untouched copy of the flag-off dumps standing in for the ref's
boot, and edit both of the branch's dumps alike: that is what a startup registration (a new material, a changed
material flag, an ungated fluid vein) looks like, and why plain off against on cannot see it.
"""
import copy
import json
import pickle
import shutil
import subprocess
import sys
from pathlib import Path

out, repo = Path(sys.argv[1]), Path(sys.argv[2])
CHECKS = repo / "fork" / "resource-checks" / "checks.py"
sys.dont_write_bytecode = True  # no __pycache__ in the repo
sys.path.insert(0, str(CHECKS.parent))
import checks  # noqa: E402

# Casing colors, read the one way checks.py reads them. KubeJS turns a hex string of decimal digits into a decimal
# number (casings.json "323232" arrives as 323232), so an int up to 999999 means its digits; larger ones are RGB.
bad = 0
for raw, want in [("ED8EEA", "ED8EEA"), ("#ed8eea", "ED8EEA"), (323232, "323232"), ("323232", "323232"),
                  (80, "000080"), ("80", "000080"), (0x323232, "323232"), (-1, "FFFFFF"), (1e300, None),
                  ("GG0000", None), ("1234567", None), (True, None), (None, None)]:
    got = checks.hex_color(raw)
    bad += got != want
    print(f"{'ok ' if got == want else 'BAD'} hex_color({raw!r}): expected {want}, got {got}")

src = out / "normal"
on_recipes = json.loads((src / "on" / "recipe_dump.json").read_text(encoding="utf-8"))
on_world = json.loads((src / "on" / "world_dump.json").read_text(encoding="utf-8"))
off_recipes = json.loads((src / "off" / "recipe_dump.json").read_text(encoding="utf-8"))
off_world = json.loads((src / "off" / "world_dump.json").read_text(encoding="utf-8"))
recs = on_recipes["recipes"]
plain = next(k for k, r in recs.items() if r["json"].get("type") == "gtceu:assembler")
recyc = next(k for k, r in recs.items() if str(r["json"].get("category", "")).endswith("_recycling"))

# A late item (first made at IV or later with the flag off), from the flag-off tier model checks.py writes.
model = src / "off" / "model.pkl"
if not model.exists():
    checks.run_model(src / "off")
with open(model, "rb") as f:
    first = pickle.load(f)["first"]
late = sorted(k[2:] for k, v in first.items() if k.startswith("i:gtceu:") and v is not None and v >= 5)[0]
# For the planet stone cases: an item first made at ZPM or later, and one first made at exactly IV (when the tier 2
# and 3 rockets, and so Mars, are first reached).
very_late = sorted(k[2:] for k, v in first.items() if k.startswith("i:gtceu:") and v is not None and v >= 7)[0]
at_iv = sorted(k[2:] for k, v in first.items() if k.startswith("i:gtceu:") and v == 5)[0]


def gt_recipe(rid, outputs_item, outputs_fluid=(), eu=8, inputs_item=()):
    """A minimal GT recipe at the given EU/t: its outputs come from nothing, or from the given input items."""
    return {"id": rid, "type": "gtceu:assembler", "json": {
        "type": "gtceu:assembler", "duration": 20,
        "inputs": {"item": [{"content": {"type": "gtceu:sized", "count": 1, "ingredient": {"item": i}}}
                            for i in inputs_item]},
        "outputs": {"item": [{"content": {"type": "gtceu:sized", "count": 1, "ingredient": {"item": i}}}
                             for i in outputs_item],
                    "fluid": [{"content": {"amount": 1000, "value": [{"fluid": f}]}} for f in outputs_fluid]},
        "tickInputs": {"eu": [{"content": eu}]}}}


def deposit(vid, min_tier, outputs, controller="gtceu:lv_macerator"):
    return {"id": vid, "dimensions": ["minecraft:overworld"], "materials": [], "outputs": outputs,
            "minTier": min_tier, "controller": controller, "weight": 10, "size": 3, "depletionAmount": 1,
            "depletionChance": 100, "depletedYield": 0}


# Each case edits the copies in a dict {"recipes": on recipe dump, "on": on world dump, "off": off world dump,
# "dir": the case's mode folder}.
def bump_duration(c):
    c["recipes"]["recipes"][plain]["json"]["duration"] = c["recipes"]["recipes"][plain]["json"].get("duration", 0) + 1


def recycling_input(c):
    c["recipes"]["recipes"][recyc]["json"]["inputs"]["item"][0]["content"]["count"] = 99


def recycling_output(c):
    o = c["recipes"]["recipes"][recyc]["json"]["outputs"]["item"][0]["content"]
    o["count"] = o.get("count", 1) + 5


def drop(c):
    del c["recipes"]["recipes"][plain]


def kubejs_error(c):
    with open(c["dir"] / "on" / "logs" / "server.log", "a", encoding="utf-8") as f:
        f.write("[20:00:00] [ERROR] ! fork_resources/void_miner/recipes.js#12: TypeError: selftest\n")


def copies_of_real_recipes(c):
    # Real GT recipes re-added under new ids: sized item outputs and fluid outputs, all reachable with the flag off.
    # Before the fix, check 3 read "gtceu:sized" and each fluid id as items and failed this.
    r = c["recipes"]["recipes"]
    for k in ("gtceu:cutter/oak_slab", "gtceu:electrolyzer/decomposition_electrolyzing_pollucite",
              "gtceu:extractor/extract_niobium_titanium_octal_wire"):
        new_id = "kubejs:fork_resources/selftest/" + k.split("/", 1)[1]
        r[new_id] = dict(copy.deepcopy(r[k]), id=new_id)


def unobtainable_output(c):
    c["recipes"]["recipes"]["kubejs:fork_resources/selftest/only"] = gt_recipe(
        "kubejs:fork_resources/selftest/only", ["gtceu:selftest_unobtainium"])


def fork_own_output(c):
    # A new item of the fork's own (matches fork_ids.txt, named by no flag-off recipe) needs no other producer.
    c["recipes"]["recipes"]["kubejs:fork_resources/selftest/own"] = gt_recipe(
        "kubejs:fork_resources/selftest/own", ["kubejs:forkres_selftest_item"])


def forbidden_output(c):
    c["recipes"]["recipes"]["kubejs:fork_resources/selftest/egg"] = gt_recipe(
        "kubejs:fork_resources/selftest/egg", ["minecraft:dragon_egg"], eu=8 * 4 ** 8)


def late_item_at_ulv(c):
    c["recipes"]["recipes"]["kubejs:fork_resources/selftest/late"] = gt_recipe(
        "kubejs:fork_resources/selftest/late", [late])


def deposit_ok(c):
    c["on"]["deposits"].append(deposit("kubejs:selftest_iron", "hv", ["minecraft:raw_iron"]))


def deposit_late_item(c):
    c["on"]["deposits"].append(deposit("kubejs:selftest_late", "ulv", [late]))


def deposit_numeric_tier(c):
    c["on"]["deposits"].append(deposit("kubejs:selftest_iron", 3, ["minecraft:raw_iron"]))


def deposit_flag_off(c):
    c["off"]["deposits"].append(deposit("kubejs:selftest_iron", "hv", ["minecraft:raw_iron"]))
    c["on"]["deposits"].append(deposit("kubejs:selftest_iron", "hv", ["minecraft:raw_iron"]))


def mars_stone_to(item):
    # Planet stones are seeded as world items behind their planet's rocket (tiers.py). Before that seed they were
    # never reached, so a recipe built on them never ran in the model and check 2 passed on it vacuously.
    def edit(c):
        rid = "kubejs:fork_resources/selftest/from_mars_stone"
        c["recipes"]["recipes"][rid] = gt_recipe(rid, [item], inputs_item=["ad_astra:mars_stone"])
    return edit


def fluid_vein_yield(c):
    c["on"]["fluidVeins"][0]["maximumYield"] += 1


def infinite_fluids_flipped(c):
    cfg = c["on"]["config"]
    cfg["infiniteBedrockOresFluids"] = not cfg["infiniteBedrockOresFluids"]


def numeric_casing_color(c):
    # What KubeJS made of E2's naquadah alloy casing: casings.json "323232" in the dump as the number 323232.
    c["on"]["casingColors"]["forkres_selftest_casing"] = {"material": "naquadah_alloy", "expected": 323232,
                                                         "actual": "323232"}


def broken_casing_colors(c):
    # Any crash in checks.py: here casingColors is not an object, so reading it raises.
    c["on"]["casingColors"] = ["not", "an", "object"]


# Baseline cases: the same edit to both of the branch's dumps, as a startup registration would make it.
def both(fn):
    def edit(c):
        fn(c["recipes"]["recipes"], c["on"])
        fn(c["off_recipes"]["recipes"], c["off"])
    return edit


def _change_existing(recipes, world):
    recipes[plain]["json"]["duration"] = recipes[plain]["json"].get("duration", 0) + 1


def _remove_existing(recipes, world):
    del recipes[plain]


def _new_material_recipe(recipes, world):
    # A recipe a new material would generate, with an output reachable before (a copy of a real one, new id).
    new_id = "gtceu:macerator/macerate_selftest_material"
    recipes[new_id] = dict(copy.deepcopy(recipes["gtceu:cutter/oak_slab"]), id=new_id)


def _late_from_nothing(recipes, world):
    rid = "kubejs:fork_resources/selftest/late"
    recipes[rid] = gt_recipe(rid, [late])


def _orphan_output(recipes, world):
    rid = "kubejs:fork_resources/selftest/only"
    recipes[rid] = gt_recipe(rid, ["gtceu:selftest_unobtainium"])


def _ungated_fluid_vein(recipes, world):
    v = dict(copy.deepcopy(world["fluidVeins"][0]), id="kubejs:selftest_fluid_vein")
    world["fluidVeins"].append(v)


# name: (edit, check name as checks.py prints it, expected result[, "baseline"])
CASES = {
    "untouched": (None, "1 nothing changed", "PASS"),
    "untouched, check 3": (None, "3 never the only source", "PASS"),
    "KubeJS error line": (kubejs_error, "0 dumps complete", "FAIL"),
    "assembler duration +1": (bump_duration, "1 nothing changed", "FAIL"),
    "recycling input changed": (recycling_input, "1 nothing changed", "FAIL"),
    "assembler recipe removed": (drop, "1 nothing changed", "FAIL"),
    "recycling output amount (boot noise)": (recycling_output, "1 nothing changed", "PASS"),
    "deposit with the flag off": (deposit_flag_off, "1b no deposits with the flag off", "FAIL"),
    f"late item ({late}) from nothing at ULV": (late_item_at_ulv, "2 never earlier", "FAIL"),
    "deposit of a late item at ULV": (deposit_late_item, "2 never earlier", "FAIL"),
    "deposit with a numeric minTier": (deposit_numeric_tier, "2 never earlier", "FAIL"),
    "deposit of raw iron at HV, check 2": (deposit_ok, "2 never earlier", "PASS"),
    "deposit of raw iron at HV, check 3": (deposit_ok, "3 never the only source", "PASS"),
    "copies of real recipes (sized items, fluids)": (copies_of_real_recipes, "3 never the only source", "PASS"),
    "output with no other producer": (unobtainable_output, "3 never the only source", "FAIL"),
    "fork's own new item": (fork_own_output, "3 never the only source", "PASS"),
    "dragon egg output, check 4": (forbidden_output, "4 no progression items", "FAIL"),
    # Not vacuous: Mars stone is reached (at IV, with the rockets), so a ULV recipe from it to a ZPM item fails.
    f"Mars stone to a ZPM+ item ({very_late}) at ULV": (mars_stone_to(very_late), "2 never earlier", "FAIL"),
    # Gated: Mars stone is not free at ULV, so the same recipe to an item first made at IV passes.
    f"Mars stone to an IV item ({at_iv}) at ULV": (mars_stone_to(at_iv), "2 never earlier", "PASS"),
    "fluid vein yield changed": (fluid_vein_yield, "5 bedrock fluids unchanged", "FAIL"),
    "infiniteBedrockOresFluids flipped": (infinite_fluids_flipped, "5 bedrock fluids unchanged", "FAIL"),
    "untouched, check 5": (None, "5 bedrock fluids unchanged", "PASS"),
    "untouched, all checks ran": (None, "all checks ran", "PASS"),
    "numeric-looking casing color (323232 as a number)": (numeric_casing_color, "all checks ran", "PASS"),
    "crash in checks.py": (broken_casing_colors, "all checks ran", "FAIL"),
    # The blind spot: a change in both of the branch's boots. Off against on passes; the baseline fails.
    "existing recipe changed in both boots, off vs on": (both(_change_existing), "1 nothing changed", "PASS"),
    "baseline: untouched": (None, "1 nothing changed", "PASS", "baseline"),
    "baseline: existing recipe changed in both boots": (both(_change_existing), "1 nothing changed", "FAIL", "baseline"),
    "baseline: existing recipe removed in both boots": (both(_remove_existing), "1 nothing changed", "FAIL", "baseline"),
    "baseline: new material's recipe in both boots, check 1": (both(_new_material_recipe), "1 nothing changed", "PASS", "baseline"),
    "baseline: new material's recipe in both boots, check 3": (both(_new_material_recipe), "3 never the only source", "PASS", "baseline"),
    # Checks 2 and 3 must read the base, not the branch's flag-off boot (which has the same recipe and would pass).
    f"baseline: late item ({late}) from nothing in both boots": (both(_late_from_nothing), "2 never earlier", "FAIL", "baseline"),
    "baseline: output with no other producer in both boots": (both(_orphan_output), "3 never the only source", "FAIL", "baseline"),
    "baseline: ungated fluid vein in both boots":(both(_ungated_fluid_vein), "5 bedrock fluids unchanged", "FAIL", "baseline"),
    "baseline: branch flag-off changed alone, check 1a": (lambda c: _change_existing(c["off_recipes"]["recipes"], c["off"]),
                                                         "1a flag off against on", "FAIL", "baseline"),
}

t = out / "selftest"
for name, spec in CASES.items():
    fn, check, want = spec[:3]
    baseline = len(spec) > 3
    shutil.rmtree(t, ignore_errors=True)
    skip = shutil.ignore_patterns("model.*", "on_model", "base")
    shutil.copytree(src, t / "normal", ignore=skip)
    if baseline:  # the ref's boot: an untouched copy of the flag-off boot
        shutil.copytree(src / "off", t / "normal" / "base", ignore=skip)
    (t / "base").mkdir()
    shutil.copy(out / "base" / "normal.gtceu.yaml", t / "base" / "normal.gtceu.yaml")
    if fn:
        case = {"recipes": copy.deepcopy(on_recipes), "on": copy.deepcopy(on_world), "off": copy.deepcopy(off_world),
                "off_recipes": copy.deepcopy(off_recipes), "dir": t / "normal"}
        fn(case)
        (t / "normal" / "on" / "recipe_dump.json").write_text(json.dumps(case["recipes"]), encoding="utf-8")
        (t / "normal" / "on" / "world_dump.json").write_text(json.dumps(case["on"]), encoding="utf-8")
        (t / "normal" / "off" / "world_dump.json").write_text(json.dumps(case["off"]), encoding="utf-8")
        (t / "normal" / "off" / "recipe_dump.json").write_text(json.dumps(case["off_recipes"]), encoding="utf-8")
    cmd = [sys.executable, str(CHECKS), str(t)] + (["--baseline", "main"] if baseline else []) + ["normal"]
    r = subprocess.run(cmd, capture_output=True, text=True)
    lines = r.stdout.splitlines()
    line = next((l for l in lines if f"] {check}:" in l), None)
    got = "PASS" if line and "[PASS]" in line else "FAIL" if line else "MISSING"
    bad += got != want
    print(f"{'ok ' if got == want else 'BAD'} {name}: expected {want}, got {got} | {(line or r.stderr[-300:]).strip()[:150]}")
    if got != want:
        for l in lines:
            if l.startswith("         ") and ("only from" in l or "earlier" in l or "forbidden" in l):
                print("      " + l.strip()[:150])
shutil.rmtree(t, ignore_errors=True)
sys.exit(1 if bad else 0)
