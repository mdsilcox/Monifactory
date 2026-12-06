import sys, os, glob, re
from collections import Counter
sys.argv=[sys.argv[0], sys.argv[1]]
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'quests.py'),encoding='utf-8').read().split("for name, d in sorted")[0])
main=[n for n,d in sorted(chapters.items(), key=lambda kv: kv[1].get('order_index',0)) if groups.get(d.get('group'))=='Main Progression']
order={n:i for i,n in enumerate(main)}
Q={q['id']:(n,q) for n,d in chapters.items() for q in d.get('quests',[])}
def title(q):
    t=strip(q.get('title',''))
    if t: return t
    for tk in q.get('tasks',[]):
        it=tk.get('item'); return it.get('id') if isinstance(it,dict) else str(it)
    return '?'
print("Backward deps (main quest needs a quest from a LATER main chapter):")
for n in main:
    for q in chapters[n]['quests']:
        for dep in q.get('dependencies',[]):
            if dep in Q and Q[dep][0] in order and order[Q[dep][0]]>order[n]:
                print(f"  {n}: '{title(q)}' <- {Q[dep][0]}: '{title(Q[dep][1])}'")
# depth
memo={}
def depth(i,stack=()):
    if i in memo: return memo[i]
    if i in stack: return 0
    n,q=Q[i]; ds=[d for d in q.get('dependencies',[]) if d in Q]
    r=1+max([depth(d,stack+(i,)) for d in ds],default=0); memo[i]=r; return r
print("\nMax dependency depth reached by end of each main chapter:")
for n in main: print(f"  {n}: {max(depth(q['id']) for q in chapters[n]['quests'])}")
print("\nReward items per main chapter (top 6):")
for n in main:
    c=Counter()
    for q in chapters[n]['quests']:
        for r in q.get('rewards',[]):
            it=r.get('item'); c[(it.get('id') if isinstance(it,dict) else it) or r.get('type')]+= (it.get('Count',1) if isinstance(it,dict) else 1)
    print(f"  {n}:", c.most_common(6))
