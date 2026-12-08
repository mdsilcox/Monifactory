"""Star lifter (lane E3) rules on the check harness's dumps, beside checks.py's spec section 8 checks.

    python star_lifter_check.py <out dir> <mode> [<mode> ...]

<out dir> is the harness's out folder (run.sh writes <out dir>/<mode>/{off,on}/recipe_dump.json). Exits 1 if
any rule fails. Standard library only. The rules, from spec section 5 and the E3 brief:

1. Flag off, none of the star lifter's recipes exist.
2. Flag on, the star lifter runs one recipe per depth (shallow, middle, deep), each picked by its own programmed
   circuit, each only in Mercury orbit (dimension condition), each burning containment fluid into that depth's
   stellar plasma, and each carrying the render's data (depth and colors). The deep recipe needs the Mk II.
3. Each plasma has one separation recipe, whose products are exactly the spec's table for that depth; the deep
   one makes only a little neutronium (a chanced small dust).
4. The containment fluid and both controllers have a recipe.
5. The middle layer is a bulk source, never a cheaper one: lifting and separating 1000 mB of radiative plasma,
   with its EU split evenly over every unit it yields (a dust or 1000 mB), costs at least as much per unit as the
   cheapest existing machine step that makes each of its products. Form conversions (packing small dusts,
   macerating ingots, extracting solidified neon) are not routes and don't count.
"""
import json
import re
import sys
from pathlib import Path

LANE = "/fork_resources/star_lifter/"
DIMENSION = "ad_astra:mercury_orbit"
DEPTHS = ["shallow", "middle", "deep"]
# Spec section 5: the products of each depth, as GT material names.
PRODUCTS = {
    "shallow": {"hydrogen", "helium", "helium_3"},
    "middle": {"carbon", "nitrogen", "oxygen", "neon", "magnesium", "silicon"},
    "deep": {"iron", "nickel", "platinum_group_sludge", "gold", "uranium", "neutronium"},
}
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
    """gtceu:small_neutronium_dust -> neutronium; gtceu:helium_3 (a fluid) -> helium_3."""
    name = item_id.split(":", 1)[1]
    name = re.sub(r"^(small|tiny)_", "", name)
    return re.sub(r"_dust$", "", name)


def circuit_of(j):
    for e in entries(j, "inputs", "item"):
        c = e.get("content") or {}
        # The dump wraps the circuit in a sized ingredient: {"type": "gtceu:sized", "ingredient": {...}}.
        if c.get("type") == "gtceu:sized":
            c = c.get("ingredient") or {}
        if c.get("type") == "gtceu:circuit":
            return c.get("configuration")
    return None


FORM_PREFIX = r"^(small|tiny|double|dense|pure|impure|crushed|refined|purified|solidified|liquid|frozen)_"
FORM_SUFFIX = r"_(dust|ingot|plate|block|nugget|rod|long_rod|gem|foil|bolt|screw|ring|gear|small_gear|frame|wire|" \
              r"fine_wire|spring|round|plasma)$"


def base_name(name):
    """The material a form names: silicon_ingot, small_carbon_dust and solidified_neon all give the bare material."""
    name = name.split(":", 1)[-1].split("/")[-1]
    name = re.sub(FORM_PREFIX, "", name)
    name = re.sub(FORM_PREFIX, "", name)
    return re.sub(FORM_SUFFIX, "", name)


def input_names(j):
    names = []

    def walk(x):
        if isinstance(x, dict):
            for k in ("item", "fluid", "tag"):
                if isinstance(x.get(k), str):
                    names.append(x[k])
            for v in x.values():
                walk(v)
        elif isinstance(x, list):
            for v in x:
                walk(v)
    walk(j.get("inputs"))
    return names


def eu_per_tick(j):
    total = 0
    for e in entries(j, "tickInputs", "eu"):
        c = e.get("content")
        if isinstance(c, (int, float)):
            total += c
        elif isinstance(c, dict):
            total += (c.get("voltage") or 0) * (c.get("amperage") or 1)
    return total


def chance_of(e):
    """An output's chance out of 1. Chance 0 means never (as checks.py reads it), a missing chance always."""
    chance = e.get("chance")
    return 1.0 if chance is None else chance / 10000


