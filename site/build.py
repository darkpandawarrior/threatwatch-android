#!/usr/bin/env python3
"""Write the tour page into site/dist from the repository files. Standard library only.

    python3 site/build.py
    python3 site/build.py --requirements path/to/requirements.json
"""
import argparse
import collections
import html
import json
import math
import re
import shutil
import string
import subprocess
from pathlib import Path

SITE = Path(__file__).resolve().parent
ROOT = SITE.parent
DIST = SITE / "dist"
REPO = "https://github.com/darkpandawarrior/threatwatch-android"
WALKTHROUGH = SITE / "media" / "threatwatch-push-demo.mp4"

# The requirement ids carry the area in their letters.
AREAS = {
    "C": "Basics",
    "A": "Sign-in token",
    "F": "Fake backend",
    "S": "Screens",
    "P": "Push",
    "D": "Debug tools",
    "E": "Engineering",
    "O": "Optional items",
    "X": "Extras",
    "Sub": "Submission",
}

# title, module, screenshot name, text beside the picture, alternative text of the picture
JOURNEY = [
    ("Push", "subscriptions", "subs_content",
     "A subscription is a saved filter with a schedule, and the schedule is what sends the push. "
     "These are the subscription rows. There is no test screenshot of the system notification itself.",
     "Subscriptions list: three saved filters with their schedules, two switched on and one paused"),
    ("Alert", "alerts", "alerts_grouped",
     "Tapping the push opens the stories behind it.",
     "Incident alert screen: three new stories grouped under Ransomware Activity and Notable Vulnerabilities"),
    ("Story", "story", "story_from_alert",
     "A story opened from the alert: the takeaway first, then the names involved.",
     "A TLP:AMBER story about Qilin affiliates, with a summary, Watch and Share buttons, and actor, malware, exploit and technique chips"),
    ("Subscription", "subscriptions", "editor_prefilled",
     "Watching a name opens the editor with that name already filled in.",
     "New subscription form with LockBit filled in as the name and as a ransomware filter"),
]


def esc(text):
    return html.escape(text, quote=True)


def inline(text, doc=""):
    """Markdown code spans and links, as HTML. Relative links go to the file on GitHub."""
    def link(match):
        label, url = match.group(1), match.group(2)
        if url.startswith("#"):
            url = f"{REPO}/blob/main/{doc}{url}"
        elif "://" not in url:
            folder = doc.rsplit("/", 1)[0] + "/" if "/" in doc else ""
            url = f"{REPO}/blob/main/{folder}{url}"
        return f'<a href="{url}">{label}</a>'

    out = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", link, esc(text))
    return re.sub(r"`([^`]+)`", r"<code>\1</code>", out)


def read(path):
    return (ROOT / path).read_text(encoding="utf-8")


def section(text, title):
    match = re.search(rf"^## {re.escape(title)}\n(.*?)(?=^## |\Z)", text, re.M | re.S)
    if not match:
        raise SystemExit(f"build.py: heading '## {title}' not found")
    return match.group(1).strip()


def intro():
    for block in read("README.md").split("\n\n"):
        block = block.strip()
        if block and block[0] not in "#<!|`-[>":
            return inline(" ".join(block.split()), "README.md")
    raise SystemExit("build.py: README.md has no opening paragraph")


def tracked(*patterns):
    out = subprocess.run(["git", "-C", str(ROOT), "ls-files", *patterns],
                         check=True, capture_output=True, text=True)
    return out.stdout.split()


def copy(source, folder):
    target = DIST / folder / source.name
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(source, target)
    return f"{folder}/{source.name}"


def media():
    if WALKTHROUGH.is_file():
        src = copy(WALKTHROUGH, "media")
        video = f'<video controls preload="metadata" src="{src}">Walkthrough video</video>'
    else:
        video = (f'<p class="note">The walkthrough video is not on this page yet. Look for it on the '
                 f'<a href="{REPO}/releases">releases page</a>.</p>')
    return video


