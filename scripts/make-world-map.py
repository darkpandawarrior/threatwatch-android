#!/usr/bin/env python3
"""Writes the threat map's land grid and country table as Kotlin.

Source: Natural Earth 5.1.2, "Admin 0, Countries" at 1:50m, public domain (naturalearthdata.com):
https://raw.githubusercontent.com/nvkelso/natural-earth-vector/v5.1.2/geojson/ne_50m_admin_0_countries.geojson

India's outline is replaced with the one from Natural Earth's India point of view, which matches India's official map:
https://raw.githubusercontent.com/nvkelso/natural-earth-vector/v5.1.2/geojson/ne_10m_admin_0_countries_ind.geojson

Usage: python3 scripts/make-world-map.py <ne_50m_admin_0_countries.geojson> <ne_10m_admin_0_countries_ind.geojson>

The grid is equirectangular, STEP degrees a cell, from 84N to 58S (Antarctica has no stories to show).
A cell belongs to the country its centre lies in, and to the sea otherwise. A country too small to hold
a cell centre is drawn at its label point only.
"""

import json
import sys
from pathlib import Path

STEP = 2
TOP = 84
BOTTOM = -58
COLUMNS = 360 // STEP
ROWS = (TOP - BOTTOM) // STEP
OUT = Path(__file__).resolve().parent.parent / (
    "core/domain/src/main/kotlin/io/github/darkpandawarrior/threatwatch/core/domain/map/WorldAtlasData.kt"
)

# Spellings a feed may use that Natural Earth does not list, keyed by its NAME.
ALIASES = {
    "United States of America": ["us", "u.s.", "usa", "u.s.a.", "america"],
    "United Kingdom": ["uk", "u.k.", "great britain", "britain"],
    "South Korea": ["republic of korea"],
    "North Korea": ["dprk"],
    "Russia": ["russian federation"],
    "Vietnam": ["viet nam"],
    "Czechia": ["czech republic"],
    "United Arab Emirates": ["uae", "u.a.e."],
    "Turkey": ["turkiye", "türkiye"],
    "Netherlands": ["the netherlands", "holland"],
    "Myanmar": ["burma"],
    "Hong Kong": ["hong kong sar"],
}


def rings(geometry):
    polygons = geometry["coordinates"]
    if geometry["type"] == "Polygon":
        polygons = [polygons]
    return [ring for polygon in polygons for ring in polygon]


def inside(lon, lat, ring_list):
    """Even-odd over every ring, so holes and islands come out right."""
    found = False
    for ring in ring_list:
        x0, y0 = ring[-1][:2]
        for point in ring:
            x1, y1 = point[:2]
            if (y1 > lat) != (y0 > lat) and lon < (x0 - x1) * (lat - y1) / (y0 - y1) + x1:
                found = not found
            x0, y0 = x1, y1
    return found


def main(path, india_path):
    features = json.loads(Path(path).read_text(encoding="utf-8"))["features"]
    india = next(
        f for f in json.loads(Path(india_path).read_text(encoding="utf-8"))["features"] if f["properties"]["ADMIN"] == "India"
    )
    # Sovereign states first, so a shared spelling goes to the state and not to a dependency.
    features.sort(key=lambda f: (f["properties"]["TYPE"] not in ("Sovereign country", "Country"), f["properties"]["NAME"]))

    countries = []
    taken = set()
    shapes = []
    for feature in features:
        p = feature["properties"]
        if p["NAME"] == "Antarctica":
            continue
        spellings = [p[key] for key in ("NAME", "NAME_LONG", "ADMIN", "BRK_NAME", "ISO_A2_EH", "ISO_A3")]
        spellings += ALIASES.get(p["NAME"], [])
        keys = []
        for spelling in spellings:
            key = (spelling or "").strip().lower()
            if key and key != "-99" and key not in taken and "|" not in key and ";" not in key:
                keys.append(key)
                taken.add(key)
        if not keys:
            continue
        countries.append((p["NAME"], round(p["LABEL_X"], 2), round(p["LABEL_Y"], 2), keys))
        ring_list = rings((india if p["NAME"] == "India" else feature)["geometry"])
        xs = [point[0] for ring in ring_list for point in ring]
        ys = [point[1] for ring in ring_list for point in ring]
        shapes.append((len(countries), (min(xs), max(xs), min(ys), max(ys)), ring_list))

    # India first: a cell in both its outline and a neighbour's is India's.
    shapes.sort(key=lambda shape: countries[shape[0] - 1][0] != "India")

    cells = []
    for row in range(ROWS):
        lat = TOP - STEP * row - STEP / 2
        for column in range(COLUMNS):
            lon = -180 + STEP * column + STEP / 2
            owner = 0
            for index, (west, east, south, north), ring_list in shapes:
                if west <= lon <= east and south <= lat <= north and inside(lon, lat, ring_list):
                    owner = index
                    break
            cells.append(owner)

    runs = []
    for owner in cells:
        if runs and runs[-1][1] == owner:
            runs[-1][0] += 1
        else:
            runs.append([1, owner])
    encoded = " ".join(str(n) if owner == 0 else f"{n}:{owner}" for n, owner in runs)

    def wrapped(text, width=110):
        lines, line = [], ""
        for word in text.split(" "):
            if len(line) + len(word) + 1 > width:
                lines.append(line + " ")
                line = word
            else:
                line = f"{line} {word}" if line else word
        lines.append(line)
        return lines

    table = [f"{name}|{lon}|{lat}|{';'.join(keys)}" for name, lon, lat, keys in countries]
    out = [
        "// Generated by scripts/make-world-map.py from Natural Earth 5.1.2 (public domain). Do not edit by hand.",
        "package io.github.darkpandawarrior.threatwatch.core.domain.map",
        "",
        f"internal const val GRID_COLUMNS = {COLUMNS}",
        f"internal const val GRID_ROWS = {ROWS}",
        f"internal const val GRID_STEP_DEGREES = {STEP}",
        f"internal const val GRID_TOP_DEGREES = {TOP}",
        "",
        "/** Runs of cells, row by row: \"length\" is sea, \"length:country\" is land of that row of [COUNTRY_TABLE]. */",
        "internal val GRID_RUNS: String =",
        " +\n".join(f'    "{line}"' for line in wrapped(encoded)),
        "",
        "/** One country a line: name, label longitude, label latitude, the spellings it answers to. */",
        "internal val COUNTRY_TABLE: List<String> =",
        "    listOf(",
        *[f"        {json.dumps(row, ensure_ascii=False)}," for row in table],
        "    )",
        "",
    ]
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(out), encoding="utf-8")

    land = sum(1 for c in cells if c)
    empty = len(countries) - len({c for c in cells if c})
    print(f"{len(countries)} countries, {land} land cells of {len(cells)}, {empty} drawn as a point only -> {OUT}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