def units_made(j, mat):
    """How many units of material mat a recipe makes: a dust or ingot counts 1 (a small dust 1/4, a tiny one 1/9),
    a fluid 1 per 1000 mB, chanced outputs by their chance."""
    per_item = {f"{mat}_dust": 1.0, f"{mat}_ingot": 1.0, f"small_{mat}_dust": 0.25, f"tiny_{mat}_dust": 1 / 9}
    units = 0.0
    for e in entries(j, "outputs", "item"):
        c = e.get("content") or {}
        item = (c.get("ingredient") or {}).get("item") or c.get("item")
        if item and item.startswith("gtceu:") and item.split(":")[1] in per_item:
            units += (c.get("count") or 1) * per_item[item.split(":")[1]] * chance_of(e)
    for e in entries(j, "outputs", "fluid"):
        c = e.get("content") or {}
        if any(v.get("fluid") == f"gtceu:{mat}" for v in c.get("value") or []):
            units += (c.get("amount") or 0) / 1000 * chance_of(e)
    return units


def cheapest_route(recipes, mat):
    """The lowest EU per unit of mat among recipes outside this lane that don't just change its form."""
    best = None
    for rid, r in recipes.items():
        j = r.get("json") or {}
        if LANE in rid or r.get("type") == "gtceu:packer":
            continue
        made = units_made(j, mat)
        if made <= 0 or not j.get("duration"):
            continue
        if any(base_name(n) == mat for n in input_names(j)):
            continue
        cost = eu_per_tick(j) * j["duration"] / made
        if cost > 0 and (best is None or cost < best[0]):
            best = (cost, rid)
    return best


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
    for depth_no, depth in enumerate(DEPTHS, 1):
        found = [(rid, j) for rid, j in lifts.items() if (j.get("data") or {}).get("forkres_depth") == depth_no]
        if len(found) != 1:
            rep.check(f"2. {depth}: exactly one recipe with forkres_depth {depth_no}", False, str(len(found)))
            continue
        rid, j = found[0]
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
    rep.check("2. each depth has its own circuit", len(circuits) == len(DEPTHS) and None not in circuits,
              str(circuits))

    for depth in DEPTHS:
        seps = [(rid, j) for rid, j in lane.items()
                if plasma(depth) in ids_in(entries(j, "inputs", "fluid")) and j.get("type") != "gtceu:star_lifter"]
        if len(seps) != 1:
            rep.check(f"3. {depth}: exactly one separation recipe", False, str([r for r, _ in seps]))
            continue
        rid, j = seps[0]
        made = {material(i) for i in ids_in(j.get("outputs"))}
        rep.check(f"3. {depth}: products match the spec table", made == PRODUCTS[depth],
                  f"extra {sorted(made - PRODUCTS[depth])}, missing {sorted(PRODUCTS[depth] - made)}")
        if depth == "deep":
            neut = [e for e in entries(j, "outputs", "item") if "neutronium" in json.dumps(e)]
            ok = len(neut) == 1 and "small_neutronium_dust" in json.dumps(neut[0]) \
                and 0 < int(neut[0].get("chance", 10000)) < 10000
            rep.check("3. deep: only a little neutronium (one chanced small dust)", ok, json.dumps(neut)[:300])

    made = set()
    for j in lane.values():
        made.update(ids_in(j.get("outputs")))
    for target in [CONTAINMENT] + CONTROLLERS:
        rep.check(f"4. {target} has a recipe", target in made)

    lift = next((j for j in lifts.values() if (j.get("data") or {}).get("forkres_depth") == 2), None)
    sep = next((j for j in lane.values() if j.get("type") != "gtceu:star_lifter"
                and plasma("middle") in ids_in(entries(j, "inputs", "fluid"))), None)
    if lift is None or sep is None:
        rep.check("5. middle: lift and separation recipes found", False)
        return
    lifted = sum((e.get("content") or {}).get("amount") or 0 for e in entries(lift, "outputs", "fluid"))
    sep_in = sum((e.get("content") or {}).get("amount") or 0 for e in entries(sep, "inputs", "fluid"))
    units = sum(units_made(sep, m) for m in PRODUCTS["middle"])
    readable = lifted > 0 and sep_in > 0 and units > 0 and lift.get("duration") and sep.get("duration")
    rep.check("5. middle: plasma lifted, plasma separated and products all read from the dump", bool(readable),
              f"lifted {lifted}, separated {sep_in}, units {units}")
    if not readable:
        return
    cost = eu_per_tick(lift) * lift["duration"] * sep_in / lifted + eu_per_tick(sep) * sep["duration"]
    per_unit = cost / units
    print(f"  middle: {cost / 1e6:.1f}M EU per {sep_in} mB for {units:g} units, {per_unit / 1e6:.2f}M EU a unit")
    for mat in sorted(PRODUCTS["middle"]):
        best = cheapest_route(on, mat)
        if best is None:
            rep.check(f"5. middle: {mat} has no other route to undercut", True)
            continue
        rep.check(f"5. middle: {mat} no cheaper than {best[1]} ({best[0]:,.0f} EU a unit)", per_unit >= best[0],
                  f"{per_unit:,.0f} EU a unit here")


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