def journey():
    steps, panels = [], []
    for number, (title, module, name, words, alt) in enumerate(JOURNEY, 1):
        folder = ROOT / "feature" / module / "src" / "test" / "screenshots"
        dark = copy(folder / f"{name}_dark.png", "img")
        light = copy(folder / f"{name}_light.png", "img")
        data = (folder / f"{name}_light.png").read_bytes()
        width, height = int.from_bytes(data[16:20], "big"), int.from_bytes(data[20:24], "big")
        steps.append(f'<li><a href="#step-{number}">{number}. {title}</a></li>')
        panels.append(
            f'<div class="panel" id="step-{number}"><picture>'
            f'<source media="(prefers-color-scheme: light)" srcset="{light}">'
            f'<img src="{dark}" width="{width}" height="{height}" alt="{esc(alt)}"></picture>'
            f"<div><h3>{title}</h3><p>{words}</p></div></div>")
    return "".join(steps), "".join(panels)


def items(values):
    return "<ul>" + "".join(f"<li>{v}</li>" for v in values) + "</ul>"


def requirements(path):
    if not path.is_file():
        raise SystemExit(f"build.py: {path} is missing; pass --requirements")
    data = json.loads(path.read_text(encoding="utf-8"))
    rows, statuses = data["requirements"], data["statuses"]
    sources = {Path(p).stem: p for p in tracked("*.kt")}

    def file_link(name, target):
        if not target:
            return f"<code>{esc(name)}</code>"
        return f'<a href="{REPO}/blob/main/{esc(target)}"><code>{esc(name)}</code></a>'

    cards, areas = [], {}
    for row in rows:
        prefix = re.match(r"[A-Za-z]+", row["id"]).group()
        area = AREAS.get(prefix, prefix)
        areas[area] = None
        parts = []
        if row["code"]:
            parts.append(("Code", items(file_link(p.rsplit("/", 1)[-1], p) for p in row["code"])))
        parts.append(("Tests", items(file_link(t, sources.get(t)) for t in row["tests"])
                      if row["tests"] else "No test is listed."))
        if row["commands"]:
            parts.append(("Command", items(f"<code>{esc(c)}</code>" for c in row["commands"])))
        body = "".join(f"<dt>{k}</dt><dd>{v}</dd>" for k, v in parts)
        limits = ""
        if row["limits"]:
            limits = ('<div class="limit"><p><strong>Limits</strong></p>'
                      + items(inline(x) for x in row["limits"]) + "</div>")
        status = row["status"]
        flag = "" if status == "Done" else " open"
        cards.append(
            f'<li class="req" id="{esc(row["id"])}" data-area="{esc(area)}" data-status="{esc(status)}">'
            f'<span class="badge data">{esc(row["id"])}</span><span class="badge data{flag}">{esc(status)}</span>'
            f'<span class="data">{esc(area)}</span><h3>{inline(row["requirement"])}</h3>'
            f"{limits}<details><summary>Code, tests and commands</summary><dl>{body}</dl></details></li>")

    counts = collections.Counter(r["status"] for r in rows)
    options = lambda values: "".join(f"<option>{esc(v)}</option>" for v in values)
    return rows, {
        "requirements": "".join(cards),
        "areas": options(areas),
        "statuses": options(s for s in statuses if counts[s]),
        "legend": "".join(f"<dt>{esc(k)}</dt><dd>{esc(v)}</dd>" for k, v in statuses.items() if counts[k]),
        "totals": f"{len(rows)} requirements: " + ", ".join(f"{counts[s]} {esc(s)}" for s in statuses if counts[s]),
    }


