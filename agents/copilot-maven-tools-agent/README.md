# Maven Tools Dependency Agent

Automated dependency upgrade agent for Maven projects using Maven Tools MCP directly for deterministic updates and the GitHub Copilot SDK only for major-upgrade review mode.

This agent is part of the [maven-tools-mcp](https://github.com/arvindand/maven-tools-mcp) dogfooding setup — it runs weekly to keep its own dependencies up to date.

## What It Does

1. Hands the raw `pom.xml` to the Maven Tools MCP `recommend_pom_upgrades` tool — the server walks the parent chain, resolves managed versions, and returns a `deterministicActions[]` list plus a `needsAttention[]` list
2. Applies each `deterministicActions[]` entry directly to `pom.xml` (`explicit_bump` and `bom_bump` use coordinate matching; owned declarations use exact literal/property metadata; `plugin_dep_bump` literal edits are scoped to the owner plugin; `plugin_bump` edits a plugin's own literal version or shared root property)
3. Displays `needsAttention[]` (major upgrades, multi-BOM conflicts, explicit overrides) for visibility — these never auto-apply
4. Uses the Copilot SDK only in `major` mode to surface major updates for manual review
5. Leaves build validation to the repo's normal PR CI
6. Exits non-zero (after applying what it received) when the server reports `incomplete: true`, i.e. some version lookups failed

Apache Maven on the server resolves the effective model. The Python editor uses Expat only to locate exact XML spans and verify current values, owners and shared-property references before preserving-format edits. It rejects stale or ambiguous actions; it does not implement Maven inheritance or BOM resolution. PR creation is handled externally by GitHub Actions (`peter-evans/create-pull-request`).

## Usage

### Prerequisites

- Python 3.12+
- `COPILOT_GITHUB_TOKEN` (or `GH_TOKEN` / `GITHUB_TOKEN`) environment variable with Copilot Requests permission, only for `--mode major`
- Running Maven Tools MCP server (HTTP transport recommended for CI)

### Install

```bash
pip install .
```

The agent requires Python 3.12 or later and uses Copilot SDK 1.0.16. The SDK
downloads and verifies its matching runtime on first managed use; an existing
runtime can be selected with `COPILOT_CLI_PATH`. Only `--mode major` starts a
Copilot session. Dependency checks in the other modes call MCP directly.
Major-review mode waits for the final assistant reply rather than concatenating
streaming events. Session cleanup disconnects the session and stops its runtime.

### Run

```bash
# Dry run - analyze only, no changes
maven-agent -f pom.xml --dry-run

# Apply minor/patch updates using HTTP transport (CI mode)
maven-agent -f pom.xml --http --mcp-url http://localhost:8080/mcp

# Report only - use Copilot SDK + MCP for major upgrade review
maven-agent -f pom.xml --mode major --dry-run
```

### CLI Options

| Option | Default | Description |
|--------|---------|-------------|
| `-f, --pom-file` | `pom.xml` | Path to POM file |
| `-m, --mode` | `minor_patch` | `minor_patch` (direct MCP auto-apply, server mode `MINOR_PATCH`), `major` (Copilot SDK report only), `all` (direct MCP auto-apply, server mode `ALL` — majors treated as deterministic) |
| `--dry-run` | false | Analyze only, no changes |
| `--min-release-age-days` | none | Release cooldown: only upgrade to versions published at least N days ago (no effect on the workflow unless passed) |
| `--http` | false | Use HTTP transport (connect to running MCP server) |
| `--mcp-url` | `http://localhost:8080/mcp` | MCP server URL for HTTP transport |
| `-v, --verbose` | false | Enable verbose logging |

## How It's Used in CI

The weekly self-update workflow (`.github/workflows/dependency-agent-self-update.yml`):

1. Starts the Maven Tools MCP HTTP sidecar (`arvindand/maven-tools-mcp:latest-http`)
2. Runs this agent against the root `pom.xml` with `--http --mode minor_patch`
3. If `pom.xml` changed, resolves both POMs, compares the selected dependencies, and includes the result in the automated PR
4. PR checks cover unit tests, MCP conformance and the JVM image

Manual `major` mode runs still start the same MCP sidecar, but route the analysis through the Copilot SDK. That keeps routine minor/patch updates deterministic while reserving model judgement for major-version migration context.

Required secret: `COPILOT_BOT_PAT` — a fine-grained PAT with:

- Repository contents: write
- Pull requests: write

Manual `major` reviews use a separate `COPILOT_GITHUB_TOKEN` secret with Copilot Requests permission. The scheduled job only needs the PR token.

## Compare resolved dependencies

After a parent or BOM upgrade, check which versions Maven actually picked. The comparison runs locally on two existing JSON exports. It works without an MCP server, an API key or a model.

For each revision of a trusted project, export the same module using the same Maven settings, profiles, JDK and scopes. Save the first file as `before.json` and the second as `after.json`.

```bash
./mvnw org.apache.maven.plugins:maven-dependency-plugin:3.10.0:tree \
  -DoutputType=json -Dverbose=false -DoutputFile=before.json
```

With the agent installed, run

```bash
maven-impact before.json after.json \
  --watch org.apache.tomcat.embed:tomcat-embed-core \
  --watch io.modelcontextprotocol.sdk:mcp-core
```

You can also run `python3 scripts/impact.py` with the same arguments from this directory. The script uses the Python standard library. The export step can execute project build code. Use existing trusted CI exports for an unfamiliar PR.

The Markdown report matches group, artifact, type and classifier. It shows version and scope changes, direct versus transitive dependencies, additions and removals. Each path stops at the selected dependency's parent. Use `--watch` to see a dependency even if its version stayed the same or it was absent in both exports. `--limit 15` shortens the table and keeps watched rows.

Supply one non-empty, unfiltered tree per file, up to 8 MiB each. A failed comparison exits nonzero. A valid export alone cannot tell you if a profile was missing. The report covers project dependencies, including tests by default. Check build plugins, advisory status and the reason a version won separately.

## Running Tests

```bash
pip install ".[dev]"
pytest
```

## Architecture

```text
src/
  analysis/dependency.py   - Report/major-mode dependency models and parsing
  analysis/pom_edits.py    - Bounded XML span discovery and verified version edits
  mcp/direct_client.py     - Direct MCP client for deterministic tool calls
  copilot/sdk_client.py    - GitHub Copilot SDK client for major-review mode
scripts/
  upgrade.py               - Main CLI and upgrade workflow
  impact.py                - Local comparison of two Maven tree exports
tests/
  test_analysis.py         - Dependency model/parser tests
  test_pom_edits.py        - Exact edits, stale values, shared properties and XML safety
```
