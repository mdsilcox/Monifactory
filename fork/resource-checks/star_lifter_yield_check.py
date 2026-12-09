"""Star lifter rules on the check harness's dumps, beside checks.py's spec section 8 checks.

    python star_lifter_yield_check.py <out dir> <mode> [<mode> ...]

<out dir> is the harness's out folder (run.sh writes <out dir>/<mode>/{off,on}/recipe_dump.json). Exits 1 if
any rule fails. Standard library only. It replaces star_lifter_check.py after the owner's round 1 feedback
(2026-12-08): "It needs to produce far more resources, a larger variety of resources far quicker."

1. Flag off, none of the star lifter's recipes exist.
2. Flag on, the star lifter runs one recipe per depth (shallow, middle, deep), each picked by its own programmed
   circuit, each only in Mercury orbit, each burning containment fluid into that depth's stellar plasma and
   carrying the render's data (depth and colors), each run over in 5 s at most. The deep recipe needs the Mk II.
3. Each plasma separates in a centrifuge into at least two fractions, each picked by its own circuit. Across its
   fractions each depth still makes every product of spec section 5 and at least 8 materials in all. Neutronium
   comes only from the deep layer, only as a chanced small dust.
4. The containment fluid and both controllers have a recipe.
5. Separation is cheap next to lifting: separating 1000 mB costs at most a quarter of the EU it took to lift it.
6. Never a power plant: the GT plasmas a fraction makes, burned in a plasma generator, give back at most a third
   of the EU it took to lift and separate them.
"""
import json
import re
import sys
from pathlib import Path

LANE = "/fork_resources/star_lifter/"
DIMENSION = "ad_astra:mercury_orbit"
DEPTHS = ["shallow", "middle", "deep"]
# Spec section 5: the products each depth must still make, as GT material names.
SPEC_PRODUCTS = {
    "shallow": {"hydrogen", "helium", "helium_3"},
    "middle": {"carbon", "nitrogen", "oxygen", "neon", "magnesium", "silicon"},
    "deep": {"iron", "nickel", "platinum_group_sludge", "gold", "uranium", "neutronium"},
}
MIN_MATERIALS = 8
MAX_LIFT_TICKS = 100
CONTROLLERS = ["gtceu:star_lifter", "gtceu:star_lifter_mk2"]
CONTAINMENT = "kubejs:stellar_containment_fluid"


def plasma(depth):
    return f"kubejs:stellar_plasma_{depth}"


def entries(j, side, kind):
    s = j.get(side)
    # A few non-GT recipe types in the dump store a side as a list; they have no GT entries to read.
    return (s.get(kind) or []) if isinstance(s, dict) else []


def ids_in(x):
    """Every item and fluid id named anywhere under x."""
    found = []
    if isinstance(x, dict):
        for k in ("item", "fluid"):
            if isinstance(x.get(k), str):
                found.append(x[k])
        for v in x.values():
            found += ids_in(v)
    elif isinstance(x, list):
        for v in x:
            found += ids_in(v)
    return found


def material(item_id):
    """gtceu:small_neutronium_dust -> neutronium; gtceu:helium_plasma -> helium; gtceu:helium_3 -> helium_3."""
    name = item_id.split(":", 1)[1]
    name = re.sub(r"^(small|tiny)_", "", name)
    return re.sub(r"_(dust|plasma)$", "", name)


def circuit_of(j):
    for e in entries(j, "inputs", "item"):
        c = e.get("content") or {}
        # The dump wraps the circuit in a sized ingredient: {"type": "gtceu:sized", "ingredient": {...}}.
        if c.get("type") == "gtceu:sized":
            c = c.get("ingredient") or {}
        if c.get("type") == "gtceu:circuit":
            return c.get("configuration")
    return None


def eu_per_tick(j, side="tickInputs"):
    total = 0
    for e in entries(j, side, "eu"):
        c = e.get("content")
        if isinstance(c, (int, float)):
            total += c
        elif isinstance(c, dict):
            total += (c.get("voltage") or 0) * (c.get("amperage") or 1)
    return total


