# METAR Map (Android)

Pan/pinch-zoom map of every US aviation weather (METAR) station. Tap a dot for the latest METAR and TAF.

* Dot colour = flight category: green VFR, blue MVFR, red IFR, magenta LIFR, gray = report without a flight
  category (no visibility or sky condition reported), white = no current report.
  Station IDs of stations that issue TAFs are larger and in italics.
  A thick white ring means the station issues TAFs.
* On launch, METAR/TAF data is requested for all stations shown on screen
  (aviationweather.gov Data API by default; change it from the menu → "Weather data URL…").
  Stations revealed by panning or zooming load automatically. While the app is open, on-screen
  METARs are re-downloaded once they are 15 minutes old and TAFs once they are 3 hours old
  (checked every minute, after each pan/zoom, and when a station is tapped).
* Declutter: stations are ranked by nearby city population (TAF airports count double). When zoomed
  out, a station is hidden if a higher-ranked one is within ~30 dp of it.

## Station data

`app/src/main/assets/stations.json` ships with the app. Regenerate it with:

    curl -O https://aviationweather.gov/data/cache/stations.cache.json.gz
    curl -O https://download.geonames.org/export/dump/cities500.zip
    python3 tools/build_stations.py stations.cache.json.gz cities500.zip app/src/main/assets/stations.json

Row format: `[icao, faa, name, state, lat, lon, hasTaf, nearestCityPop, nearestCityName, priority]`.

Credits: city data © GeoNames (CC BY 4.0). Base map: USGS The National Map (public domain).
Weather: NOAA Aviation Weather Center.

## Build

Open the folder in Android Studio, or run `./gradlew assembleDebug`.
`gradle.properties` points `org.gradle.java.home` at Android Studio's bundled JDK, because the system
OpenJDK on this machine has no compiler.

## METAR/TAF parser

`app/src/main/java/io/github/wxapp66/wxmap/metartaf/` is a Kotlin port of
[metar-taf-parser](https://github.com/aeharding/metar-taf-parser) v9.1.3 (MIT, see the LICENSE file
in that folder; the app shows it under ⋮ → Open-source licenses, from
`app/src/main/assets/licenses.txt`): `parseMetar`, `parseTaf`, `parseTafAsForecast`, `getCompositeForecastForDate`.
It is checked against the original TypeScript by `ReferenceFixtureTest` (`./gradlew test`);
`tools/metartaf/` regenerates that reference data.

## Disclaimer

Not for flight planning: METAR Map is not an official preflight weather briefing. See
[DISCLAIMER.md](DISCLAIMER.md); the app shows it on first launch and under ⋮ → Disclaimer.

## Privacy

METAR Map collects no personal data; see [PRIVACY.md](PRIVACY.md). Store listing text:
[STORE_LISTING.md](STORE_LISTING.md).

## Credits

Developed by Howard G Page with the assistance of Claude, an AI model by Anthropic.

## License

Copyright (c) 2026 Howard G Page. Released under the MIT License, see [LICENSE](LICENSE).
Source: https://github.com/wxapp66/wx-map
