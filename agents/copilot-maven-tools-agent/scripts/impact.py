"""Compare two resolved, non-verbose Maven dependency trees without running a build."""

import argparse
import json
import re
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
from typing import Any

MAX_BYTES = 8 * 1024 * 1024
# Maven coordinates are rendered in Markdown and may come from third-party POMs.
TOKEN = re.compile(r"[A-Za-z0-9_+.~-]{1,256}")


@dataclass(frozen=True, order=True)
class Artifact:
    ga: str
    packaging: str
    classifier: str

    def label(self) -> str:
        if self.packaging == "jar" and not self.classifier:
            return self.ga
        return f"{self.ga}:{self.packaging}" + (f":{self.classifier}" if self.classifier else "")


@dataclass(frozen=True)
class Selection:
    version: str
    scope: str
    via: tuple[str, ...]

    def display(self) -> str:
        return f"`{self.version}` ({self.scope})"


Tree = dict[Artifact, Selection]


def field(node: dict[str, Any], key: str) -> str:
    value = node.get(key)
    if not isinstance(value, str) or not TOKEN.fullmatch(value):
        raise ValueError(f"missing or invalid {key}")
    return value


def read_tree(path: Path) -> tuple[Artifact, Tree]:
    with path.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise ValueError("tree exceeds 8 MiB")
    result: Tree = {}

    def visit(node: Any, parents: tuple[str, ...]) -> Artifact:
        if not isinstance(node, dict) or len(parents) > 100:
            raise ValueError("invalid or excessively deep tree")
        ga = f"{field(node, 'groupId')}:{field(node, 'artifactId')}"
        classifier = "" if node.get("classifier", "") == "" else field(node, "classifier")
        key = Artifact(ga, field(node, "type"), classifier)
        version = field(node, "version")
        if parents:
            if key in result:
                raise ValueError(f"duplicate {key.label()} — export a non-verbose tree")
            result[key] = Selection(version, field(node, "scope"), parents[1:])
        elif node.get("scope", "") or not node.get("children"):
            raise ValueError("expected a project root with dependencies, check the export")
        children = node.get("children", [])
        if not isinstance(children, list):
            raise ValueError("invalid children list")
        for child in children:
            visit(child, (*parents, key.label()))
        return key

    return visit(json.loads(raw), ()), result


def change(old: Selection | None, new: Selection | None) -> str:
    if old is None:
        return "added"
    if new is None:
        return "removed"
    if old.version != new.version:
        return "version"
    if old.scope != new.scope:
        return "scope"
    if bool(old.via) != bool(new.via):
        return "directness"
    if old.via != new.via:
        return "path"
    return "unchanged"


def route(item: Selection) -> str:
    return " → ".join(f"`{part}`" for part in item.via) or "direct"


def report(before: Path, after: Path, watch: set[str], limit: int) -> str:
    base, old = read_tree(before)
    head, new = read_tree(after)
    if base != head:
        raise ValueError("different project roots, compare the same module")
    keys = old.keys() | new.keys()
    changes = {key: change(old.get(key), new.get(key)) for key in keys}
    counts = Counter(changes.values())
    other = counts["scope"] + counts["directness"] + counts["path"]
    indirect = sum(changes[k] == "version" and bool(new[k].via) for k in keys)
    rows = [k for k in keys if k.ga in watch or changes[k] != "unchanged"]
    rows.sort(key=lambda k: (k.ga not in watch, bool((new.get(k) or old[k]).via), k))
    lines = [
        f"### Resolved dependencies for `{base.label()}`",
        "",
        f"{len(old)} → {len(new)} selected · {counts['version']} version changes "
        f"({indirect} transitive after the update) · "
        f"{counts['added']} added · {counts['removed']} removed · "
        f"{other} scope or path changes at the same version.",
        "",
        "One selected path per dependency. Build plugins, alternate paths and vulnerability "
        "status are outside this comparison.",
    ]
    for ga in sorted(watch - {k.ga for k in keys}):
        lines.append(f"\nWatched `{ga}` was absent from both exports.")
    if rows:
        lines.extend(
            [
                "",
                "| Dependency | Before | After | Selected path to parent |",
                "|---|---|---|---|",
            ]
        )
    shown = 0
    for key in rows:
        if limit and shown >= limit and key.ga not in watch:
            break
        left, right = old.get(key), new.get(key)
        selected = new.get(key) or old[key]
        detail = changes[key]
        if key.ga in watch:
            detail = f"watched, {detail}"
        path = route(selected)
        if left and right and left.via != right.via:
            path = f"{route(left)}<br>→ {route(right)}"
        lines.append(
            f"| `{key.label()}` ({detail}) | {left.display() if left else '—'} "
            f"| {right.display() if right else '—'} | {path} |"
        )
        shown += 1
    if shown < len(rows):
        lines.append(f"\nShowing {shown} of {len(rows)} rows.")
    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument(
        "--watch",
        action="append",
        default=[],
        metavar="GROUP:ARTIFACT",
        help="Always show these coordinates, including unchanged versions",
    )
    parser.add_argument("--limit", type=int, default=0, help="Limit rows, keeping all watches")
    args = parser.parse_args()
    for ga in args.watch:
        if ga.count(":") != 1 or not all(TOKEN.fullmatch(part) for part in ga.split(":")):
            parser.error("--watch expects groupId:artifactId")
    if args.limit < 0:
        parser.error("--limit cannot be negative")
    try:
        print(report(args.before, args.after, set(args.watch), args.limit))
    except (OSError, ValueError, RecursionError) as error:
        parser.error(f"comparison unavailable: {error}")


if __name__ == "__main__":
    main()
