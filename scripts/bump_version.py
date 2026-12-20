#!/usr/bin/env python3
"""Update NexAudio version fields in one shot.

Usage:
  python3 scripts/bump_version.py 2.7.6 25 "Fix ANC jump and battery case level"

This script updates:
- app/build.gradle.kts
- app/src/main/res/values/strings.xml
- flutter_ui/pubspec.yaml
- README.md
- README_EN.md
- docs/index.html
- VERSION_MANAGEMENT.md current version + history row
- DEVELOPMENT_LOG.md release entry
"""
from __future__ import annotations

import re
import sys
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def read(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def write(path: str, text: str) -> None:
    (ROOT / path).write_text(text, encoding="utf-8")


def replace_regex(text: str, pattern: str, repl: str) -> str:
    new = re.sub(pattern, repl, text)
    if new == text:
        print(f"[warn] pattern not changed: {pattern}")
    return new


def main() -> int:
    if len(sys.argv) < 4:
        print('Usage: python3 scripts/bump_version.py <versionName> <versionCode> <summary>')
        return 2

    version = sys.argv[1].removeprefix("v")
    tag = f"v{version}"
    code = sys.argv[2]
    summary = " ".join(sys.argv[3:]).strip()
    today = date.today().isoformat()

    # Gradle / strings
    s = read("app/build.gradle.kts")
    s = replace_regex(s, r"versionCode = \d+", f"versionCode = {code}")
    s = replace_regex(s, r'versionName = "[^"]+"', f'versionName = "{version}"')
    write("app/build.gradle.kts", s)

    s = read("app/src/main/res/values/strings.xml")
    s = replace_regex(s, r'<string name="version_name">[^<]+</string>', f'<string name="version_name">{version}</string>')
    write("app/src/main/res/values/strings.xml", s)

    s = read("flutter_ui/pubspec.yaml")
    s = replace_regex(s, r"(?m)^version: [^+]+\+\d+$", f"version: {version}+{code}")
    write("flutter_ui/pubspec.yaml", s)

    # README / docs: update only the current-version markers. Do not rewrite
    # historical version references in feature notes or compatibility tables.
    markers = {
        "README.md": (r"(?m)^> \*\*当前开发版本：v\d+\.\d+\.\d+ / versionCode \d+\*\*$", f"> **当前开发版本：{tag} / versionCode {code}**"),
        "README_EN.md": (r"(?m)^> \*\*Current development version: v\d+\.\d+\.\d+ / versionCode \d+\*\*$", f"> **Current development version: {tag} / versionCode {code}**"),
        "docs/index.html": (r'(softwareVersion":")v\d+\.\d+\.\d+("[,}])', rf"\g<1>{version}\g<2>"),
    }
    for path, (pattern, replacement) in markers.items():
        p = ROOT / path
        if not p.exists():
            continue
        s = p.read_text(encoding="utf-8")
        s = replace_regex(s, pattern, replacement)
        p.write_text(s, encoding="utf-8")

    # VERSION_MANAGEMENT.md
    path = "VERSION_MANAGEMENT.md"
    s = read(path)
    s = replace_regex(
        s,
        r"(?m)^- \*\*当前开发测试：v\d+\.\d+\.\d+\*\*.*$",
        f"- **当前开发测试：{tag}** (versionCode={code}；`codex/nexaudio-rebrand` 的当前开发基线；真机验收状态按 UI_REWRITE_STATUS.md 更新)",
    )
    s = replace_regex(s, r"- \*\*v[\d.]+\*\* \(versionCode=\d+, \d{4}-\d{2}-\d{2}\)", f"- **{tag}** (versionCode={code}, {today})")
    s = replace_regex(s, r"versionCode=\d+, versionName=\"[\d.]+\"", f"versionCode={code}, versionName=\"{version}\"")
    s = replace_regex(s, r"version_name=[\d.]+", f"version_name={version}")
    s = replace_regex(s, r"\| `flutter_ui/pubspec\.yaml` \| version=[^|]+ \|", f"| `flutter_ui/pubspec.yaml` | version={version}+{code} |")
    s = replace_regex(s, r"\| `README\.md` \| v[\d.]+ \|", f"| `README.md` | {tag} |")
    s = replace_regex(s, r"\| `README_EN\.md` \| v[\d.]+ \|", f"| `README_EN.md` | {tag} |")
    s = replace_regex(s, r"\| `DEVELOPMENT_LOG\.md` \| [^|]+ \|", f"| `DEVELOPMENT_LOG.md` | {tag}（当前 UI 重构日志） |")
    row = f"| {tag} | {code} | {today} | {summary} |\n"
    history_has_tag = any(line.startswith(f"| {tag} |") for line in s.splitlines())
    if not history_has_tag:
        s = s.replace("|------|------|------|---------|\n", "|------|------|------|---------|\n" + row)
    write(path, s)

    # Real-device acceptance template
    path = "docs/REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md"
    if (ROOT / path).exists():
        s = read(path)
        s = replace_regex(s, r"\| App 版本 / versionCode \| v[\d.]+ / \d+ \|", f"| App 版本 / versionCode | {tag} / {code} |")
        write(path, s)

    # DEVELOPMENT_LOG.md
    path = "DEVELOPMENT_LOG.md"
    s = read(path)
    entry = f"""

## {tag} ({today})

### 发布
- {summary}
- versionCode: {code}
- versionName: {version}
- tag: {tag}
"""
    if f"## {tag} (" not in s:
        s = s.rstrip() + entry + "\n"
    write(path, s)

    print(f"Updated version to {tag} ({code})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
