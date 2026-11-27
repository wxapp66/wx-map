#!/usr/bin/env python3
"""Generate app/src/main/assets/stations.json.

Inputs (download first):
  stations.cache.json.gz  https://aviationweather.gov/data/cache/stations.cache.json.gz
  cities500.zip           https://download.geonames.org/export/dump/cities500.zip  (CC BY 4.0, GeoNames)

Usage: python3 build_stations.py <stations.cache.json.gz> <cities500.zip> <out.json>

Output: JSON array of rows
  [icao, faa, name, state, lat, lon, hasTaf(0/1), nearestCityPop, nearestCityName, priority]
priority = largest city population within 25 km (x2 if the station issues a TAF);
rows are sorted by priority descending (this is the declutter order in the app).
"""
import gzip, io, json, math, sys, zipfile
from collections import defaultdict

stations_path, cities_path, out_path = sys.argv[1:4]

stations = json.load(gzip.open(stations_path))
stations = [s for s in stations
            if s.get('country') == 'US' and 'METAR' in (s.get('siteType') or [])
            and s.get('icaoId') and s.get('lat') is not None]

# GeoNames columns: 1 name, 4 lat, 5 lon, 8 country, 14 population
grid = defaultdict(list)
with zipfile.ZipFile(cities_path) as z:
    with z.open('cities500.txt') as f:
        for line in io.TextIOWrapper(f, encoding='utf-8'):
            c = line.rstrip('\n').split('\t')
            if c[8] not in ('US', 'PR', 'VI', 'GU', 'AS', 'MP'):
                continue
            lat, lon, pop = float(c[4]), float(c[5]), int(c[14] or 0)
            grid[(math.floor(lat), math.floor(lon))].append((lat, lon, pop, c[1]))

def dist_km(a1, o1, a2, o2):
    p = math.pi / 180
    h = (math.sin((a2 - a1) * p / 2) ** 2 +
         math.cos(a1 * p) * math.cos(a2 * p) * math.sin((o2 - o1) * p / 2) ** 2)
    return 12742 * math.asin(math.sqrt(h))

def largest_nearby(lat, lon, radius_km=25):
    best = 0
    for i in range(math.floor(lat) - 1, math.floor(lat) + 2):
        for j in range(math.floor(lon) - 1, math.floor(lon) + 2):
            for c in grid.get((i, j), ()):
                if c[2] > best and dist_km(lat, lon, c[0], c[1]) <= radius_km:
                    best = c[2]
    return best

def nearest_city(lat, lon):
    best = None
    for r in range(0, 4):  # widen search ring until something is found
        for i in range(math.floor(lat) - r, math.floor(lat) + r + 1):
            for j in range(math.floor(lon) - r, math.floor(lon) + r + 1):
                for c in grid.get((i, j), ()):
                    d = dist_km(lat, lon, c[0], c[1])
                    if best is None or d < best[0]:
                        best = (d, c)
        if best:
            break
    return best[1] if best else (0, 0, 0, '')

rows = []
for s in stations:
    icao = s['icaoId']
    faa = s.get('faaId') or (icao[1:] if len(icao) == 4 and icao[0] == 'K' else icao)
    city = nearest_city(s['lat'], s['lon'])
    has_taf = 'TAF' in s['siteType']
    prio = max(largest_nearby(s['lat'], s['lon']), city[2]) * (2 if has_taf else 1)
    rows.append([icao, faa, s.get('site') or icao, s.get('state') or '',
                 round(s['lat'], 4), round(s['lon'], 4),
                 1 if has_taf else 0, city[2], city[3], prio])

rows.sort(key=lambda r: (-r[9], -r[6], r[0]))
with open(out_path, 'w', encoding='utf-8') as f:
    json.dump(rows, f, ensure_ascii=False, separators=(',', ':'))
print(f'{len(rows)} stations, {sum(r[6] for r in rows)} with TAF -> {out_path}')
