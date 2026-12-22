#!/usr/bin/env python3
"""Fails when the documents name something the repository does not have, or when the reviewer guide and
docs/requirements.json disagree. Standard library only. Run it from anywhere: python3 scripts/check-docs.py

It checks, in every tracked .md file and in docs/requirements.json:
  - relative links and their heading anchors
  - `file` names, where "..." stands for any folders
  - `ClassName` and `memberName` spans, which must appear in the sources; `*Test` names must be declared classes
  - Gradle tasks after ./gradlew, checked against the modules in settings.gradle.kts and the task name forms below
It does not run Gradle, so it cannot tell that a command succeeds.
"""
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FILES = subprocess.check_output(
    ["git", "ls-files", "--cached", "--others", "--exclude-standard"], cwd=ROOT, text=True
).split("\n")
FILES = [f for f in FILES if f and (ROOT / f).is_file()]
SOURCE_TYPES = (".kt", ".kts", ".xml", ".pro", ".toml", ".properties", ".yml", ".py")
SOURCES = "\n".join((ROOT / f).read_text(errors="ignore") for f in FILES if f.endswith(SOURCE_TYPES))
WORDS = set(re.findall(r"\w+", SOURCES)) | {Path(f).stem for f in FILES if f.endswith(".kt")}
CLASSES = set(re.findall(r"\bclass\s+(\w+)", SOURCES))
MODULES = set(re.findall(r'include\("(:[^"]+)"\)', (ROOT / "settings.gradle.kts").read_text()))
CUSTOM_TASKS = set(re.findall(r'tasks\.register\("(\w+)"', SOURCES))

# Named in the documents, but defined by Android, a library or another project, or produced by a build.
EXTERNAL = set(
    """SkBaseShadowTessellator computeConcaveShadow GithubRemoteMediator SwipeDismissItem SwipeToDismissSamples
    ButtonGroupSamples ListSamples FloatingToolbarSamples SingleSelectConnectedButtonGroupSample
    HorizontalFloatingToolbar WhatsNewSharedBounds MilewayAppRoot FirebaseInstanceIdReceiver SystemJobService
    DiagnosticsReceiver ProfileInstallReceiver GlanceRemoteViewsService setUserAuthenticationRequired flatMapMerge maxSize liveDebugRuntimeClasspath fakeDebugRuntimeClasspath
    timeToInitialDisplayMs""".split()
)
BUILD_OUTPUTS = {"mapping.txt", "verification-metadata.xml", "news-api.md"}
FILE_NAME = re.compile(r"^[\w./*{},-]*\.(kt|kts|java|md|json|xml|yml|toml|pro|py|txt|svg|properties)$")
TASK = re.compile(
    r"^(assemble(Fake|Live)?(Debug|Release)|install(Fake|Live)(Debug|Release)|test(Fake|Live)?(Debug|Release)UnitTest"
    r"|test|lint(Fake|Live)?(Debug|Release)|(verify|record)Roborazzi(Debug)?|dependencies|generateBaselineProfile"
    r"|connectedBenchmarkReleaseAndroidTest)$"
)

errors = []


def fail(where, what):
    errors.append(f"{where}: {what}")


def slugs(path):
    """GitHub's heading anchors."""
    found, seen = set(), {}
    text = re.sub(r"```.*?```", "", path.read_text(), flags=re.S)
    for title in re.findall(r"^#{1,6}\s+(.+?)\s*$", text, flags=re.M):
        title = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", title)
        slug = re.sub(r"[^\w\- ]", "", title.lower()).replace(" ", "-")
        seen[slug] = seen.get(slug, -1) + 1
        found.add(slug if not seen[slug] else f"{slug}-{seen[slug]}")
    return found


def check_link(doc, target):
    if re.match(r"^[a-z]+:", target):
        return
    name, _, anchor = target.partition("#")
    path = (ROOT / doc).parent / name if name else ROOT / doc
    if not path.exists():
        fail(doc, f"link to a missing file: {target}")
    elif anchor and path.suffix == ".md" and anchor not in slugs(path):
        fail(doc, f"link to a missing anchor: {target}")


def has_file(name):
    pattern = re.escape(name).replace(r"\.\.\.", ".*").replace(r"\*", "[^/]*")
    pattern = re.sub(r"\\\{(.*?)\\\}", lambda m: "(" + m[1].replace(",", "|") + ")", pattern)
    return any(re.search(rf"(^|/){pattern}$", f) for f in FILES)


