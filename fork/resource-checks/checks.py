"""The spec section 8 checks for the fork's resource systems, run on dumps from a throwaway server.

    python checks.py <out dir> [--baseline <ref>] <mode> [<mode> ...]

<out dir>/<mode>/{off,on}/ hold recipe_dump.json, vein_dump.json and world_dump.json from zz_forkres_dump.js
with doForkResources off and on; with --baseline, <out dir>/<mode>/base/ holds the same from <ref> booted as it is.
<out dir>/base/<mode>.gtceu.yaml is the mode's gtceu.yaml on <ref> (default main). run.sh makes all of these.
Exits 1 if any check fails. Standard library only.

"Before" below is <ref> with --baseline (it sees what the branch registers at startup whatever the flag: new
materials and their generated recipes, changed material flags, ungated fluid veins), else the flag-off boot.

0. Dumps complete: enough recipes, none failed to dump, ore veins present, no dump error, no KubeJS error lines.
1. Nothing changed: every recipe from before exists unchanged with the flag on (ignoring list order and tag
   aliases; GTM's recycling recipes compared on the recycled item only, see recipe_key); new recipes may appear.
   1a (--baseline only): the same from the flag-off boot. 1b: no deposits with the flag off.
2. Never earlier: the progression tier model (fork/notes/progression/tools/tiers.py), run on before and on the
   flag-on dump (deposits modeled at their minimum void miner tier): no item's first tier drops.
3. Never the only source: every output of a new recipe or deposit is reachable before, unless it is one of the
   fork's own new items (fork_ids.txt).
4. No progression items: no new recipe or deposit outputs anything matching forbidden.txt.
5. Bedrock fluids unchanged: fluid vein definitions are equal before, off and on, and infiniteBedrockOresFluids in
   every boot matches <ref>'s gtceu.yaml.

Each mode ends with "all checks ran": PASS when it got to the end, FAIL naming the exception and its checks.py
line when it crashed (so a crash is a failed run, never a pass). report.txt is deleted first, so a stale PASS is
never left behind.
"""
import json
import os
import pickle
import re
import subprocess
import sys
import traceback
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
TIERS_PY = HERE.parent / "notes" / "progression" / "tools" / "tiers.py"
TIERS = ["ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm", "uv", "uhv", "uev", "uiv", "uxv", "opv", "max"]
V = [8 * 4 ** i for i in range(15)]


def patterns(name):
    lines = (HERE / name).read_text(encoding="utf-8").splitlines()
    return [re.compile(x.strip()) for x in lines if x.strip() and not x.lstrip().startswith("#")]


MIN_RECIPES = 20000   # the pack loads about 69000; far fewer means the dump broke
FORBIDDEN = patterns("forbidden.txt")
FORK_IDS = patterns("fork_ids.txt")


def load(d):
    return {n: json.loads((d / f"{n}.json").read_text(encoding="utf-8"))
            for n in ("recipe_dump", "vein_dump", "world_dump")}


def canon(x):
    return json.dumps(x, sort_keys=True)


def normalized(x, tags):
    """A recipe's JSON with what varies between two boots of the same pack taken out: list order, and which of
    two equivalent tags an ingredient names (forge:dusts/quartz or forge:dusts/nether_quartz). Tags the dump
    resolved become their sorted item ids."""
    if isinstance(x, dict):
        t = x.get("tag")
        if isinstance(t, str) and len(x) <= 2 and t in tags:
            return {"items": sorted(tags[t].split())}
        return {k: normalized(v, tags) for k, v in x.items()}
    if isinstance(x, list):
        return sorted((normalized(v, tags) for v in x), key=canon)
    return x


def recipe_key(rec, tags):
    """What check 1 compares. GTM's generated recycling recipes (category *_recycling) get their outputs from
    material info that GTM works out differently on each boot: two boots with the flag off differed in about 200
    of them (foundation.md, section 6), and the arc furnace's oxygen input scales with those amounts. For those only
    the type, category and the recycled item count."""
    j = rec["json"]
    if str(j.get("category", "")).endswith("_recycling"):
        j = {"type": j.get("type"), "category": j.get("category"), "items": (j.get("inputs") or {}).get("item")}
    return canon(normalized(j, tags))


