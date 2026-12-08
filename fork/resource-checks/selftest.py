"""Self-test for checks.py, on the last Normal mode dumps of run.sh.

    python selftest.py <out dir> <repo>

Each case doctors a copy of the real dumps (a changed recipe, a new recipe or deposit, an error in a log) and runs
checks.py on it. A case names the check it is about and whether that check must pass or fail: the bad changes must
fail, and the harmless ones (boot noise, a legitimate new recipe or deposit) must pass. Prints one line per case,
"ok" or "BAD", and exits 1 if any case is BAD. run.sh runs it in Docker with --selftest.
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
src = out / "normal"
on_recipes = json.loads((src / "on" / "recipe_dump.json").read_text(encoding="utf-8"))
on_world = json.loads((src / "on" / "world_dump.json").read_text(encoding="utf-8"))
off_world = json.loads((src / "off" / "world_dump.json").read_text(encoding="utf-8"))
recs = on_recipes["recipes"]
plain = next(k for k, r in recs.items() if r["json"].get("type") == "gtceu:assembler")
recyc = next(k for k, r in recs.items() if str(r["json"].get("category", "")).endswith("_recycling"))

# A late item (first made at IV or later with the flag off), from the flag-off tier model checks.py writes.
model = src / "off" / "model.pkl"
if not model.exists():
    sys.path.insert(0, str(CHECKS.parent))
    import checks  # noqa: E402
    checks.run_model(src / "off")
with open(model, "rb") as f:
    first = pickle.load(f)["first"]
late = sorted(k[2:] for k, v in first.items() if k.startswith("i:gtceu:") and v is not None and v >= 5)[0]


def gt_recipe(rid, outputs_item, outputs_fluid=(), eu=8):
    """A minimal GT recipe with no inputs: its outputs come from nothing, at the given EU/t."""
    return {"id": rid, "type": "gtceu:assembler", "json": {
        "type": "gtceu:assembler", "duration": 20,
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


# name: (edit, check name as checks.py prints it, expected result)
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
}

bad = 0
t = out / "selftest"
for name, (fn, check, want) in CASES.items():
    shutil.rmtree(t, ignore_errors=True)
    shutil.copytree(src, t / "normal", ignore=shutil.ignore_patterns("model.*"))
    (t / "base").mkdir()
    shutil.copy(out / "base" / "normal.gtceu.yaml", t / "base" / "normal.gtceu.yaml")
    if fn:
        case = {"recipes": copy.deepcopy(on_recipes), "on": copy.deepcopy(on_world), "off": copy.deepcopy(off_world),
                "dir": t / "normal"}
        fn(case)
        (t / "normal" / "on" / "recipe_dump.json").write_text(json.dumps(case["recipes"]), encoding="utf-8")
        (t / "normal" / "on" / "world_dump.json").write_text(json.dumps(case["on"]), encoding="utf-8")
        (t / "normal" / "off" / "world_dump.json").write_text(json.dumps(case["off"]), encoding="utf-8")
    r = subprocess.run([sys.executable, str(CHECKS), str(t), "normal"], capture_output=True, text=True)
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
