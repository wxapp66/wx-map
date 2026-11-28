"""Selects a representative subset of cases + TypeScript results as the committed regression fixture."""
import json, sys, gzip, random
cases = json.load(open(sys.argv[1])); exp = json.load(open(sys.argv[2]))
random.seed(7)
lits = {c["input"] for c in cases if c["op"] in ("remark", "weather")}
sel = []
real = {"metar": [], "metar_dated": [], "metar_locale": [], "taf": [], "taf_dated": [], "forecast": []}
for c, e in zip(cases, exp):
    if c["input"] in lits:
        sel.append({"case": c, "expected": e}); continue
    k = c["op"] + ("_locale" if c.get("locale") else "_dated" if c.get("issued") and c["op"] != "forecast" else "")
    real[k].append({"case": c, "expected": e})
quota = {"metar": 400, "metar_dated": 150, "metar_locale": 100, "taf": 250, "taf_dated": 100, "forecast": 120}
for k, v in real.items():
    sel += random.sample(v, min(quota[k], len(v)))
with gzip.open(sys.argv[3], "wt", encoding="utf-8") as f:
    json.dump(sel, f, separators=(",", ":"))
print(len(sel), "cases")