def outputs_of(recipe_json):
    """Item and fluid ids a recipe can output (GT outputs with chance 0 excluded), as i:/f: nodes."""
    found = set()
    id_re = re.compile(r"[a-z0-9_.-]+:[a-z0-9_/.-]+")

    def walk(x, bare_ok=False):
        # Ids come only from "item"/"id" (items) and "fluid" (fluids) fields. Other strings, such as an
        # ingredient's "type" (gtceu:sized) or a tag, are never ids. A bare id string counts only where a recipe
        # names its result directly ("result": "minecraft:stone", or a list of those).
        if isinstance(x, dict):
            for k, v in x.items():
                if k in ("item", "id") and isinstance(v, str):
                    if id_re.fullmatch(v):
                        found.add("i:" + v)
                elif k == "fluid" and isinstance(v, str):
                    if id_re.fullmatch(v):
                        found.add("f:" + v)
                elif isinstance(v, (dict, list)):
                    walk(v)
        elif isinstance(x, list):
            for v in x:
                walk(v, bare_ok)
        elif bare_ok and isinstance(x, str) and id_re.fullmatch(x):
            found.add("i:" + x)

    j = recipe_json
    if "outputs" in j and isinstance(j["outputs"], dict):  # GT recipe
        for kind in ("item", "fluid"):
            for e in j["outputs"].get(kind, []):
                if e.get("chance", 10000) != 0:
                    walk(e.get("content"))
        for kind in ("item", "fluid"):
            for e in (j.get("tickOutputs") or {}).get(kind, []):
                walk(e.get("content"))
    else:
        for k in ("result", "results", "output"):
            if k in j:
                walk(j[k], bare_ok=True)
    return found


def deposit_recipes(deposits):
    """Synthetic GT recipes that make each deposit's ores at its minimum tier, with its controller as a catalyst."""
    out = {}
    for d in deposits:
        tier = TIERS.index(d["minTier"])
        for dim in d["dimensions"] or ["minecraft:overworld"]:
            rid = f"forkres_deposit:{d['id']}@{dim}"
            out[rid] = {"id": rid, "type": "gtceu:forkres_deposit", "json": {
                "type": "gtceu:forkres_deposit", "duration": 1,
                "inputs": {"item": [{"content": {"item": d["controller"]}, "chance": 0}]},
                "outputs": {"item": [{"content": {"item": o}} for o in d["outputs"]]},
                "tickInputs": {"eu": [{"content": V[tier]}]},
                "recipeConditions": [{"type": "dimension", "dimension": dim}],
            }}
    return out


def run_model(dump_dir):
    env = dict(os.environ, NOPARTRECYCLE="1")
    log = subprocess.run([sys.executable, str(TIERS_PY), str(dump_dir / "recipe_dump.json"), str(dump_dir / "model.pkl")],
                         env=env, capture_output=True, text=True)
    (dump_dir / "model.log").write_text(log.stdout + log.stderr, encoding="utf-8")
    if log.returncode != 0:
        raise RuntimeError(f"tiers.py failed on {dump_dir}:\n{log.stderr[-2000:]}")
    with open(dump_dir / "model.pkl", "rb") as f:
        return pickle.load(f)


class Report:
    def __init__(self):
        self.lines, self.failed = [], False

    def check(self, name, ok, detail):
        self.failed |= not ok
        self.lines.append(f"  [{'PASS' if ok else 'FAIL'}] {name}: {detail}")

    def note(self, text):
        self.lines.append(f"         {text}")


def kubejs_errors(logs):
    """ERROR and FATAL lines of a boot's KubeJS startup and server logs, or None if the logs are missing."""
    files = [logs / "startup.log", logs / "server.log"]
    if not all(f.exists() for f in files):
        return None
    return [line.strip() for f in files for line in f.read_text(encoding="utf-8", errors="replace").splitlines()
            if re.search(r"\[(ERROR|FATAL)\]", line)]


def hex_color(v):
    """A color as 6 uppercase hex digits, or None if it can't be read.

    Casing colors reach the dump through KubeJS, which turns a hex string made only of decimal digits ("323232" in
    casings.json) into the number 323232: the same digits read as decimal, not the RGB value 0x323232 (3289650).
    So an int from 0 to 999999 is read back as its digits; any other int can only be an RGB value. Anything else
    (a float, from digits with an E such as "1E5000") is unreadable."""
    if isinstance(v, bool):
        return None
    if isinstance(v, int):
        s = str(v) if 0 <= v <= 999_999 else format(v & 0xFFFFFF, "X")
    elif isinstance(v, str):
        s = v.strip().upper().removeprefix("#").removeprefix("0X")
    else:
        return None
    s = s.zfill(6)
    return s if re.fullmatch(r"[0-9A-F]{6}", s) else None


