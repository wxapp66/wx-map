"""Builds corpus.json: real METARs/TAFs (with issue times) plus string literals from the TS tests."""
import csv, gzip, io, json, re, sys, glob
import xml.etree.ElementTree as ET
corpus_dir, tests_dir, out = sys.argv[1:4]
metars = []
with gzip.open(f"{corpus_dir}/metars.csv.gz", "rt", encoding="utf-8") as f:
    rows = list(csv.reader(f))
hdr = rows[0]
ri, ti = hdr.index("raw_text"), hdr.index("observation_time")
for r in rows[1:]:
    if len(r) > ti and r[ri]:
        metars.append({"raw": r[ri], "issued": r[ti]})
tafs = []
root = ET.parse(gzip.open(f"{corpus_dir}/tafs.xml.gz")).getroot()
for t in root.iter("TAF"):
    raw = t.findtext("raw_text"); it = t.findtext("issue_time")
    if raw and it:
        tafs.append({"raw": raw, "issued": it})
lits = set()
lit_re = re.compile(r'"((?:[^"\\\n]|\\.)*)"|\'((?:[^\'\\\n]|\\.)*)\'|`((?:[^`\\$]|\\.)*)`', re.S)
for p in glob.glob(f"{tests_dir}/**/*.ts", recursive=True):
    src = open(p, encoding="utf-8").read()
    for m in lit_re.finditer(src):
        s = next(g for g in m.groups() if g is not None)
        s = bytes(s, "utf-8").decode("unicode_escape") if "\\" in s else s
        if len(s) >= 2 and not s.startswith(("model/", "command/", "commons/", "parser/", "locale/", "helpers/", "forecast/", "dates/", "./", "../")):
            lits.add(s)
json.dump({"metars": metars, "tafs": tafs, "literals": sorted(lits)}, open(out, "w"), indent=0)
print(len(metars), "metars", len(tafs), "tafs", len(lits), "literals")
