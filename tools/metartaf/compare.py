"""Compares Kotlin results with TypeScript reference results, case by case."""
import json, sys, collections
cases = json.load(open(sys.argv[1])); exp = json.load(open(sys.argv[2])); act = json.load(open(sys.argv[3]))
assert len(cases) == len(exp) == len(act)

def norm(v):
    if isinstance(v, dict):
        return {k: norm(x) for k, x in v.items() if x is not None and x is not False}
    if isinstance(v, list):
        return [norm(x) for x in v]
    if isinstance(v, float) and v.is_integer():
        return int(v)
    return v

def diff(a, b, path=""):
    if isinstance(a, dict) and isinstance(b, dict):
        for k in sorted(set(a) | set(b)):
            if k not in a: return f"{path}.{k}: missing in expected (actual={json.dumps(b[k])[:120]})"
            if k not in b: return f"{path}.{k}: missing in actual (expected={json.dumps(a[k])[:120]})"
            d = diff(a[k], b[k], f"{path}.{k}")
            if d: return d
        return None
    if isinstance(a, list) and isinstance(b, list):
        if len(a) != len(b): return f"{path}: length {len(a)} vs {len(b)}"
        for i, (x, y) in enumerate(zip(a, b)):
            d = diff(x, y, f"{path}[{i}]")
            if d: return d
        return None
    if isinstance(a, (int, float)) and isinstance(b, (int, float)) and not isinstance(a, bool):
        return None if abs(a - b) < 1e-9 else f"{path}: {a} vs {b}"
    return None if a == b else f"{path}: {json.dumps(a)[:120]} vs {json.dumps(b)[:120]}"

fails = collections.defaultdict(list); ok = 0
for c, e, a in zip(cases, exp, act):
    d = diff(norm(e), norm(a))
    if d is None: ok += 1
    else:
        key = c["op"] + " | " + d.split(":")[0].split("[")[0] if "error" not in e and "error" not in a else f'{c["op"]} | error {e.get("error")} vs {a.get("error")}'
        fails[key].append((c, d))
print(f"{ok}/{len(cases)} identical")
for k, v in sorted(fails.items(), key=lambda kv: -len(kv[1])):
    print(f"\n[{len(v)}] {k}")
    for c, d in v[:3]:
        print("   input:", json.dumps(c["input"])[:160], "| issued" if c.get("issued") else "")
        print("   diff: ", d[:220])
