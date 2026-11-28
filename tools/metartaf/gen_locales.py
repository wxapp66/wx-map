"""Generates app/.../metartaf/Locales.kt from the JSON written by dump_locales.mjs.

Usage: python3 gen_locales.py locales.json Locales.kt
"""
import json
import sys

d = json.load(open(sys.argv[1], encoding="utf-8"))
names = {"en": "en", "de": "de", "fr": "fr", "it": "it", "pl": "pl", "zh-CN": "zhCN"}


def lit(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$").replace("\n", "\\n") + '"'


out = [
    "// GENERATED from metar-taf-parser src/locale/*.ts (MIT, Alexander Harding). Do not edit by hand.",
    "// Keys are the dotted paths of the TypeScript locale objects.",
    "package io.github.wxapp66.wxmap.metartaf",
    "",
    "/** Translation tables. A locale only contains the keys it translates (no English fallback). */",
    "object Locales {",
]
for lang, kv in d.items():
    out.append(f'    /** Locale "{lang}" ({len(kv)} strings). */')
    out.append(f"    val {names[lang]}: Locale by lazy {{")
    out.append("        mapOf(")
    for k, v in kv.items():
        out.append(f"            {lit(k)} to {lit(v)},")
    out.append("        )")
    out.append("    }")
out.append("}")
open(sys.argv[2], "w", encoding="utf-8").write("\n".join(out) + "\n")
print("wrote", sum(len(v) for v in d.values()), "strings")
