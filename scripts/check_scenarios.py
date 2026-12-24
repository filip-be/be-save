"""Checks that scenarios in docs/ and the tests that reference them stay linked.

See docs/ADR/0003-scenarios-define-expected-behaviour.md for the rules.
"""

import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"

SCENARIO = re.compile(r"(Scenario|Scenario Outline|Scenario Template|Example):")
ID_REFERENCE = re.compile(r"@id:([\w/-]+)")
SLUG = re.compile(r"[a-z0-9]+(-[a-z0-9]+)*")


def main():
    errors = check_feature_files_are_paired()
    scenario_ids = set()
    manual_scenarios = []
    references = find_references()

    for feature_file in sorted(DOCS.rglob("*.feature")):
        scenarios = read_scenarios(feature_file)
        if not scenarios:
            errors.append(f"{relative(feature_file)}: no scenarios found")

        for line_number, tags, comments in scenarios:
            place = f"{relative(feature_file)}:{line_number}"
            ids = [tag.removeprefix("@id:") for tag in tags if tag.startswith("@id:")]
            if len(ids) != 1:
                errors.append(f"{place}: expected one @id tag, found {len(ids)}")
                continue

            scenario_id = ids[0]
            expected_path = feature_file.relative_to(DOCS).with_suffix("").as_posix()
            path, _, slug = scenario_id.rpartition("/")
            if path != expected_path or not SLUG.fullmatch(slug):
                errors.append(f"{place}: id must be {expected_path}/<scenario-slug>, found {scenario_id}")
            if scenario_id in scenario_ids:
                errors.append(f"{place}: duplicate id {scenario_id}")
            scenario_ids.add(scenario_id)

            if "@manual" in tags:
                manual_scenarios.append(scenario_id)
                if not any(re.match(r"# Manual: \S", comment) for comment in comments):
                    errors.append(f"{place}: @manual needs a '# Manual: <reason>' comment above it")
            elif scenario_id not in references:
                errors.append(f"{place}: no test references {scenario_id}")

    for scenario_id, places in references.items():
        if scenario_id not in scenario_ids:
            errors += [f"{place}: unknown scenario {scenario_id}" for place in places]

    print(f"{len(scenario_ids)} scenarios, {len(manual_scenarios)} manual")
    for scenario_id in manual_scenarios:
        print(f"  manual: {scenario_id}")
    for error in errors:
        print(f"ERROR {error}")
    return 1 if errors else 0


def check_feature_files_are_paired():
    """Every <feature>.feature needs a <feature>.md next to it, and the other way round."""
    errors = []
    for file in sorted(DOCS.glob("*/*")):
        if file.parent.name == "ADR" or file.name == "README.md":
            continue
        partner = {".md": ".feature", ".feature": ".md"}.get(file.suffix)
        if partner and not file.with_suffix(partner).exists():
            errors.append(f"{relative(file)}: missing {file.with_suffix(partner).name}")
    return errors


def read_scenarios(feature_file):
    """Returns (line number, tags, comments) for each scenario in the file."""
    scenarios = []
    tags, comments = [], []
    for line_number, line in enumerate(feature_file.read_text(encoding="utf-8").splitlines(), 1):
        line = line.strip()
        if line.startswith("@"):
            tags += line.split(" #")[0].split()
        elif line.startswith("#"):
            comments.append(line)
        elif line:
            if SCENARIO.match(line):
                scenarios.append((line_number, tags, comments))
            tags, comments = [], []
    return scenarios


def find_references():
    """Maps each scenario id mentioned outside the documentation to the places that mention it."""
    command = ["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"]
    listing = subprocess.run(command, cwd=ROOT, capture_output=True, check=True).stdout.decode()

    references = {}
    for name in sorted(set(filter(None, listing.split("\0")))):
        file = ROOT / name
        if name.startswith("docs/") or file.suffix == ".md" or not file.is_file():
            continue
        text = file.read_text(encoding="utf-8", errors="ignore")
        for line_number, line in enumerate(text.splitlines(), 1):
            for scenario_id in ID_REFERENCE.findall(line):
                references.setdefault(scenario_id, []).append(f"{name}:{line_number}")
    return references


def relative(file):
    return file.relative_to(ROOT).as_posix()


if __name__ == "__main__":
    sys.exit(main())
