# Google Play store listing (draft)

Copy each section into Play Console → Grow → Store presence → Main store listing.
Character limits are enforced by Play; counts were checked with a script.

## App name (max 30)

```
METAR Map: Aviation Weather
```

## Short description (max 80)

```
Live METARs and TAFs for 2,900+ US weather stations on a pan-and-zoom map.
```

## Full description (max 4,000)

```
METAR Map shows current aviation weather for more than 2,900 weather reporting stations across the United States, on a map you can drag and pinch to zoom.

SEE CONDITIONS AT A GLANCE
Every station is a colored dot showing its flight category from the latest METAR:
• Green: VFR
• Blue: MVFR
• Red: IFR
• Magenta: LIFR
Stations that issue Terminal Aerodrome Forecasts (TAFs) are marked with a white ring and a larger, italic station ID. When you zoom out, stations near the largest cities are shown first, so the map never gets cluttered.

TAP ANY STATION
A popup shows the weather in plain English, followed by the original reports:
• Decoded METAR: wind, visibility, weather, cloud layers and ceiling, temperature and dew point (°C and °F), altimeter, and translated remarks such as peak wind and sea level pressure
• Decoded TAF: each forecast period with its time window in your local time zone, including FROM, BECOMING, TEMPORARY and PROBABILITY groups
• The raw METAR and TAF text, exactly as issued

ALWAYS CURRENT
Weather loads for the stations on screen when you open the app and as you move around the map. METARs refresh after 15 minutes and TAFs after 3 hours while the app is open.

SIMPLE AND PRIVATE
• No account, no ads, no tracking
• No location permission needed
• Data comes directly from the NOAA Aviation Weather Center (aviationweather.gov); maps from USGS The National Map
• Free and open source under the MIT License: github.com/wxapp66/wx-map

IMPORTANT
METAR Map is for informational and educational use only. It is not an FAA-approved weather briefing source and does not replace an official preflight weather briefing. Pilots must obtain a complete briefing from an official source, such as Flight Service or aviationweather.gov, before every flight.

Questions or suggestions: wxapp66@gmail.com
```

## Graphics

| Asset | File | Status |
| --- | --- | --- |
| App icon, 512 × 512 | `store/icon-512.png` | Ready |
| Feature graphic, 1024 × 500 | `store/feature-graphic.png` | Ready |
| Phone screenshots (2–8), 1080 × 1920 | `store/screenshots/1-map.png` … `4-raw-reports.png` | Ready |

Screenshots, in upload order:
1. `1-map.png`: the whole US with flight-category dots
2. `2-zoomed.png`: Pacific Northwest zoomed in, station labels, all four categories plus gray (no category) and white (no report) stations
3. `3-station-popup.png`: Spokane (KGEG) in LIFR fog, decoded METAR and TAF (TAF times in local time)
4. `4-raw-reports.png`: the same popup scrolled to the raw METAR and TAF

## Store settings

- **App category:** Weather
- **Tags (suggested):** Weather, Aviation, Maps
- **Contact email:** wxapp66@gmail.com
- **Website:** https://github.com/wxapp66/wx-map
- **Privacy policy URL:** https://github.com/wxapp66/wx-map/blob/master/PRIVACY.md
  (the repository must be public for this link to work)

## App content answers (Play Console → Policy → App content)

- **Privacy policy:** the URL above.
- **Ads:** No, the app does not contain ads.
- **App access:** All functionality is available without special access (no login).
- **Content rating:** answer the IARC questionnaire with category "Reference, News, or
  Educational" (or "All Other App Types"); answer "No" to violence, sexuality, language,
  controlled substances, gambling, user interaction/chat, sharing of location and purchases.
  Expected rating: Everyone / PEGI 3.
- **Target audience:** 13 and older (or 18 and over). Do not include ages under 13; that
  would bring the app under the Families policy.
- **News app:** No.
- **Data safety:**
  - Does your app collect or share any of the required user data types? **No.**
  - (Because nothing is collected, the encryption and deletion questions do not apply.
    All network traffic uses HTTPS.)
- **Government app:** No. (The app uses public government data but is not published by or on
  behalf of a government.)
- **Financial features / health:** None.