def crash_detail(e):
    """One line naming an exception and where in checks.py it was raised."""
    frames = [f for f in traceback.extract_tb(e.__traceback__) if f.filename == __file__] or \
        traceback.extract_tb(e.__traceback__)[-1:]
    where = f" at checks.py:{frames[-1].lineno} in {frames[-1].name}" if frames else ""
    return f"checks.py crashed{where}: {type(e).__name__}: {e}"


def first_tier_name(t):
    return TIERS[t] if t is not None else "never"


def check_mode(out, mode, rep, baseline=None):
    """Checks one pack mode. With baseline=None the "before" of checks 1 to 5 is the branch booted with the flag
    off; with baseline=<ref> it is <ref> booted as it is (out/<mode>/base), which also sees what the branch
    registers at startup whatever the flag (new materials and their generated recipes, changed material flags,
    ungated fluid veins): those are in both of the branch's boots, so off against on never shows them."""
    off, on = load(out / mode / "off"), load(out / mode / "on")
    base = load(out / mode / "base") if baseline else None
    before, bdir, bname = (base, "base", baseline) if baseline else (off, "off", "the flag off")
    rep.lines.append(f"\n== {mode} (pack mode {on['world_dump']['packMode']}; flag off={off['world_dump']['doForkResources']}, "
                     f"on={on['world_dump']['doForkResources']}" + (f"; before = {baseline}" if baseline else "") + ")")
    if off["world_dump"]["doForkResources"] or not on["world_dump"]["doForkResources"]:
        rep.check("setup", False, "the off dump must have the flag off and the on dump on")
        return
    rb, roff, ron = before["recipe_dump"]["recipes"], off["recipe_dump"]["recipes"], on["recipe_dump"]["recipes"]

    # 0. The dumps are whole: an empty or partial dump would let every check below pass vacuously.
    problems = []
    dumps = ([("base", base)] if baseline else []) + [("off", off), ("on", on)]
    for flag, d in dumps:
        recipes = d["recipe_dump"]["recipes"]
        failed = int(float(d["recipe_dump"].get("failed", 0)))
        if len(recipes) < MIN_RECIPES:
            problems.append(f"{flag}: only {len(recipes)} recipes (expected at least {MIN_RECIPES})")
        if failed:
            problems.append(f"{flag}: {failed} recipes failed to dump")
        if not d["vein_dump"].get("veins"):
            problems.append(f"{flag}: no GT ore veins")
        if (out / mode / flag / "world_error.json").exists():
            problems.append(f"{flag}: world dump error, see world_error.json")
        # A script that throws loses its recipes quietly, and then every check below passes with "0 new". The
        # pack's own baseline is 0 KubeJS error lines in every mode, so any error fails.
        errors = kubejs_errors(out / mode / flag / "logs")
        if errors is None:
            problems.append(f"{flag}: no KubeJS logs (logs/startup.log, logs/server.log)")
        elif errors:
            problems.append(f"{flag}: {len(errors)} KubeJS error lines, first: {errors[0][:200]}")
    rep.check("0 dumps complete", not problems,
              "; ".join(problems) or ", ".join(f"{len(d['recipe_dump']['recipes'])} recipes {f}" for f, d in dumps)
              + f", nothing failed to dump; {len(on['vein_dump']['veins'])} ore veins")
    if problems:
        return

    # 1. Nothing changed: every recipe of the "before" dump is in the flag-on dump, unchanged. New ones may appear.
    def compare(rb_, tb_, label, what):
        missing_ = sorted(r for r in rb_ if r not in ron)
        changed_ = sorted(r for r in rb_ if r in ron and recipe_key(rb_[r], tb_) != recipe_key(ron[r], ton))
        new_ = sorted(r for r in ron if r not in rb_)
        rep.check(label, not missing_ and not changed_,
                  f"{len(rb_)} recipes {what}; {len(missing_)} missing, {len(changed_)} changed with the flag on; "
                  f"{len(new_)} new")
        for r in (missing_ + changed_)[:20]:
            rep.note(("missing: " if r in missing_ else "changed: ") + r)
        return new_

    ton = on["recipe_dump"].get("tags", {})
    new = compare(rb, before["recipe_dump"].get("tags", {}), "1 nothing changed", f"before ({bname})")
    recycling = sum(1 for r in rb.values() if str(r["json"].get("category", "")).endswith("_recycling"))
    rep.note(f"{recycling} GTM recycling recipes compared on the recycled item only (amounts vary between boots)")
    for r in new[:40]:
        rep.note("new: " + r)
    if baseline:
        # The flag must still give back what the branch has without it.
        compare(roff, off["recipe_dump"].get("tags", {}), "1a flag off against on", "with the flag off")
        # In the branch even with the flag off, but not in the ref: generated by something the branch registers
        # (fine for a new material's own recipes) or a recipe the flag fails to gate. Checks 2 to 4 cover them.
        ungated = sorted(r for r in roff if r not in rb)
        rep.note(f"{len(ungated)} recipes in the branch with the flag off but not in {baseline} (registrations or "
                 "ungated recipes; checks 2 to 4 cover them)")
        for r in ungated[:20]:
            rep.note("not gated by the flag: " + r)

    # Deposits are content like recipes: the flag gates them, so with it off there must be none.
    off_deposits = [d["id"] for d in off["world_dump"]["deposits"]]
    rep.check("1b no deposits with the flag off", not off_deposits,
              f"{len(off_deposits)} bedrock ore deposits with the flag off"
              + (": " + ", ".join(off_deposits[:20]) if off_deposits else ""))

    deposits = on["world_dump"]["deposits"]
    untiered = [f"{d['id']} (minTier {d.get('minTier')!r}, controller {d.get('controller')!r})" for d in deposits
                if d.get("minTier") not in TIERS or not d.get("controller")]
    if untiered:
        rep.check("2 never earlier", False, "deposits without a valid ForkResServer.depositMinTier entry (minTier "
                  "is a lowercase tier name such as \"hv\", controller a machine id): " + "; ".join(untiered))
        return

    # 2. Never earlier: the tier model on the "before" dump and on the flag-on dump plus deposits.
    model_on_dir = out / mode / "on_model"
    model_on_dir.mkdir(exist_ok=True)
    dump_on = dict(on["recipe_dump"])
    dump_on["recipes"] = dict(ron, **deposit_recipes(deposits))
    (model_on_dir / "recipe_dump.json").write_text(json.dumps(dump_on), encoding="utf-8")
    (model_on_dir / "vein_dump.json").write_text(json.dumps(on["vein_dump"]), encoding="utf-8")
    with ThreadPoolExecutor(2) as pool:
        m_off, m_on = pool.map(run_model, [out / mode / bdir, model_on_dir])
    f_off, f_on = m_off["first"], m_on["first"]
    earlier = sorted((n, f_off[n], f_on[n]) for n in f_off if n in f_on and f_on[n] < f_off[n])
    rep.check("2 never earlier", not earlier,
              f"{len(f_off)} items reached before ({bname}), {len(f_on)} with the flag on; {len(earlier)} reached earlier")
    for n, a, b in earlier[:20]:
        rep.note(f"earlier: {n} {first_tier_name(a)} -> {first_tier_name(b)}")

    # 3 and 4 look at what the new recipes and deposits output.
    made = {}
    for r in new:
        for o in outputs_of(ron[r]["json"]):
            made.setdefault(o, r)
    for d in deposits:
        for o in d["outputs"]:
            made.setdefault("i:" + o, "deposit " + d["id"])
    off_text = json.dumps(before["recipe_dump"])
    only_new, fork_own = [], []
    for o, src in sorted(made.items()):
        if o in f_off:
            continue
        bare = o.split(":", 1)[1]
        if f'"{bare}"' not in off_text and any(p.search(bare) for p in FORK_IDS):
            fork_own.append(o)
        else:
            only_new.append((o, src))
    rep.check("3 never the only source", not only_new,
              f"{len(made)} outputs; {len(made) - len(only_new) - len(fork_own)} reachable before ({bname}), "
              f"{len(fork_own)} the fork's own new items, {len(only_new)} only from the fork")
    for o, src in only_new[:20]:
        rep.note(f"only from the fork: {o} (from {src})")
    for o in fork_own[:20]:
        rep.note(f"fork's own: {o}")

    bad = sorted((o, src) for o, src in made.items() if any(p.search(o.split(":", 1)[1]) for p in FORBIDDEN))
    rep.check("4 no progression items", not bad, f"{len(made)} outputs checked against {len(FORBIDDEN)} patterns")
    for o, src in bad[:20]:
        rep.note(f"forbidden: {o} (from {src})")

    # 5. Bedrock fluids unchanged: the fluid veins before and with the flag on (and off), and
    # infiniteBedrockOresFluids in every boot equal to the ref's gtceu.yaml.
    fv_before, fv_off, fv_on = before["world_dump"]["fluidVeins"], off["world_dump"]["fluidVeins"], on["world_dump"]["fluidVeins"]
    base_yaml = (out / "base" / f"{mode}.gtceu.yaml").read_text(encoding="utf-8")
    base_inf = re.search(r"^\s*infiniteBedrockOresFluids:\s*(\w+)", base_yaml, re.M).group(1) == "true"
    cfg_off, cfg_on = off["world_dump"]["config"], on["world_dump"]["config"]
    same = canon(fv_before) == canon(fv_on) == canon(fv_off)
    infs = {d["world_dump"]["config"]["infiniteBedrockOresFluids"] for _, d in dumps}
    inf_ok = infs == {base_inf}
    rep.check("5 bedrock fluids unchanged", same and inf_ok,
              f"{len(fv_before)} fluid veins before, {len(fv_on)} with the flag on, {'equal' if same else 'DIFFERENT'}; "
              f"infiniteBedrockOresFluids {sorted(infs)} ({baseline or 'main'}: {base_inf})")
    if not same:
        ids_b, ids_on = {v["id"]: canon(v) for v in fv_before}, {v["id"]: canon(v) for v in fv_on}
        for i in sorted(set(ids_b) | set(ids_on))[:200]:
            if ids_b.get(i) != ids_on.get(i):
                rep.note(f"fluid vein differs: {i}")

    # Not spec checks: facts worth seeing.
    rep.note(f"doBedrockOres {cfg_on['doBedrockOres']}, bedrockOreDistance {cfg_on['bedrockOreDistance']}, "
             f"drop prefix {cfg_on['bedrockOreDropTagPrefix']}; {len(deposits)} deposits")
    casings = on["world_dump"].get("casingColors", {})
    unknown = sorted(f"{cid} ({c['material']})" for cid, c in casings.items() if c["actual"] is None)
    # Not in spec section 8, but a tier casing must be made of a real GT material (ForkRes.tierCasing can't check
    # it: blocks register before materials).
    rep.check("casing materials exist", not unknown,
              f"{len(casings)} casings in casings.json" + (f"; unknown materials: {', '.join(unknown)}" if unknown else ""))
    for cid, c in sorted(casings.items()):
        if c["actual"] is None:
            continue
        want, got = hex_color(c["expected"]), hex_color(c["actual"])
        if want is None or got is None:
            rep.note(f"warning: casing {cid}: can't read its colors (casings.json {c['expected']!r}, "
                     f"game {c['actual']!r})")
        elif want != got:
            rep.note(f"warning: casing {cid} is baked #{want} but {c['material']} is #{got} in game")
    rep.check("all checks ran", True, f"checks 0 to 5 finished for {mode}")


