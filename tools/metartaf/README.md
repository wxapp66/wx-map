# metar-taf-parser reference tooling

`app/src/main/java/io/github/wxapp66/wxmap/metartaf` is a Kotlin port of the TypeScript library
[metar-taf-parser](https://github.com/aeharding/metar-taf-parser) v9.1.3 (MIT).

These scripts check the port against the original:

1. bundle the TypeScript source with esbuild and run it under Node on
   * every current METAR and TAF worldwide (aviationweather.gov cache files),
   * every string literal from the TypeScript test suite,
   through `parseMetar`, `parseTAF`, `parseTAFAsForecast` (+ composite forecasts every 3 h),
   `RemarkParser` and `parseWeatherCondition`, undated, dated, and in the de/fr locales;
2. run the same cases through the Kotlin port (`ReferenceComparisonTest`);
3. compare the JSON results field by field (`compare.py`).

    tools/metartaf/regenerate.sh /home/user/metar-taf-parser [--update-fixture] [--update-locales]

`--update-fixture` refreshes `app/src/test/resources/metartaf/reference.json.gz`, the subset that
`ReferenceFixtureTest` checks on every `./gradlew test`. `--update-locales` regenerates `Locales.kt`.

Result when the port was made (2026-11-28): 24,427 of 24,433 cases identical. The 6 differences are
two non-TAF strings ("1 1/2SM", "VIS 1/2V2") parsed as TAFs: TypeScript returns NaN validity
numbers, the port throws `InvalidWeatherStatementError` (by design, so numeric fields are non-null).
