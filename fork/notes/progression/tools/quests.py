"""Parse FTB Quests SNBT chapters and summarize progression structure."""
import json, re, sys, glob, os
from collections import Counter, defaultdict

TOK = re.compile(r'\s*(?:(?P<str>"(?:[^"\\]|\\.)*")|(?P<punc>[{}\[\]:,])|(?P<atom>[^\s{}\[\]:,"]+))')


def tokenize(s):
    pos = 0
    out = []
    while pos < len(s):
        m = TOK.match(s, pos)
        if not m:
            if s[pos:].strip() == "":
                break
            raise ValueError(s[pos:pos + 50])
        pos = m.end()
        if m.group("str") is not None:
            out.append(("s", json.loads(m.group("str"))))
        elif m.group("punc"):
            out.append(("p", m.group("punc")))
        elif m.group("atom"):
            out.append(("a", m.group("atom")))
    return out


def parse(tokens):
    i = 0

    def val():
        nonlocal i
        t, v = tokens[i]
        if t == "p" and v == "{":
            i += 1
            d = {}
            while not (tokens[i] == ("p", "}")):
                if tokens[i] == ("p", ","):
                    i += 1
                    continue
                k = tokens[i][1]
                i += 1
                assert tokens[i] == ("p", ":"), tokens[i]
                i += 1
                d[k] = val()
            i += 1
            return d
        if t == "p" and v == "[":
            i += 1
            lst = []
            # typed arrays [I; ...]
            while not (tokens[i] == ("p", "]")):
                if tokens[i] == ("p", ","):
                    i += 1
                    continue
                lst.append(val())
            i += 1
            return lst
        i += 1
        if t == "s":
            return v
        m = re.fullmatch(r"(-?\d+(?:\.\d+)?)[dDfFLlbBsS]?", v)
        if m:
            return float(m.group(1)) if "." in m.group(1) else int(m.group(1))
        if v in ("true", "false"):
            return v == "true"
        return v

    return val()


def strip(s):
    return re.sub(r"&[0-9a-fk-or]", "", s or "")


root = sys.argv[1]
chapters = {}
qowner = {}
for f in glob.glob(os.path.join(root, "chapters", "*.snbt")):
    d = parse(tokenize(open(f, encoding="utf-8").read()))
    chapters[d["filename"]] = d
    for q in d.get("quests", []):
        qowner[q["id"]] = d["filename"]

groups = {g["id"]: strip(g["title"]) for g in parse(tokenize(open(os.path.join(root, "chapter_groups.snbt"), encoding="utf-8").read()))["chapter_groups"]}

for name, d in sorted(chapters.items(), key=lambda kv: (kv[1].get("group", ""), kv[1].get("order_index", 0))):
    qs = d.get("quests", [])
    tasks = Counter()
    rewards = Counter()
    xdeps = Counter()
    nodeps = 0
    opt = 0
    for q in qs:
        for t in q.get("tasks", []):
            tasks[t.get("type")] += 1
        for r in q.get("rewards", []):
            rewards[r.get("type")] += 1
        deps = q.get("dependencies", [])
        if not deps:
            nodeps += 1
        if q.get("optional"):
            opt += 1
        for dep in deps:
            if qowner.get(dep) and qowner[dep] != name:
                xdeps[qowner[dep]] += 1
    print(f"\n=== [{groups.get(d.get('group'), d.get('group'))}] #{d.get('order_index')} {name}: {strip(d.get('title', ''))}  quests={len(qs)} roots={nodeps} optional={opt}")
    print("   tasks:", dict(tasks), " rewards:", dict(rewards))
    if xdeps:
        print("   depends on other chapters:", dict(xdeps))
    if "--titles" in sys.argv:
        for q in sorted(qs, key=lambda q: (q.get("y", 0), q.get("x", 0))):
            t = strip(q.get("title", "")) or ",".join(str(tk.get("item", {}).get("id", tk.get("type"))) if isinstance(tk.get("item"), dict) else str(tk.get("item")) for tk in q.get("tasks", []))
            print("     -", t[:90])
