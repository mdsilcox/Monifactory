"""Self-test for check 1 (nothing changed), on the last Normal mode dumps of run.sh.

    python selftest_check1.py <out dir> <repo>

Doctored copies of the real on dump must fail (a changed recipe, a changed recycled item, a removed recipe); the
untouched dump and a recycling output amount change (what varies between boots anyway) must pass. Prints one line
per case, "ok" or "BAD". run.sh runs it in Docker with --selftest.
"""
import copy
import json
import shutil
import subprocess
import sys
from pathlib import Path

out, repo = Path(sys.argv[1]), Path(sys.argv[2])
src = out / "normal"
on = json.loads((src / "on" / "recipe_dump.json").read_text())
recs = on["recipes"]
plain = next(k for k, r in recs.items() if r["json"].get("type") == "gtceu:assembler")
recyc = next(k for k, r in recs.items() if str(r["json"].get("category", "")).endswith("_recycling"))


def bump_duration(d):
    d["recipes"][plain]["json"]["duration"] = d["recipes"][plain]["json"].get("duration", 0) + 1


def recycling_input(d):
    d["recipes"][recyc]["json"]["inputs"]["item"][0]["content"]["count"] = 99


def recycling_output(d):
    o = d["recipes"][recyc]["json"]["outputs"]["item"][0]["content"]
    o["count"] = o.get("count", 1) + 5


def drop(d):
    del d["recipes"][plain]


cases = {"untouched": (None, "PASS"), "assembler duration +1": (bump_duration, "FAIL"),
         "recycling input changed": (recycling_input, "FAIL"), "assembler recipe removed": (drop, "FAIL"),
         "recycling output amount (boot noise)": (recycling_output, "PASS")}
bad = 0
for name, (fn, want) in cases.items():
    t = out / "selftest"
    shutil.rmtree(t, ignore_errors=True)
    shutil.copytree(src, t / "normal")
    (t / "base").mkdir()
    shutil.copy(out / "base" / "normal.gtceu.yaml", t / "base" / "normal.gtceu.yaml")
    if fn:
        d = copy.deepcopy(on)
        fn(d)
        (t / "normal" / "on" / "recipe_dump.json").write_text(json.dumps(d))
    r = subprocess.run([sys.executable, str(repo / "fork/resource-checks/checks.py"), str(t), "normal"],
                       capture_output=True, text=True)
    line = next(l for l in r.stdout.splitlines() if "1 nothing changed" in l)
    got = "PASS" if "[PASS]" in line else "FAIL"
    bad += got != want
    print(f"{'ok ' if got == want else 'BAD'} {name}: expected {want}, got {got} | {line.strip()[:110]}")
shutil.rmtree(out / "selftest", ignore_errors=True)
sys.exit(1 if bad else 0)