def check_name(where, span):
    if FILE_NAME.match(span):
        if span.rsplit("/", 1)[-1] not in BUILD_OUTPUTS and not has_file(span):
            fail(where, f"missing file: {span}")
        return
    # `Name`, `Name.member`, `Name()` and `member()`; anything else is prose, a command or a value.
    match = re.match(r"^([A-Za-z]\w*)(?:\.([a-z]\w*))?(\(\))?$", span)
    if not match:
        return
    name, member, call = match.groups()
    if name.endswith("Test") and name[0].isupper():
        if name not in CLASSES:
            fail(where, f"missing test class: {name}")
        return
    code_like = member or call or re.search(r"[a-z][A-Z]", name)
    for word in filter(None, (name, member)):
        if code_like and word not in WORDS and word not in EXTERNAL and not TASK.match(word) and word not in CUSTOM_TASKS:
            fail(where, f"name not found in the sources: {word}")


def check_gradle(where, command):
    """Every task after ./gradlew, and every class a --tests filter names."""
    args = re.sub(r"<[^>]*>", "x", command.split("#")[0]).split()
    skip = False
    for i, arg in enumerate(args[1:], 1):
        if skip:
            skip = False
        elif arg in ("--tests", "--configuration"):
            skip = True
            if arg == "--tests" and i + 1 < len(args):
                name = args[i + 1].strip("'\"").split(".")[-1]
                if "*" not in name and name not in CLASSES:
                    fail(where, f"missing test class: {name}")
        elif not arg.startswith("-") and re.match(r"^:?[\w:-]+$", arg):
            module, _, task = arg.rpartition(":")
            if module and module not in MODULES:
                fail(where, f"missing module in Gradle task: {arg}")
            elif not (TASK.match(task) or task in CUSTOM_TASKS):
                fail(where, f"unknown Gradle task: {arg}")


def check_markdown(doc):
    text = (ROOT / doc).read_text()
    blocks = re.findall(r"^[ \t]*```(\w*)\n(.*?)^[ \t]*```", text, flags=re.S | re.M)
    prose = re.sub(r"^[ \t]*```.*?^[ \t]*```", "", text, flags=re.S | re.M)
    for language, block in blocks:
        if language != "mermaid":
            for line in block.replace("\\\n", " ").splitlines():
                if line.strip().startswith("./gradlew"):
                    check_gradle(doc, line.strip())
    for target in re.findall(r'(?:src|srcset)="([^"]+)"', prose):
        check_link(doc, target)
    spans = re.findall(r"`([^`]+)`", prose)
    for target in re.findall(r"\]\(([^)\s]+)\)", re.sub(r"`[^`]*`", "", prose)):
        check_link(doc, target)
    # The notices also name files of the projects the code was adapted from, so only their links are checked.
    if doc == "THIRD_PARTY_NOTICES.md":
        return
    for span in spans:
        span = " ".join(span.split())
        if span.startswith("./gradlew"):
            check_gradle(doc, span)
        else:
            check_name(doc, span)


def check_requirements():
    doc = "docs/requirements.json"
    data = json.loads((ROOT / doc).read_text())
    rows = {}
    for row in data["requirements"]:
        where = f"{doc} {row['id']}"
        if row["id"] in rows:
            fail(where, "duplicate id")
        rows[row["id"]] = row
        if row["status"] not in data["statuses"]:
            fail(where, f"unknown status: {row['status']}")
        for path in row["code"]:
            if not (ROOT / path).is_file():
                fail(where, f"missing file: {path}")
        for name in row["tests"]:
            if name not in CLASSES:
                fail(where, f"missing test class: {name}")
        for command in row["commands"]:
            if command.startswith("./gradlew"):
                check_gradle(where, command)

    guide = "docs/REVIEWER_GUIDE.md"
    seen = set()
    for line in (ROOT / guide).read_text().splitlines():
        if not re.match(r"\| (?:[A-Z]|Sub)\d+ \|", line):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split(" | ")]
        key, where_cell, proof, status = cells[0], cells[2], cells[3], cells[4]
        seen.add(key)
        row = rows.get(key)
        if row is None:
            fail(guide, f"{key} is not in {doc}")
            continue
        word = re.match(r"\w+", status)[0]
        if word != row["status"]:
            fail(key, f"status is {word} in the guide and {row['status']} in {doc}")
        named = set(re.findall(r"\b[A-Z]\w*Test\b(?!\.kt)", f"{where_cell} {proof}"))
        if named != set(row["tests"]):
            fail(key, f"tests differ. Only in the guide: {sorted(named - set(row['tests']))}; "
                 f"only in {doc}: {sorted(set(row['tests']) - named)}")
        listed = {Path(p).name for p in row["code"]}
        for name in re.findall(r"(?<![*\w])[A-Z]\w+\.kts?\b", where_cell):
            if name not in listed:
                fail(key, f"{name} is in the guide and not in the code list of {doc}")
    for key in rows.keys() - seen:
        fail(doc, f"{key} is not a row of {guide}")


for markdown in (f for f in FILES if f.endswith(".md")):
    check_markdown(markdown)
check_requirements()
for error in errors:
    print(error)
print(f"check-docs: {len(errors)} problem(s)")
sys.exit(1 if errors else 0)
