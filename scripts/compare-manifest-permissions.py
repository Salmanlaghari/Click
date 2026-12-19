#!/usr/bin/env python3
"""Fail on unapproved Android permission changes between merged manifests."""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID = "{http://schemas.android.com/apk/res/android}"
PERMISSION_TAG_PREFIX = "uses-permission"
PermissionDeclaration = tuple[str, tuple[tuple[str, str], ...]]
APPROVED_ADDITIONS = {
    ("uses-permission", ((ANDROID + "name", "android.permission.FOREGROUND_SERVICE_DATA_SYNC"),)),
    ("uses-permission", ((ANDROID + "name", "android.permission.RUN_USER_INITIATED_JOBS"),)),
    # Prince-approved 2026-11-13 (PR #215): lets Click hand an APK the user
    # downloaded with Click itself to the system installer. NOTE: this is a
    # Google Play restricted permission — a Play Console declaration is
    # still owed before any release containing it is submitted.
    ("uses-permission", ((ANDROID + "name", "android.permission.REQUEST_INSTALL_PACKAGES"),)),
    # Prince-approved 2026-11-18 (PR #224): real per-site Camera and
    # Location permissions in Site settings (Allow / Ask / Block), same
    # consent flow as the existing microphone permission. NOTE:
    # ACCESS_FINE_LOCATION is a Google Play sensitive permission — a Play
    # Console location declaration / prominent disclosure is still owed
    # before any release containing it is submitted.
    ("uses-permission", ((ANDROID + "name", "android.permission.CAMERA"),)),
    ("uses-permission", ((ANDROID + "name", "android.permission.ACCESS_FINE_LOCATION"),)),
    # Prince-approved 2026-11-24 (PR #255): required by Android 14+ for the
    # Playlist background player's mediaPlayback foreground service — the
    # service crashes without it. NOTE: a Play Console foreground-service
    # declaration for media playback is still owed before any release
    # containing it is submitted.
    ("uses-permission", ((ANDROID + "name", "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"),)),
}
APPROVED_REMOVALS = {
    # Prince-approved 2026-12-19 (PR #303): READ_PHONE_STATE came from the sing-box libbox AAR merged manifest; removing sing-box/libbox removes it. Manual custom servers need no phone-state permission.
    ("uses-permission", ((ANDROID + "name", "android.permission.READ_PHONE_STATE"),)),
}


def permissions(path: Path) -> set[PermissionDeclaration]:
    root = ET.parse(path).getroot()
    found = set()
    for element in root.iter():
        raw_tag = element.tag
        local_tag = raw_tag.rsplit("}", 1)[-1]
        if not local_tag.startswith(PERMISSION_TAG_PREFIX):
            continue
        attributes = tuple(sorted(element.attrib.items()))
        found.add((raw_tag, attributes))
    return found


def describe(items: set[PermissionDeclaration]) -> list[str]:
    rows = []
    for tag, attributes in sorted(items):
        name = next((value for key, value in attributes if key == ANDROID + "name"), None)
        if name is None:
            declaration = f"{tag} <missing android:name>"
        elif not name:
            declaration = f"{tag} <empty android:name>"
        else:
            declaration = f"{tag} {name}"
        extras = [
            f"{key}={value}"
            for key, value in attributes
            if key != ANDROID + "name"
        ]
        suffix = f" ({', '.join(extras)})" if extras else ""
        rows.append(f"{declaration}{suffix}")
    return rows


def main() -> int:
    if len(sys.argv) != 3:
        print("usage: compare-manifest-permissions.py BASELINE.xml CANDIDATE.xml", file=sys.stderr)
        return 2
    baseline_path, candidate_path = map(Path, sys.argv[1:])
    baseline = permissions(baseline_path)
    candidate = permissions(candidate_path)
    added, removed = candidate - baseline, baseline - candidate
    approved_added = added & APPROVED_ADDITIONS
    blocked_added = added - APPROVED_ADDITIONS
    approved_removed = removed & APPROVED_REMOVALS
    blocked_removed = removed - APPROVED_REMOVALS
    if approved_added:
        print("Owner-approved merged permission additions:")
        print("\n".join(f"  + {row}" for row in describe(approved_added)))
    if approved_removed:
        print("Owner-approved merged permission removals:")
        print("\n".join(f"  - {row}" for row in describe(approved_removed)))
    if blocked_added or blocked_removed:
        if blocked_added:
            print("New merged permissions (blocked):")
            print("\n".join(f"  + {row}" for row in describe(blocked_added)))
        if blocked_removed:
            print("Baseline merged permissions removed (review required):")
            print("\n".join(f"  - {row}" for row in describe(blocked_removed)))
        return 1
    if not approved_added and not approved_removed:
        print(f"Merged permission declarations unchanged from main ({len(candidate)} entries).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
