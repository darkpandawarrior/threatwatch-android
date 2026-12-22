#!/usr/bin/env python3
"""Keeps only our code and the libraries that ship no profile of their own (the same list as `filter {}` in
app/build.gradle.kts, which the plugin did not apply to the merged file in my runs). Run after generating:
    python3 baselineprofile/trim-profile.py
Raw output is about 4.8 MB per file; trimmed it is about 1.3 MB."""
import pathlib
import re

PACKAGES = [
    "io.github.darkpandawarrior.threatwatch", "androidx.paging", "androidx.room", "androidx.work", "androidx.datastore",
    "androidx.glance", "okhttp3", "okio", "retrofit2", "dagger", "kotlinx.serialization",
]
KEEP = re.compile(r"^[HSPL]*L(" + "|".join(p.replace(".", "/") for p in PACKAGES) + ")/")
DIR = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/generated/baselineProfiles"

for name in ("baseline-prof.txt", "startup-prof.txt"):
    path = DIR / name
    lines = path.read_text().splitlines()
    kept = [line for line in lines if KEEP.match(line)]
    path.write_text("\n".join(kept) + "\n")
    print(f"{name}: {len(lines)} -> {len(kept)} lines")
