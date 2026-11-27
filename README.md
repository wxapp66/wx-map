# METAR Map (Android)

Pan/pinch-zoom map of every US aviation weather (METAR) station. Tap a dot for the latest METAR and TAF.

* Dot colour = flight category: green VFR, blue MVFR, red IFR, magenta LIFR, gray = no data.
  A thick white ring means the station issues TAFs.
* On launch and on Refresh, METAR/TAF data is requested for all stations shown on screen
  (aviationweather.gov Data API). Stations revealed by panning or zooming load automatically.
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