def main():
    args = sys.argv[1:]
    baseline = None
    if "--baseline" in args:
        i = args.index("--baseline")
        baseline = args[i + 1]
        del args[i:i + 2]
    if len(args) < 2:
        sys.exit(__doc__)
    out = Path(args[0])
    report = out / "report.txt"
    report.unlink(missing_ok=True)  # an earlier run's RESULT must never stand in for this one
    rep = Report()
    try:
        for mode in args[1:]:
            try:
                check_mode(out, mode, rep, baseline)
            except Exception as e:  # a broken dump or a bug here is a failed run, never a pass
                traceback.print_exc()
                rep.check("all checks ran", False, f"{crash_detail(e)}; the checks after it did not run for {mode}")
    except BaseException as e:  # anything else (an interrupt, a crash between modes) still writes a FAIL
        traceback.print_exc()
        rep.check("all checks ran", False, crash_detail(e))
    rep.lines.append("\nRESULT: " + ("FAIL" if rep.failed else "PASS"))
    text = "\n".join(rep.lines).lstrip("\n")
    report.write_text(text + "\n", encoding="utf-8")
    print(text)
    sys.exit(1 if rep.failed else 0)


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except BaseException:  # main() itself failed, for example writing the report: no report, exit 1
        traceback.print_exc()
        print("\nRESULT: FAIL (checks.py crashed; see the traceback above)")
        sys.exit(1)
