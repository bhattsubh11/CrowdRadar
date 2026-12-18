#!/usr/bin/env python3
"""Sanity-check Radar Logger CSVs after a session. Standard library only.

    python tools/check_log.py radar_20261219_1830.csv [more.csv ...]

Prints no coordinates, so the output is safe to paste into notes.
Exits with status 1 if any file has a gap or a scan problem.
"""
import csv
import statistics
import sys
from collections import Counter
from datetime import datetime

GAP_SECONDS = 15  # rows are due every 10 s


def median(rows, column):
    values = [float(r[column]) for r in rows if r[column]]
    return statistics.median(values) if values else None


def check(path):
    with open(path, encoding="utf-8", newline="") as handle:
        rows = list(csv.DictReader(handle))
    print(f"\n{path}")
    if not rows:
        print("  no rows")
        return False

    times = [datetime.fromisoformat(r["timestamp_utc"].replace("Z", "+00:00")) for r in rows]
    steps = [(b - a).total_seconds() for a, b in zip(times, times[1:])]
    gaps = [(times[i], s) for i, s in enumerate(steps) if s > GAP_SECONDS]
    states = Counter(r["scan_state"] for r in rows)
    silent = sum(1 for r in rows if r["n_ads_total"] == "0")

    print(f"  rows: {len(rows)}, span: {(times[-1] - times[0]).total_seconds() / 60:.1f} min")
    print(f"  longest step: {max(steps, default=0):.0f} s, gaps over {GAP_SECONDS} s: {len(gaps)}")
    for when, step in gaps[:10]:
        print(f"    {step:.0f} s after {when:%H:%M:%S} UTC")
    print(f"  scan_state: {dict(states)}, rows with no advertisements: {silent}")
    print(f"  scan_config: {sorted({r['scan_config'] for r in rows})}")
    for label, flag in (("screen on", "1"), ("screen off", "0")):
        part = [r for r in rows if r["screen_on"] == flag]
        if part:
            print(
                f"  {label}: {len(part)} rows, median ads {median(part, 'n_ads_total'):.0f}, "
                f"median unique {median(part, 'n_unique_all'):.0f}"
            )
    counted = sum(1 for r in rows if r["manual_count"])
    with_gps = sum(1 for r in rows if r["lat"])
    print(f"  manual counts: {counted}, rows with GPS: {with_gps}")

    # The app cannot tell when Android suspends a scan: scan_state stays "ok".
    off = [r for r in rows if r["screen_on"] == "0"]
    deaf = bool(off) and all(r["n_ads_total"] == "0" for r in off)
    if deaf:
        print("  WARNING: nothing heard with the screen off; Android may have suspended the scan")
    return not gaps and not deaf and set(states) == {"ok"}


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    results = [check(path) for path in sys.argv[1:]]
    sys.exit(0 if all(results) else 1)