def fluid_amounts(j, side):
    """{fluid id: mB} for one side of a recipe. A fluid tag forge:x counts as gtceu:x (GT's fuels name a tag)."""
    out = {}
    for e in entries(j, side, "fluid"):
        c = e.get("content") or {}
        for v in c.get("value") or []:
            fluid = v.get("fluid")
            if not isinstance(fluid, str) and isinstance(v.get("tag"), str) and v["tag"].startswith("forge:"):
                fluid = "gtceu:" + v["tag"].split(":", 1)[1]
            if isinstance(fluid, str):
                out[fluid] = out.get(fluid, 0) + (c.get("amount") or 0)
    return out


def plasma_generator_eu(recipes):
    """EU a plasma generator makes per mB of each fuel, read from the dump."""
    eu = {}
    for r in recipes.values():
        if "plasma_generator" not in (r.get("type") or ""):
            continue
        j = r.get("json") or {}
        made = eu_per_tick(j, "tickOutputs") * (j.get("duration") or 0)
        for fluid, mb in fluid_amounts(j, "inputs").items():
            if mb > 0 and made > 0:
                eu[fluid] = made / mb
    return eu


class Report:
    def __init__(self):
        self.failed = 0

    def check(self, name, ok, detail=""):
        print(f"  [{'PASS' if ok else 'FAIL'}] {name}" + (f": {detail}" if detail and not ok else ""))
        self.failed += 0 if ok else 1


