"""Expands corpus.json into a flat list of parser calls (cases.json)."""
import json, sys
c = json.load(open(sys.argv[1])); cases = []
FIXED = "2023-06-15T12:00:00.000Z"
for m in c["metars"]:
    cases.append({"op": "metar", "input": m["raw"]})
    cases.append({"op": "metar", "input": m["raw"], "issued": m["issued"]})
for m in c["metars"][:400]:
    for loc in ("de", "fr"):
        cases.append({"op": "metar", "input": m["raw"], "locale": loc})
for t in c["tafs"]:
    cases.append({"op": "taf", "input": t["raw"]})
    cases.append({"op": "taf", "input": t["raw"], "issued": t["issued"]})
    cases.append({"op": "forecast", "input": t["raw"], "issued": t["issued"]})
for s in c["literals"]:
    for op in ("metar", "taf", "remark", "weather"):
        cases.append({"op": op, "input": s})
    cases.append({"op": "metar", "input": s, "issued": FIXED})
    cases.append({"op": "taf", "input": s, "issued": FIXED})
    cases.append({"op": "forecast", "input": s, "issued": FIXED})
json.dump(cases, open(sys.argv[2], "w"))
print(len(cases), "cases")