def dial(rows):
    """One dot per requirement; the ones that are not Done are amber."""
    dots = []
    for i, row in enumerate(rows):
        angle = 2 * math.pi * i / len(rows)
        x, y = 120 + 104 * math.sin(angle), 120 - 104 * math.cos(angle)
        flag = "" if row["status"] == "Done" else " open"
        dots.append(f'<circle class="dot{flag}" cx="{x:.1f}" cy="{y:.1f}" r="3"/>')
    mark = re.findall(r'<path d="([^"]+)"', read("docs/images/banner-dark.svg"))
    shield, cap, face = mark[:3]
    return (
        '<svg class="dial" viewBox="0 0 240 240" role="img" aria-label="A watch dial with one dot for each '
        'requirement, amber where it is not Done, around a shield with a guard in it">'
        f'<circle class="ring" cx="120" cy="120" r="92"/>{"".join(dots)}'
        '<line class="hand" x1="120" y1="28" x2="120" y2="44"/>'
        '<g transform="translate(60 60) scale(5)">'
        f'<path class="shield" d="{shield}"/><g class="guard"><path class="ink" d="{cap}"/>'
        f'<path class="ink" d="{face}"/></g></g></svg>')


def scale():
    text = section(read("docs/PERFORMANCE.md"), "Scale proofs")
    doc = "docs/PERFORMANCE.md"
    out, table, bullets, paragraph = [], [], [], []

    def cells(line):
        return [c.strip() for c in line.strip().strip("|").split("|")]

    def flush():
        if paragraph:
            out.append(f"<p>{inline(' '.join(paragraph), doc)}</p>")
        if bullets:
            out.append(items(inline(b, doc) for b in bullets))
        if table:
            head = "".join(f'<th scope="col">{inline(c, doc)}</th>' for c in cells(table[0]))
            body = "".join(
                "<tr>" + "".join(f'<td data-label="{esc(label)}">{inline(c, doc)}</td>'
                                 for label, c in zip(cells(table[0]), cells(line))) + "</tr>"
                for line in table[2:])
            out.append(f"<table><thead><tr>{head}</tr></thead><tbody>{body}</tbody></table>")
        paragraph.clear()
        bullets.clear()
        table.clear()

    for line in text.splitlines():
        if not line.strip():
            flush()
        elif line.startswith("|"):
            table.append(line)
        elif line.startswith("- "):
            if paragraph:
                flush()
            bullets.append(line[2:])
        elif bullets:
            bullets[-1] += " " + line.strip()
        else:
            paragraph.append(line.strip())
    flush()
    return "".join(out)


def limits(rows):
    listed = [f'<a href="#{esc(r["id"])}">{esc(r["id"])}</a> {inline(x)}' for r in rows for x in r["limits"]]
    gaps = " ".join(section(read("DESIGN.md"), "Known gaps").split())
    return (f"<h3>Design</h3><p>{inline(gaps, 'DESIGN.md')}</p>"
            f"<h3>By requirement</h3>{items(listed)}"
            '<p>What the scale proofs do not show is listed <a href="#scale">with their results</a>.</p>')


def documents():
    found = []
    for path in tracked("*.md", "LICENSE"):
        title = "Licence" if path == "LICENSE" else path
        if path.endswith(".md"):
            body = re.sub(r"\A---\n.*?\n---\n", "", read(path), flags=re.S)
            heading = re.search(r"^# (.+)$", body, re.M)
            title = heading.group(1) if heading else path
        found.append(f'<li><a href="{REPO}/blob/main/{esc(path)}">{esc(title)}</a> '
                     f'<span class="data">{esc(path)}</span></li>')
    return "".join(found)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--requirements", type=Path, default=ROOT / "docs" / "requirements.json")
    args = parser.parse_args()

    shutil.rmtree(DIST, ignore_errors=True)
    DIST.mkdir(parents=True)
    rows, values = requirements(args.requirements)
    values["steps"], values["panels"] = journey()
    values["walkthrough"] = media()
    values.update(repo=REPO, intro=intro(), dial=dial(rows), scale=scale(), limits=limits(rows),
                  documents=documents())
    page = string.Template((SITE / "index.html").read_text(encoding="utf-8")).substitute(values)
    (DIST / "index.html").write_text(page, encoding="utf-8")
    for name in ("style.css", "app.js"):
        shutil.copyfile(SITE / name, DIST / name)
    print(f"site/dist written: {len(rows)} requirements")


if __name__ == "__main__":
    main()