def check_mode(out, mode, rep):
    print(f"== {mode}")
    off = json.loads((out / mode / "off" / "recipe_dump.json").read_text(encoding="utf-8"))["recipes"]
    on = json.loads((out / mode / "on" / "recipe_dump.json").read_text(encoding="utf-8"))["recipes"]

    lane_off = sorted(r for r in off if LANE in r)
    rep.check("1. flag off: no star lifter recipes", not lane_off, ", ".join(lane_off[:5]))

    # The recipe type is on the dump record; the recipe json inside says "unknown".
    lane = {rid: dict(r["json"], type=r.get("type")) for rid, r in on.items() if LANE in rid}
    lifts = {rid: j for rid, j in lane.items() if j.get("type") == "gtceu:star_lifter"}
    rep.check("2. one star lifter recipe per depth", len(lifts) == len(DEPTHS), ", ".join(sorted(lifts)))
    circuits = set()
    lift_of = {}
    for depth_no, depth in enumerate(DEPTHS, 1):
        found = [(rid, j) for rid, j in lifts.items() if (j.get("data") or {}).get("forkres_depth") == depth_no]
        if len(found) != 1:
            rep.check(f"2. {depth}: exactly one recipe with forkres_depth {depth_no}", False, str(len(found)))
            continue
        rid, j = found[0]
        lift_of[depth] = j
        data = j.get("data") or {}
        conds = j.get("recipeConditions") or []
        circuits.add(circuit_of(j))
        rep.check(f"2. {depth}: only in Mercury orbit",
                  any(c.get("type") == "dimension" and c.get("dimension") == DIMENSION for c in conds), str(conds))
        rep.check(f"2. {depth}: picked by a programmed circuit", circuit_of(j) is not None)
        rep.check(f"2. {depth}: burns containment fluid", CONTAINMENT in ids_in(entries(j, "inputs", "fluid")))
        outs = ids_in(j.get("outputs"))
        rep.check(f"2. {depth}: makes {plasma(depth)} and nothing else", outs == [plasma(depth)], str(outs))
        colors = data.get("forkres_colors") or []
        rep.check(f"2. {depth}: render colors (star, corona, streams)", len(colors) >= 4, str(colors))
        need = 2 if depth == "deep" else 1
        rep.check(f"2. {depth}: needs Mk {'II' if need == 2 else 'I'} or better",
                  int(data.get("forkres_min_tier", 1)) == need, str(data.get("forkres_min_tier")))
        rep.check(f"2. {depth}: a run is over in {MAX_LIFT_TICKS // 20} s at most",
                  0 < (j.get("duration") or 0) <= MAX_LIFT_TICKS, str(j.get("duration")))
    rep.check("2. each depth has its own circuit", len(circuits) == len(DEPTHS) and None not in circuits,
              str(circuits))

    turbine = plasma_generator_eu(on)
    rep.check("6. plasma generator fuels read from the dump", len(turbine) > 0)
    for depth in DEPTHS:
        seps = [(rid, j) for rid, j in lane.items()
                if plasma(depth) in ids_in(entries(j, "inputs", "fluid")) and j.get("type") != "gtceu:star_lifter"]
        sep_circuits = [circuit_of(j) for _, j in seps]
        rep.check(f"3. {depth}: at least two separation fractions, each with its own circuit",
                  len(seps) >= 2 and None not in sep_circuits and len(set(sep_circuits)) == len(seps),
                  str([(r, c) for (r, _), c in zip(seps, sep_circuits)]))
        made = set()
        for _, j in seps:
            made |= {material(i) for i in ids_in(j.get("outputs"))}
        rep.check(f"3. {depth}: still makes every spec section 5 product", SPEC_PRODUCTS[depth] <= made,
                  f"missing {sorted(SPEC_PRODUCTS[depth] - made)}")
        rep.check(f"3. {depth}: at least {MIN_MATERIALS} materials", len(made) >= MIN_MATERIALS, str(sorted(made)))
        for rid, j in seps:
            neut = [e for e in entries(j, "outputs", "item") + entries(j, "outputs", "fluid")
                    if "neutronium" in json.dumps(e)]
            ok = all(depth == "deep" and "small_neutronium_dust" in json.dumps(e)
                     and 0 < int(e.get("chance", 10000)) < 10000 for e in neut)
            rep.check(f"3. {rid}: neutronium only from the deep layer, as a chanced small dust", ok,
                      json.dumps(neut)[:300])

        lift = lift_of.get(depth)
        if lift is None:
            continue
        lifted = fluid_amounts(lift, "outputs").get(plasma(depth), 0)
        if lifted <= 0:
            rep.check(f"5. {depth}: plasma lifted read from the dump", False)
            continue
        for rid, j in seps:
            sep_in = fluid_amounts(j, "inputs").get(plasma(depth), 0)
            lift_eu = eu_per_tick(lift) * lift["duration"] * sep_in / lifted
            sep_eu = eu_per_tick(j) * (j.get("duration") or 0)
            rep.check(f"5. {rid}: separating costs at most a quarter of lifting", 0 < sep_eu <= lift_eu / 4,
                      f"{sep_eu / 1e6:.1f}M EU against {lift_eu / 1e6:.1f}M EU to lift {sep_in} mB")
            back = sum(mb * turbine.get(f, 0) for f, mb in fluid_amounts(j, "outputs").items())
            print(f"  {rid}: lift {lift_eu / 1e6:.1f}M + separate {sep_eu / 1e6:.1f}M EU per {sep_in} mB, "
                  f"plasmas give back {back / 1e6:.1f}M EU")
            rep.check(f"6. {rid}: its plasmas give back at most a third of the EU", back <= (lift_eu + sep_eu) / 3,
                      f"{back / 1e6:.1f}M EU back for {(lift_eu + sep_eu) / 1e6:.1f}M EU")

    made = set()
    for j in lane.values():
        made.update(ids_in(j.get("outputs")))
    for target in [CONTAINMENT] + CONTROLLERS:
        rep.check(f"4. {target} has a recipe", target in made)


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    out = Path(sys.argv[1])
    rep = Report()
    for mode in sys.argv[2:]:
        check_mode(out, mode, rep)
    print(f"star lifter: {'PASS' if rep.failed == 0 else f'FAIL ({rep.failed})'}")
    sys.exit(1 if rep.failed else 0)


if __name__ == "__main__":
    main()
