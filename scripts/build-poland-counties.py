#!/usr/bin/env python3
"""Builds the compact county (powiat) border file used to match IMGW warnings to a location.

Source (public domain / Unlicense): https://github.com/jusuff/PolandGeoJson
  data/poland.counties.json @ d96c034dbd0ac545a5daddfac5a45d1807c63e09

Usage: python3 scripts/build-poland-counties.py path/to/poland.counties.json

Output, one county per line:  <TERYT>|<ring>;<ring>...
A ring is space-separated integers: lng0 lat0 dLng dLat dLng dLat ... in 1/1000 degree.
Holes are ordinary rings; readers use the even-odd rule across all rings of a county.
Android and the server each need their own copy, so the same bytes are written to both.
"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
TARGETS = [
    ROOT / "server/poland_counties.txt",
    ROOT / "android-auto/app/src/main/assets/poland_counties.txt",
]
SCALE = 1000


def encode_ring(ring):
    pts = []
    for lng, lat, *_ in ring:
        p = (round(lng * SCALE), round(lat * SCALE))
        if not pts or p != pts[-1]:
            pts.append(p)
    if len(pts) > 1 and pts[0] == pts[-1]:
        pts.pop()
    if len(pts) < 3:
        return None
    out = list(pts[0])
    for a, b in zip(pts, pts[1:]):
        out += [b[0] - a[0], b[1] - a[1]]
    return " ".join(map(str, out))


def main():
    features = json.loads(pathlib.Path(sys.argv[1]).read_text())["features"]
    lines = []
    for f in sorted(features, key=lambda f: f["properties"]["terc"]):
        geom = f["geometry"]
        polys = [geom["coordinates"]] if geom["type"] == "Polygon" else geom["coordinates"]
        rings = [r for r in (encode_ring(ring) for poly in polys for ring in poly) if r]
        lines.append(f["properties"]["terc"] + "|" + ";".join(rings))
    for target in TARGETS:
        target.write_text("\n".join(lines) + "\n")
        print(target.relative_to(ROOT), len(lines), "counties", target.stat().st_size, "bytes")


main()
