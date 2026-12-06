import sys, os, glob, pickle, collections, json
sys.argv = [sys.argv[0], sys.argv[1]]
exec(open("quests.py", encoding="utf-8").read().split("for name, d in sorted")[0])
m = pickle.load(open("model.pkl", "rb")); first = m["first"]
TAGS = {k: v.split() for k, v in json.load(open("dump/recipe_dump.json", encoding="utf-8"))["tags"].items()}
T = ["ulv","lv","mv","hv","ev","iv","luv","zpm","uv","uhv","uev","uiv","uxv","opv","max"]
def ids(item):
    if not isinstance(item, dict): return [str(item)] if item else []
    if item.get("id") == "itemfilters:tag":
        return TAGS.get(item.get("tag", {}).get("value", ""), ["#" + item.get("tag", {}).get("value", "")])
    return [item.get("id")]
rewards, tasks = collections.defaultdict(list), collections.defaultdict(list)
for name, d in chapters.items():
    for q in d.get("quests", []):
        title = strip(q.get("title", "")) or q["id"]
        for r in q.get("rewards", []):
            if r.get("type") == "item":
                for i in ids(r.get("item")): rewards[i].append((name, title, r.get("item", {}).get("Count", 1) if isinstance(r.get("item"), dict) else 1))
        for t in q.get("tasks", []):
            if t.get("type") == "item":
                tasks[name, title].append(ids(t.get("item")))
# reward tables
for f in glob.glob(os.path.join(sys.argv[1], "reward_tables", "*.snbt")):
    d = parse(tokenize(open(f, encoding="utf-8").read()))
    for r in d.get("rewards", []):
        for i in ids(r.get("item")): rewards[i].append(("table:" + os.path.basename(f), "", 1))
print("Reward items:", len(rewards))
unobt = {i: v for i, v in rewards.items() if "i:" + i not in first}
print("Reward items with NO non-quest source:", len(unobt))
for i, v in sorted(unobt.items()): print("  ", i, v[:3])
print("\nQuest tasks asking for an item that cannot be obtained (any alternative):")
for (ch, title), alts_list in sorted(tasks.items()):
    for alts in alts_list:
        if alts and not any("i:" + a in first for a in alts):
            print("  ", ch, "|", title, "|", alts[:3])
