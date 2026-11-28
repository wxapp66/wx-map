#!/usr/bin/env bash
# Re-runs the TypeScript metar-taf-parser on real reports + its own test strings and compares the
# Kotlin port against it. Requires node/npm on PATH and network access.
#
# Usage: tools/metartaf/regenerate.sh /path/to/metar-taf-parser [--update-fixture] [--update-locales]
set -euo pipefail
TS_REPO=$(cd "$1" && pwd); shift
HERE=$(cd "$(dirname "$0")" && pwd)
PROJECT=$(cd "$HERE/../.." && pwd)
WORK=$(mktemp -d)
echo "Working in $WORK"

# 1. Bundle the TypeScript library (plus parser internals) with esbuild.
(cd "$WORK" && npm init -y >/dev/null && npm install --silent esbuild@0.25.10)
cat > "$WORK/entry.ts" <<TS
export * from "$TS_REPO/src/index";
export { MetarParser, TAFParser, RemarkParser } from "parser/parser";
export { default as en } from "locale/en";
export { default as de } from "locale/de";
export { default as fr } from "locale/fr";
TS
"$WORK/node_modules/.bin/esbuild" "$WORK/entry.ts" --bundle --format=cjs --platform=node \
  --tsconfig="$TS_REPO/tsconfig.json" --outfile="$WORK/mtp.cjs" --log-level=warning
cp "$HERE/dump_locales.mjs" "$WORK/" && (cd "$WORK" && node dump_locales.mjs "$TS_REPO" "$WORK/locales.json")

# 2. Download current reports and build the case list.
mkdir -p "$WORK/corpus"
curl -sS -o "$WORK/corpus/metars.csv.gz" https://aviationweather.gov/data/cache/metars.cache.csv.gz
curl -sS -o "$WORK/corpus/tafs.xml.gz" https://aviationweather.gov/data/cache/tafs.cache.xml.gz
python3 -I "$HERE/build_corpus.py" "$WORK/corpus" "$TS_REPO/tests" "$WORK/corpus.json"
python3 -I "$HERE/make_cases.py" "$WORK/corpus.json" "$WORK/cases.json"

# 3. Reference results (TypeScript) and actual results (Kotlin).
node "$HERE/run_reference.cjs" "$WORK/mtp.cjs" "$WORK/cases.json" "$WORK/expected.json"
(cd "$PROJECT" && METARTAF_CASES="$WORK/cases.json" METARTAF_OUT="$WORK/actual.json" \
  ./gradlew :app:testDebugUnitTest --tests '*ReferenceComparisonTest*' -q --rerun-tasks)
python3 -I "$HERE/compare.py" "$WORK/cases.json" "$WORK/expected.json" "$WORK/actual.json"

for arg in "$@"; do
  case "$arg" in
    --update-fixture) python3 -I "$HERE/make_fixture.py" "$WORK/cases.json" "$WORK/expected.json" \
        "$PROJECT/app/src/test/resources/metartaf/reference.json.gz" ;;
    --update-locales) python3 -I "$HERE/gen_locales.py" "$WORK/locales.json" \
        "$PROJECT/app/src/main/java/io/github/wxapp66/wxmap/metartaf/Locales.kt" ;;
  esac
done
