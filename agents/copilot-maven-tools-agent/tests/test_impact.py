"""Contract tests for the standalone Maven tree comparison."""

import json
import sys
from pathlib import Path

import pytest

from scripts.impact import main, report


def node(name, version="1", *children, **attrs):
    return (
        dict(
            groupId="org.example",
            artifactId=name,
            type="jar",
            scope="compile",
            version=version,
            children=list(children),
        )
        | attrs
    )


def tree(tmp_path, filename, *items):
    path = tmp_path / filename
    path.write_text(json.dumps(node("app", "1", *items, scope="")))
    return path


def test_selected_versions_and_watchlist(tmp_path):
    old = tree(tmp_path, "old", node("starter", "1", node("lib"), node("pinned")))
    new = tree(tmp_path, "new", node("starter", "2", node("lib", "2"), node("pinned")))
    result = report(old, new, {"org.example:pinned", "org.example:absent"}, 0)
    assert "2 version changes (1 transitive" in result
    assert "`org.example:pinned` (watched, unchanged)" in result
    assert "`org.example:absent` was absent from both" in result
    assert (
        "`org.example:lib` (version) | `1` (compile) | `2` (compile) | `org.example:starter`"
        in result
    )


def test_exclusion_variants_and_scope(tmp_path):
    old = tree(tmp_path, "old", node("a"), node("a", classifier="tests"), node("b", "1", node("c")))
    new = tree(tmp_path, "new", node("a", scope="test"), node("a", type="zip"), node("b"))
    result = report(old, new, set(), 0)
    assert "1 added · 2 removed · 1 scope" in result
    assert "`org.example:a:jar:tests` (removed)" in result
    assert "`org.example:a:zip` (added)" in result
    assert "`org.example:c` (removed) | `1` (compile) | — | `org.example:b`" in result


def test_competing_roots_show_observed_path_without_guessing_cause(tmp_path):
    old = tree(tmp_path, "old", node("a", "1", node("lib")), node("b"))
    new = tree(tmp_path, "new", node("a"), node("b", "1", node("lib", "2")))
    assert "`org.example:a`<br>→ `org.example:b`" in report(old, new, set(), 0)


def test_unchanged_version_can_move_to_another_parent(tmp_path):
    old = tree(tmp_path, "old", node("a", "1", node("lib")), node("b"))
    new = tree(tmp_path, "new", node("a"), node("b", "1", node("lib")))
    result = report(old, new, {"org.example:lib"}, 0)
    assert "watched, path" in result
    assert "0 version changes" in result


def test_same_version_becomes_direct(tmp_path):
    old = tree(tmp_path, "old", node("a", "1", node("lib")))
    new = tree(tmp_path, "new", node("a"), node("lib"))
    assert "`org.example:lib` (directness)" in report(old, new, set(), 0)


@pytest.mark.parametrize(
    "bad",
    [
        {},
        node("app", scope=""),
        node("other", "1", node("lib"), scope=""),
        node("app", "1", node("a"), node("a", "2"), scope=""),
        node("app", "1", node("a", "bad|version"), scope=""),
        node("app", "1", {"artifactId": "a"}, scope=""),
        node("app", "1", node("a") | {"children": None}, scope=""),
    ],
)
def test_bad_exports_refused(tmp_path, bad):
    old = tree(tmp_path, "old", node("a"))
    new = tmp_path / "new"
    new.write_text(json.dumps(bad))
    with pytest.raises(ValueError):
        report(old, new, set(), 0)


def test_cli_limit_keeps_watches_and_fails_on_truncated_input(tmp_path: Path, monkeypatch, capsys):
    old = tree(tmp_path, "old", node("a"), node("b"))
    new = tree(tmp_path, "new", node("a", "2"), node("b"))
    monkeypatch.setattr(
        sys,
        "argv",
        ["maven-impact", str(old), str(new), "--watch", "org.example:b", "--limit", "1"],
    )
    main()
    out = capsys.readouterr().out
    assert "watched, unchanged" in out and "Showing 1 of 2 rows." in out
    new.write_text("{")
    with pytest.raises(SystemExit) as exc:
        main()
    assert exc.value.code != 0
    assert not capsys.readouterr().out
