# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed (Unreleased)

- Start the 3.4.3-SNAPSHOT development cycle. Registry metadata and version-pinned examples remain at 3.4.2.

## [3.4.2] - 2026-12-22

If you run the HTTP image, upgrade to `3.4.2-http`. Spring AI 2.1.1 fixes [request body limits](https://spring.io/security/cve-2026-59493/) and [idle session handling](https://spring.io/security/cve-2026-59490/) for the HTTP transport. STDIO users can keep their existing configuration.

Spring Boot 4.2.1 now manages Tomcat 11.0.30, so the separate Tomcat override is gone. The Maven libraries move to 3.10.3 and local JVM builds use Jib 3.5.4.

## [3.4.1] - 2026-12-12

If your HTTP client sends an `Origin` header, add the exact origin to `MAVEN_TOOLS_HTTP_ALLOWED_ORIGINS` on the server before upgrading. Separate multiple origins with commas. Requests without that header and clients using STDIO work as before. See the [HTTP setup guide](https://github.com/arvindand/maven-tools-mcp/blob/v3.4.1/docs/setup.md#http-transport).

Version lists and release histories now refresh hourly. If you checked for a version just before it was published, a cached negative answer used to outlive the list it came from. That extra cache entry is gone.

The build uses Maven Central. CI runs with read-only repository access. The release workflow checks the MCP publisher checksum and keeps Docker credentials off the Maven command line.

## [3.4.0] - 2026-12-12

In #25, four version edits changed 95 resolved dependency versions. Tomcat stayed on 11.0.27. The weekly PR now includes a comparison of what Maven selected before and after the edit. You can run the same comparison locally with `maven-impact`.

For internal repositories, `MAVEN_REPOSITORY_ONLY=true` restricts lookups to the configured repository and disables OSV, deps.dev and Context7. Skipped security checks are reported as unknown.

This release also updates embedded Tomcat to 11.0.30. Manual major-version reviews now use a separate `COPILOT_GITHUB_TOKEN` secret.

## [3.3.1] - 2026-11-19

### Fixed (3.3.1)

- Allow up to 256 parent and imported-BOM models per POM resolution and in sideloaded bundles, up from 64. Spring Boot 4.1's dependency BOM alone needs 59, so projects with their own parents and a few extra BOMs hit the old cap. The character budget and the 60-second deadline still bound each resolution.
- `analyze_pom_dependencies` and `recommend_pom_upgrades` return `INVALID_INPUT` instead of `INTERNAL_ERROR` for malformed POMs and exhausted resolution budgets. A resolution that runs out of time returns a retryable `EXTERNAL_SERVICE_UNAVAILABLE` error with reason `POM_RESOLUTION_TIMEOUT` and `retryAfter: 2`, since fetched POMs are cached.

### Changed (3.3.1)

- Upgrade the Maven model, artifact and repository-metadata components from 3.10.0 to 3.10.1.
- Align project, runtime, registry and build fallback versions at 3.3.1.
- The resolver integration test reads the expected `maven-model-builder` version from the POM, so dependency updates no longer break it.

## [3.3.0] - 2026-11-15

### Added (3.3.0)

- `recommend_pom_upgrades` scans the effective version of every declared dependency with OSV (`includeSecurityScan`, default `true`). Actions for vulnerable versions carry a `security` object with the target's status, unresolved findings appear first in `needsAttention` as `vulnerable`, and the response includes `securitySummary`.
- Detect root properties that pin a version managed by a parent (for example `snakeyaml.version` under Spring Boot). `analyze_pom_dependencies` returns them as `propertyOverrides`; `recommend_pom_upgrades` reports `property_override` with the pinned and inherited values.
- Relocated artifacts are surfaced: `get_latest_version`, `check_multiple_dependencies`, `compare_dependency_versions` and `analyze_project_health` report `relocation` (for example `mysql:mysql-connector-java` to `com.mysql:mysql-connector-j`), and `recommend_pom_upgrades` reports `relocated` entries in `needsAttention`. In the bulk tools the check is best effort within a time budget so that it cannot push a large batch past its deadline.
- Bulk vulnerability scans prefilter through the OSV batch endpoint, so dependencies without advisories cost one request in total.
- New tool `scan_transitive_vulnerabilities`: finds known vulnerabilities in the transitive dependencies of the given coordinates and shows the shortest path from the root that pulls each one in. Graphs come from deps.dev (`api.deps.dev`), resolved per root without the caller's dependency management, so findings are leads to confirm against the real dependency tree. The default image now exposes 12 tools, `-noc7` 10.
- `recommend_pom_upgrades` covers plugin versions in build plugins and plugin management (`plugin_bump`); `analyze_pom_dependencies` returns them as `rootPluginDeclarations`. The bundled Python agent applies them.
- `minReleaseAgeDays` on `recommend_pom_upgrades` restricts deterministic actions to versions published at least that many days ago, falling back to an older eligible version (`heldBackFrom`). The agent accepts `--min-release-age-days`.
- `recommend_pom_upgrades` sets `incomplete: true` and adds aggregated warnings when version lookups fail, and warns about coordinates not found in the configured repository. The agent exits non-zero on an incomplete run.

### Fixed (3.3.0)

- A throttled repository no longer looks like "artifact not found": an HTTP 404 carrying `Retry-After` (Cloudflare throttling) is reported as `RATE_LIMITED`, is never cached as a missing POM and counts toward the circuit breaker. The reported retry hint is honest up to 24 hours.
- A bulk call that exceeds its time budget returns a retryable `EXTERNAL_SERVICE_UNAVAILABLE` error (`reason: BATCH_TIMEOUT`) instead of `Unexpected error`, and no longer interrupts requests that are in flight. The interrupted requests were counted as upstream failures, which opened the circuit breaker and failed the calls that followed; they now finish and are cached, so a retry resumes where the batch stopped.
- Tools report upstream failures as `RATE_LIMITED` / `EXTERNAL_SERVICE_UNAVAILABLE` with a retry hint instead of raw upstream text or `Unexpected error`; bulk calls where every dependency failed upstream return a tool-level error, and `recommend_pom_upgrades` names the cause in its lookup-failure warning.
- `analyze_project_health` audits the versions it is given. It previously dropped a supplied version and analysed the newest release of any stability, and ignored `stabilityFilter`. Each dependency now reports `currentVersion`, `scannedVersion`, `updateAvailable` and `updateType`; without a version the newest release permitted by `stabilityFilter` is scanned.
- License detection follows the parent chain, so artifacts that inherit their license (for example Apache Commons) are no longer reported as unknown.
- HTTP 429 from the repository is retried with short bounded backoff before it is reported.
- A newer major no longer blocks same-major updates in `recommend_pom_upgrades`: the `major_available` entry is now accompanied by the minor/patch action for the current major.
- Sort Maven 1-era date-stamped builds (`commons-collections:20040616`, `commons-io:20030203.000550`) below real releases. They were reported as the latest version and, in `mode: ALL`, offered as upgrade targets.
- Find a verified fix when the lowest fix boundaries are still vulnerable. `log4j-core:2.14.1` previously reported that no fixed version was available. Stable versions are no longer offered a pre-release as the fix.

### Changed (3.3.0)

- Response shape: `analyze_project_health.analysis_date` is an ISO-8601 timestamp again; the health label moved to `overall_health`, next to the new `average_health_score`.
- Response shape: `compare_dependency_versions` and `analyze_project_health` carry the Context7 orchestration text once at the top level (`context7Guidance` / `context7_guidance`); each dependency has a short `context7Query` instead of its own `context7Guidance` block.
- Response shape: a missing artifact in `get_latest_version`, `analyze_dependency_age` and `analyze_release_patterns` is a top-level `not_found` response instead of being nested inside a success envelope.
- Image-level feature tests (`McpImageFeaturesIT`) run against the JVM image and all three native variants on pull requests, and the release workflow pulls and exercises the published images, checking the reported version and that the `latest` tags point at the release.
- Align project, runtime, registry and build fallback versions at 3.3.0, and update the README and setup guide for the new tools and version-pinned Docker tags.

## [3.2.4] - 2026-10-31

### Fixed (3.2.4)

- Remove the outdated Tomcat 11.0.26 override and inherit Spring Boot's managed 11.0.27, including Apache's October security fixes. Exposure to individual issues depends on the enabled server features and deployment configuration.

### Changed (3.2.4)

- Upgrade Spring Boot from 4.1.1 to 4.1.2 and Spring AI from 2.0.1 to 2.0.2.
- Align project, runtime, registry and build fallback versions at 3.2.4.
- Refresh framework documentation and version-pinned Docker examples; distinguish source builds on main from released tags.

## [3.2.3] - 2026-10-04

### Fixed (3.2.3)

- Preserve recognized release variants such as Guava `jre`/`android` and JDBC `jre11`/`jre17` when comparing versions and recommending POM upgrades. Keep snapshot, release-candidate and unknown qualifiers conservative.
- Resolve OSV fixed boundaries to actual published, compatible Maven versions before verification. Keep vulnerability findings visible if metadata or verification fails; never invent remediation versions.
- Correct the documented default stability filter for `get_latest_version` to `PREFER_STABLE`.

### Changed (3.2.3)

- Update Tomcat to 11.0.26, embedded Maven components and the build distribution to 3.10.0, and the Apache Maven wrapper to 3.3.4 with a verified distribution checksum.
- Update the optional Python agent runtime and development dependencies, including GitHub Copilot SDK 1.0.16. Adapt client configuration, awaited response handling and session disconnection to the current SDK API.
- Normalize SDK session errors for CLI reporting and complete client cleanup even when session disconnection fails. Cleanup exception groups do not discard completed reviews.
- Align project, runtime, registry and build fallback versions at 3.2.3.
- Align architecture, setup, tool schemas, examples, certificate guidance and agent documentation with the released 3.2.2 behavior and known response-field limitations.

## [3.2.2] - 2026-09-06

### Added (3.2.2)

- Regression coverage for credential isolation, CVSS vectors, recovery after upstream failures, bounded input handling, and precise POM edits.

### Changed (3.2.2)

- Delegate effective-model construction and repository metadata parsing to Apache Maven 3.9.16 components; use Maven's license reader and retain the complete version history for release-line selection.
- Evaluate default Maven profiles in isolation from server environment/files. Profile-only and otherwise ambiguous declarations remain visible in analysis and require manual edits.
- Upgrade Spring Boot to 4.1.1, Spring AI to 2.0.1, and Tomcat to 11.0.25, bringing corrected Jackson and Log4j versions.
- Build JVM images with Jib 3.5.2 under a distinct `-jvm` tag, keeping startup output compatible with MCP STDIO.
- Upgrade MCP Java testkit to 0.7.0 and add JVM-image conformance checks to CI.

### Fixed (3.2.2)

- Repair native startup, weighted cache factories, nested error serialization, and cached POM recommendation calls with targeted runtime hints and regression tests.
- Make shell build helpers work from any directory and paths containing spaces; repair Windows routing and error handling, and add its HTTP build option.
- Quote the Mockito agent path for Maven repositories containing spaces; return `INVALID_INPUT` for invalid coordinates.
- Isolate private repository credentials from OSV requests and reject authenticated cross-origin requests and redirects.
- Calculate CVSS v2/v3/v4 vectors and verify newer remediation candidates against OSV; report exact severity counts and avoid caching failed or incomplete security responses.
- Correct imported BOM property scope, direct dependency-management precedence, and coordinate interpolation through Maven Model Builder.
- Apply configured resilience policies, avoid cached transient repository failures, and prevent local rate-limit rejections from opening upstream circuit breakers.
- Bound response sizes, XML nesting, property expansion, model bundles, cache weight and concurrent batches; cancel timed-out work without indefinite executor shutdown waits.
- Apply updater actions only at matching XML locations and current versions; require consistent authorization for shared-property references and reject application-error responses.
- Require successful validation and matching release tags before Docker publication; native smoke checks now exercise MCP instead of ignoring failures.

### Removed (3.2.2)

- Custom metadata XML DTO/Jackson XML dependency, regex license parsing, hand-maintained effective-model merge loops, and guessed property-name edits.

## [3.2.1] - 2026-08-19

**STDIO Transport Fix** — the `java -jar` path documented in `docs/setup.md` started cleanly and
then never answered a request. stdio is now the default transport.

Thanks [@senor14](https://github.com/senor14) for the contribution :)

### Added (3.2.1)

- **MCP wire-protocol conformance IT**: `McpProtocolConformanceIT` boots the server with the `http` profile on a random port and asserts what a client actually observes — the `initialize` handshake, the declared `tools` capability, and a published tool list with unique names, descriptions, and structurally valid input schemas. Complements `MavenMcpServerIT`, which exercises the services directly rather than the protocol surface. ([#14](https://github.com/arvindand/maven-tools-mcp/pull/14))

### Changed (3.2.1)

- **Protocol conformance now runs in CI**: a `protocol-conformance` job runs the wire-protocol ITs on every PR. `McpStdioConformanceIT` launches the packaged jar the way `docs/setup.md` documents and speaks JSON-RPC over its stdin/stdout — reverting the stdio fix above makes it fail. `McpProtocolConformanceIT` now asserts the nine native tool names exactly rather than only the shape of the tool list, and `McpToolsConfigTest` covers the connected-client aggregation with a stubbed `McpSyncClient` instead of deferring to a manual smoke test, so the 3.1.0 Context7 regression would now turn a test red.
- **`skipUTs` / `skipITs` are actually wired**: both properties were declared and set per profile but never referenced by surefire or failsafe, so `-Pintegration` still ran the unit tests and the integration job's `-DskipUTs=true` did nothing.
- **Release metadata**: aligned the project version, MCP runtime metadata, registry manifest, Docker workflow fallbacks, and Unix/Windows build helper fallbacks for 3.2.1.

### Fixed (3.2.1)

- **JAR started but never answered a single MCP request**: `spring.ai.mcp.server.stdio` was only set in `application-docker.yaml`, so every Docker path worked while the `java -jar` invocation documented in `docs/setup.md` came up with no transport at all. Combined with `web-application-type: none` there was nothing left to fail, so the server logged a clean startup and then went silent — from the client side, an indefinite hang with no error or warning. stdio is now enabled in the default profile, with an explicit `stdio: false` in the `http` profile (so the STREAMABLE transport does not come up alongside it) and in the test profile (so no stdio transport attaches to `System.in` under surefire). ([#15](https://github.com/arvindand/maven-tools-mcp/issues/15))

## [3.2.0] - 2026-07-13

**Owned POM Upgrade Targets** — extends the POM-aware upgrade path to platform-managed and build
plugin dependency versions that are directly editable in the caller's POM.

### Added (3.2.0)

- **Root dependency-management upgrade actions**: `recommend_pom_upgrades` now treats direct,
  non-import `<dependencyManagement>` declarations in the input POM as first-class upgrade targets,
  even when a platform/master POM has no normal `<dependencies>` usage. New
  `managed_decl_bump` actions identify whether the client should edit a literal `<version>` or a
  root-owned backing property (`editTarget`, `propertyName`, and `declaredIn`), so non-LLM clients
  can apply the owning edit directly.
- **Build plugin dependency upgrades**: direct dependencies under both `build/plugins` and
  `build/pluginManagement` now surface as `plugin_dep_bump` actions. Each action carries the owner
  plugin coordinate and build path in addition to literal/property edit metadata, covering cases
  such as `com.puppycrawl.tools:checkstyle` inside `maven-checkstyle-plugin`.

### Changed (3.2.0)

- **POM analysis edit ownership**: `EffectivePomResult.rootManagedDeclarations` exposes only direct
  managed entries with an unambiguous edit site in the input POM. Exact property references are
  included only when the property is declared by that root POM; inherited and compound property
  expressions remain non-deterministic and are excluded.
- **Reference updater plugin scoping**: literal plugin dependency actions are applied only inside
  their identified owner plugin block; property-backed plugin dependencies update the exact
  server-supplied property.
- **Release metadata**: aligned the project version, MCP runtime metadata, registry manifest,
  Docker workflow fallbacks, and Unix/Windows build helper fallbacks for 3.2.0.

## [3.1.2] - 2026-07-08

**Parallel STDIO Reliability Patch** — prevents concurrent MCP tool completions from dropping a
JSON-RPC response and leaving agents waiting until timeout.

### Changed (3.1.2)

- **GitHub Actions refresh**: upgraded the official checkout, Java/Python setup, cache, artifact
  upload, Docker login, and pull-request actions to their current supported majors.
- **Release metadata and documentation**: aligned the POM, MCP server metadata, build-script
  fallbacks, registry manifest, and documented protocol version for the 3.1.2 release. The two
  Maven 3.9.16 components now share one version property.

### Fixed (3.1.2)

- **Concurrent stdio responses dropped by the MCP Java SDK**: parallel tool calls could complete on
  different threads and race while emitting to the SDK's unicast response sink, causing `Failed to
  enqueue message`, a missing JSON-RPC response, and cancellation/interruption noise in other
  in-flight Maven Central and OSV work. The stdio profile now serializes only the final response-send
  subscriptions while leaving tool execution concurrent (upstream issue
  [modelcontextprotocol/java-sdk#686](https://github.com/modelcontextprotocol/java-sdk/issues/686)).

## [3.1.1] - 2026-06-14

**Context7 Tool Proxying Fix** — restores the internal Context7 tools (`resolve_library_id`, `query_docs`) that the 3.1.0 Spring AI 2.0 upgrade silently dropped.

### Fixed (3.1.1)

- **Context7 internal tools not exposed under Spring AI 2.0**: after the 3.1.0 platform migration the Context7 MCP client still connected, but its tools were no longer re-exported by the maven-tools server — `tools/list` returned only the 9 native tools. Spring AI 2.0 registers its MCP-client `ToolCallbackProvider` only via `@ConditionalOnMissingBean(ToolCallbackProvider.class)`, so the app's own native-tool provider suppressed it (Spring AI 1.x had wired both automatically). `McpToolsConfig` now aggregates the native `@Tool` callbacks and the connected client's callbacks into a single `ToolCallbackProvider`, restoring the proxying. The `-noc7` variant is unaffected (degrades to native-only). The Context7 tools require `CONTEXT7_API_KEY` to function.

## [3.1.0] - 2026-06-13

**Spring Boot 4 Platform Migration** — upgrades the runtime from Spring Boot 3.5 / Spring AI 1.1 to Spring Boot 4.1 / Spring AI 2.0 (MCP Java SDK 2.0), completes the move to Jackson 3, and replaces the OkHttp transport with the JDK `HttpClient`. The MCP tool surface and every JSON response shape are unchanged — this is a platform refresh, not an API change. `SYNC` server/client mode, the docker-profile stdio enablement, and stderr-only logging are intentionally retained (MCP SDK issue #686 and stdio JSON-RPC safety still apply).

### Changed (3.1.0)

- **Spring Boot 4.1.0 / Spring AI 2.0.0**: upgraded the platform parent and the Spring AI BOM; Spring AI 2.0 brings MCP Java SDK 2.0. Tool definitions, response models, and both transports (stdio + streamable HTTP) are unchanged.
- **Jackson 3**: migrated application and XML-parsing code from Jackson 2 (`com.fasterxml.jackson.databind` / `dataformat`) to Jackson 3 (`tools.jackson.*`). Jackson annotations stay under `com.fasterxml.jackson.annotation` (retained by Jackson 3). Boot's auto-configured Jackson 3 `JsonMapper` now serializes tool responses, and `Optional` / Java time types are handled natively by Jackson 3 core.
- **HTTP transport**: Maven Central / OSV access now uses the JDK `HttpClient` via Spring's `JdkClientHttpRequestFactory` (HTTP/2, normal redirects, connect timeout from `maven.central.timeout`, read timeout + 2s). BASIC / BEARER private-repository authentication is preserved through a `RestClient` request interceptor; connection reuse is managed internally by the JDK client and the Resilience4j retry policy is unchanged.
- **Resilience4j Boot 4 integration**: `resilience4j-spring-boot3` → `resilience4j-spring-boot4`; the `@CircuitBreaker` / `@Retry` / `@RateLimiter` AOP support moved from `spring-boot-starter-aop` to `spring-boot-starter-aspectj`.
- **Native reflection hints**: updated `NativeImageConfiguration` for Spring Framework 7 — field categories use the `ACCESS_*` form and the deprecated `INTROSPECT_*` member categories are dropped (invocation hints already imply introspection).

### Removed (3.1.0)

- **Logback native-stdio version pin**: the `logback.version=1.5.22` override is gone — Boot 4.1's managed Logback keeps native stdio stdout clean (verified by the native `initialize` smoke test).
- **OkHttp transport**: removed the `okhttp-jvm` dependency, the `okhttp.version` property, and the deprecated `OkHttp3ClientHttpRequestFactory`, which is unavailable on Spring Framework 7.
- **`maven.central.connection-pool-size` property**: an OkHttp-specific idle-pool knob with no JDK `HttpClient` equivalent; removed from `application.yaml` and the configuration metadata.
- **Custom Jackson 2 mapper and datatype modules**: deleted `JacksonConfig` and the `jackson-datatype-jdk8` / `jackson-datatype-jsr310` dependencies in favor of Boot's Jackson 3 auto-configuration.

## [3.0.1] - 2026-05-15

**Qualifier Classification Patch** — fixes Maven versions that publish pre-release qualifiers as
dot-separated segments instead of hyphen-separated suffixes.

### Fixed (3.0.1)

- **Dot-separated pre-release qualifiers**: versions such as `1.2.0.Beta1` and `1.2.0.RC1` now
  classify as pre-releases instead of `stable`. Stable-only upgrade paths, including
  `recommend_pom_upgrades`, no longer treat these pre-releases as deterministic minor/patch
  targets.

## [3.0.0] - 2026-05-14

**POM-Aware Dependency Analysis Release** — introduces two new MCP tools that resolve the effective version of every declared dependency in a Maven POM by walking the parent chain, applying `<dependencyManagement>`, and resolving `<scope>import</scope>` BOM imports. Where previous tools answered "what's the latest version of X on Maven Central?", the new tools answer "what version does this POM actually resolve to for X, and which knob in my POM controls it?" Useful for multi-module projects, Spring Boot apps with BOM-managed transitives, and any project where bumping a dependency means bumping a BOM instead.

### Added (3.0.0)

- **`analyze_pom_dependencies` MCP tool**: takes raw POM XML and returns each declared dependency with its effective version classified as `EXPLICIT`, `MANAGED`, or `EXPLICIT_OVERRIDE`, the parent chain that was walked, the BOMs directly imported by the root POM (`rootImportedBoms`), the managing BOM / parent coordinate when applicable, and warnings for any unresolved bits. Optional `sideloadedPoms` argument accepts a bundle of additional POMs (sibling modules, unreleased parents) so monorepos and not-yet-published parents resolve without each side needing to be on Maven Central.
- **`recommend_pom_upgrades` MCP tool**: builds on the resolver to return a split upgrade plan: `deterministic_actions[]` (mechanical `<version>` edits a non-LLM agent applies directly — `explicit_bump` for declared deps, `bom_bump` for user-controllable BOMs where a newer minor/patch is available) and `needs_attention[]` (majors, multi-BOM conflicts, and explicit overrides, each carrying the Maven Central latest so an LLM has full context in one round-trip). Lets the dogfood self-update agent stop parsing Maven XML in Python and skip per-dep `compare_dependency_versions` fan-out. Modes: `MINOR_PATCH` (default — majors route to `needs_attention`) and `ALL` (majors also count as deterministic; rarely the right call).
- **POM resolver service** (`com.arvindand.mcp.maven.pom`): the engine behind both new tools. Walks parent POMs and `<scope>import</scope>` BOMs against Maven Central, interpolates `${name}` and `${project.version}` / `${project.parent.version}` placeholders, merges `<dependencyManagement>` with closest-ancestor-wins semantics (typed `(groupId, artifactId, type, classifier)` keys so `test-jar` and `jar` entries don't collide), walks each imported BOM's own parent chain, and surfaces warnings at every silent-drop site (unresolvable managed version, unreachable parent, BOM fetch failure, parent depth cap). Cycle-safe: a visited-set guard short-circuits pathological / self-referential BOM imports.
- **Multi-BOM conflict tracking**: when two BOMs imported at the same level disagree on a dependency, the first-declared wins per Maven semantics and the losing candidates surface on `EffectiveDependency.conflicts[]` so the caller can detect the ambiguity. For `EXPLICIT_OVERRIDE` deps, `conflicts[]` lists every candidate the override is choosing against. The resolver does not recommend an action — surfacing the raw candidates is intentional so callers (typically an LLM with surrounding code context) can decide whether to pin the version explicitly.
- **`MavenCentralService.fetchPomXml`**: direct repo fetch alongside the existing `maven-metadata.xml` fetcher. Annotated with `@Cacheable` (`maven-pom-xml`, 24h TTL) + `@CircuitBreaker` / `@Retry` / `@RateLimiter`; 404s return `Optional.empty()`, other `RestClientException`s rethrow so the resilience4j stack actually engages.
- **Resolver-level caching**: `EffectivePomResolver.resolve(pomXml)` is `@Cacheable` (1h TTL, 256-entry cap) so a follow-up call on the same POM — e.g., `analyze_pom_dependencies` followed by `recommend_pom_upgrades` — skips the entire parent / DM walk including XML reparse. End-to-end on this repo's own POM: ~2800ms cold → ~80ms warm.

### Changed (3.0.0)

- **Java toolchain**: upgraded from Java 24 to Java 25 (LTS). `<java.version>` bumped in `pom.xml`; `actions/setup-java` pinned to `25` in CI and Docker workflows; README badge updated. Buildpack JDK image is selected automatically from `<java.version>`.
- **`maven-model 3.9.12`** added as a runtime dependency (data classes + Xpp3 reader, ~200KB). Used by the POM resolver. Deliberately not pulling in `maven-model-builder` or `maven-resolver` — the resolution loop is hand-rolled in `com.arvindand.mcp.maven.pom`.
- **Upgrade recommendations scoped to user-controllable BOMs**: `recommend_pom_upgrades` now classifies only BOMs the caller can actually edit in their own POM — the direct `<parent>` and root POM `<dependencyManagement>` imports. Transitively-imported BOMs (e.g., `jackson-bom` inherited through `spring-boot-dependencies`) are silently skipped because there's no `<version>` for the agent to edit; their upgrades surface through whichever user-controllable knob brings them in. Before the change the tool was emitting unactionable bom_bump entries that the agent couldn't apply.
- **Dogfood agent collapses to one MCP call**: the Python self-update agent's deterministic path (minor/patch and `all` modes) now hands the raw `pom.xml` to `recommend_pom_upgrades` and applies the returned `deterministic_actions[]` directly. The previous per-coordinate `compare_dependency_versions` fan-out plus Python POM parsing is gone. Major-review mode still routes through the Copilot SDK.
- **Native image hints**: `EffectivePomResult`, `EffectiveDependency`, `ManagedAlternative`, `PomUpgradeRecommendation`, `UpgradeAction`, and the `NeedsAttention.*` records plus `Source` / `UpgradeMode` enums registered for reflection in `NativeImageConfiguration`.
- **Major version bump (2.x → 3.0)**: signals the qualitative shift from "Maven Central lookups" to "POM-aware analysis." Existing tools that survived consolidation are unchanged; the two new tools are additive.

### Fixed (3.0.0)

- **`project.*` properties scoped to the imported BOM**: when a BOM's `<dependencyManagement>` used `${project.version}` (a common pattern — Spring AI BOM does this), the importer's `project.version` was leaking into the BOM's interpolation context. Every managed entry in such a BOM came back at the importer's version (e.g., `3.0.0` instead of the BOM's `1.1.6`). `project.*` placeholders inside an imported BOM now resolve against that BOM's own coordinates; user-defined properties keep the prior "importer wins" semantics so callers can still override `${spring-ai.version}` etc.
- **`NeedsAttention.kind` JSON discriminator**: Jackson was dropping the `kind()` interface method from the serialized output because record-component serialization doesn't cover interface methods. `kind` was missing from every `needs_attention` entry, leaving clients unable to tell `major_available` / `conflict` / `explicit_override` apart. Now annotated with `@JsonProperty` so it survives serialization (including in the native image).
- **MCP server version metadata**: `application.yaml`'s `spring.ai.mcp.server.version` was left at `2.1.1` during release prep. Bumped to `3.0.0` so the MCP `serverInfo` matches the actual release.

### Removed (3.0.0)

- **`get_version_timeline` tool**: the raw release-history view (timeline entries, velocity trend, stability pattern, recent-activity classification) overlapped substantially with `analyze_release_patterns`, which already exposes the same underlying data as a cadence + maintenance signal. Consolidated down to a single tool; the cadence-and-maintenance view in `analyze_release_patterns` is the canonical one going forward. Consumers still wired to `get_version_timeline` can pin a 2.x Docker tag (`arvindand/maven-tools-mcp:2.1.1` etc.) until they migrate.

  Net tool count for the 3.0 release: 11 (was 10 in 2.x; added `analyze_pom_dependencies` and `recommend_pom_upgrades`, removed `get_version_timeline`).

### Notes (3.0.0)

- **Out of scope**: transitive dependency walking, version range syntax (`[1.0,2.0)` treated as opaque), profile activation, CI-friendly `${revision}` / flatten-maven-plugin output.
- **Perf detail**: `recommend_pom_upgrades` skips the Maven Central lookup for `MANAGED` dependencies without conflicts — their upgrade rides on whichever user-controllable BOM is already being classified, so a per-dep lookup would be wasted work even with cache hits absorbing the cost.
- **Attribution**: the resolution algorithm shape follows [maxxq-org/maxxq-maven](https://github.com/maxxq-org/maxxq-maven) by Guy Chauliac (MIT). See [`NOTICE`](NOTICE).

## [2.1.1] - 2026-05-12

**Dependency Patch Release** - Bumps Spring Boot and Spring AI to the latest stable patch line and retires the temporary MCP SDK BOM override.

### Changed (2.1.1)

- **Spring Boot**: Upgraded from 3.5.13 to 3.5.14 (patch)
- **Spring AI**: Upgraded from 1.1.4 to 1.1.6 (patch)
- **MCP Java SDK**: Removed the manual `mcp-bom` 0.17.2 override; Spring AI 1.1.6 now brings MCP SDK 0.18.2 directly
- **Release Metadata**: Updated project, MCP registry, runtime server, Docker workflow, and build helper fallback versions to 2.1.1

### Notes (2.1.1)

- **Logback STDIO workaround remains**: `logback.version` stays pinned to 1.5.22 because Spring Boot still manages Logback 1.5.32, which previously emitted native-image startup status output on stdout and broke MCP stdio JSON-RPC parsing.

## [2.1.0] - 2026-04-06

**Private Repository Authentication** - Adds support for private Maven repositories (Nexus, Artifactory, GitHub Packages) with configurable authentication.

### Added (2.1.0)

- **Repository Authentication**: Bearer and Basic auth support for private Maven repositories via OkHttp interceptor
- **Configuration Properties**: `maven.central.auth.type`, `maven.central.auth.username`, `maven.central.auth.password`, `maven.central.auth.token`
- **Native Image Support**: Auth config records and enums registered for GraalVM native image compatibility
- **Spring Configuration Metadata**: IDE autocomplete for all new auth properties

### Changed (2.1.0)

- **HttpClientConfig**: Now accepts `MavenCentralProperties` for auth-aware OkHttp client construction
- **MavenCentralProperties**: Extended with nested `Auth` record supporting `NONE`, `BASIC`, and `BEARER` auth types

## [2.0.7] - 2026-04-01

**Dependency Patch Release** - Bumps Spring Boot and Spring AI to latest stable patch versions, pins Copilot SDK for dogfood agent reliability.

### Changed (2.0.7)

- **Spring Boot**: Upgraded from 3.5.12 to 3.5.13 (patch)
- **Spring AI**: Upgraded from 1.1.3 to 1.1.4 (patch)
- **Copilot SDK**: Pinned dogfood agent to ==0.2.0 (ensures correct manylinux_2_28 wheel on CI)

## [2.0.6] - 2026-03-20

**Dependency Update & Dogfood Agent Fix Release** - Upgrades Spring AI to latest stable, fixes three weeks of dogfood agent CI failures caused by Copilot backend requiring permission request handling.

### Changed (2.0.6)

- **Spring AI**: Upgraded from 1.1.2 to 1.1.3 (latest stable)
- **Spring Boot**: Upgraded from 3.5.11 to 3.5.12 (patch)
- **maven-artifact**: Upgraded from 3.9.12 to 3.9.14 (patch)
- **Resilience4j**: Upgraded from 2.3.0 to 2.4.0 (minor)
- **Copilot SDK**: Migrated agent to SDK 0.2.0 API (dataclass configs, `PermissionHandler.approve_all`)
- **Workaround Documentation**: Improved pom.xml comments with clear "remove when" conditions for MCP SDK and Logback temporary overrides

### Fixed (2.0.6)

- **Dogfood Agent CI Failures**: Added `on_permission_request` handler to Copilot SDK session config. The Copilot backend now requires explicit permission handling for MCP tool calls; without it, all tool invocations were denied with "An on_permission_request handler is required"

### Notes (2.0.6)

- **Workaround status review**: MCP SDK 0.17.2 pin and Logback 1.5.22 pin still required. Spring AI 1.1.3 manages MCP SDK 0.17.0 (need >= 0.17.2). Logback 1.5.32 (latest) still has stdout pollution in native stdio images. Both workarounds expected to resolve with Spring AI 2.0.0 GA (~2-3 months)

## [2.0.5] - 2026-02-23

**STDIO Docker Reliability Release** - Restores native stdio MCP startup for VS Code/Copilot after recent dependency updates and temporarily pins Logback to avoid stdout protocol pollution.

### Changed (2.0.5)

- **Native STDIO Docker Build Config**: Explicitly enables Spring AI MCP stdio transport in the `docker` profile (`application-docker.yaml`) so native stdio images respond correctly to MCP `initialize`
- **Self-Update Workflow Ignore List**: Excludes temporary MCP SDK and Logback override dependencies from automated dependency-update PRs

### Fixed (2.0.5)

- **VS Code / Copilot STDIO MCP Startup**: Temporary `logback.version` override to `1.5.22` avoids Logback `1.5.32` startup status output on stdout in native stdio images, which breaks MCP message parsing

## [2.0.4] - 2026-02-22

**Dogfooding & Context7 Compatibility Release** - Adds automated self-update workflow dogfooding, fixes Context7 MCP client startup compatibility, and improves dependency update selection behavior.

### Added (2.0.4)

- **Dogfooding Self-Update Workflow**: Weekly GitHub Actions workflow that runs a local Python dependency-update agent subproject against Maven Tools MCP itself and opens/updates a bot PR for safe minor/patch changes
- **Local Dependency Agent Subproject**: `agents/copilot-maven-tools-agent/` (Copilot SDK + Maven Tools MCP) for repository-local dogfooding automation
- **Server-side Same-Major Fallbacks**: `compare_dependency_versions` can now return a same-major stable fallback suggestion when the latest stable recommendation is a major update (e.g., Spring Boot `3.5.x` patch while `4.x` exists)

### Changed (2.0.4)

- **Context7 MCP Compatibility**: Override MCP Java SDK to `0.17.2` to fix startup failures caused by `202 Accepted` `text/plain` responses for MCP notifications
- **Context7 API Key Support**: Added optional `CONTEXT7_API_KEY` outbound auth support for Context7 MCP client requests (documented as optional; default run configs remain key-free)
- **Dogfooding Agent Selection Logic**: Keeps version semantics in Maven Tools MCP and allows configurable dependency ignores (used for temporary MCP SDK BOM override during dogfooding)
- **Dogfooding Agent Default Model**: Default Copilot model updated to `claude-haiku-4.5`

## [2.0.3] - 2026-02-03

**HTTP Transport Release** - Adds streamable HTTP transport support and Actuator health probes

### Added (2.0.3)

- **Streamable HTTP Transport**: New `http` Spring profile for HTTP-based MCP protocol
  - Endpoint: `/mcp` on port 8080
  - Compatible with HTTP-based MCP clients and container deployments
  - Run with: `--spring.profiles.active=http` or `SPRING_PROFILES_ACTIVE=http`
- **Actuator Health Endpoints**: Container-ready health probes
  - `/actuator/health/liveness` for liveness probe
  - `/actuator/health/readiness` for readiness probe
- **HTTP Docker Image Variant**: New `:latest-http` and `:{version}-http` multi-arch images with streamable HTTP transport

### Changed (2.0.3)

- Added `spring-boot-starter-actuator` dependency for health endpoints
- Build option 8 creates HTTP transport Docker image (`-http` suffix)

## [2.0.2] - 2026-01-17

**Bug Fix Release** - Fixes project health analysis and improves cache thread safety

### Fixed (2.0.2)

- **Project Health Analysis**: Fixed parameter ordering bug in `buildSimpleHealthSummary` that caused `dependencyCount` to always be 0 or incorrect values
- **VulnerabilityService Race Condition**: Fixed potential duplicate OSV requests using atomic `cache.get()` pattern instead of separate check-then-put

### Changed (2.0.2)

- **Code Cleanup**: Removed duplicate `@EnableConfigurationProperties` annotation, improved javadoc clarity

## [2.0.1] - 2026-01-10

**Stability Fixes* - Fixes occassional virtual thread race conditions due to mcp client using ASYNC mode while server uses SYNC. Now both use SYNC.

### Changed (2.0.1)

- **MCP Client Transport**: Changed from ASYNC to SYNC transport as per spring ai guidelines

- **MCP Client Dependency**: Switched from `spring-ai-starter-mcp-client-webflux` to `spring-ai-starter-mcp-client`
  - Standard HTTP client replaces reactive WebFlux client
  
- **Context7 Guidance Hints**: Now available in both image variants
  - `context7.hints.enabled` property controls orchestration instructions in responses
  - Enabled by default in both `:latest` and `:latest-noc7` images
  - Provides actionable guidance even when Context7 tools are unavailable

### Fixed (2.0.1)

- **"Failed to enqueue message" Runtime Error**: Fixed `RuntimeException` from `StdioServerTransportProvider` when multiple async tool calls were made concurrently (e.g., Context7 lookups). Root cause was SYNC server with ASYNC client transport mismatch in MCP Java SDK.

## [2.0.0] - 2025-12-29

**Security & License Intelligence Release** - Adds vulnerability scanning via OSV.dev and license compliance analysis to existing tools

### Added (2.0.0)

- **Vulnerability Scanning (OSV.dev)**:
  - `VulnerabilityService` with OSV.dev API integration for CVE/vulnerability detection
  - `VulnerabilityInfo` model with CVSS severity mapping (CRITICAL, HIGH, MEDIUM, LOW)
  - `SecurityAssessment` with factory methods for clean/unknown/vulnerable states
  - `SecuritySummary` aggregate with builder pattern for bulk results
  - `SecurityFindings` for project health integration with `requiresAction()` helper
  - Caffeine caching (6-hour TTL, 5000 max entries) for vulnerability data
  - Circuit breaker and rate limiter (5 req/s) for OSV API resilience
  - Bounded parallelism with Semaphore (max 5 concurrent scans)

- **License Compliance Analysis**:
  - `LicenseInfo` model with automatic categorization (PERMISSIVE, WEAK_COPYLEFT, STRONG_COPYLEFT, UNKNOWN)
  - `LicenseFindings` aggregate with builder pattern and `needsReview()` helper
  - POM-based license parsing via regex extraction from Maven Central
  - Support for common licenses: Apache, MIT, BSD, GPL, LGPL, MPL, EPL, CDDL, etc.

- **Enhanced Tool Parameters**:
  - `includeSecurityScan` parameter on `compare_dependency_versions` (default: true)
  - `includeSecurityScan` parameter on `analyze_project_health` (default: true)
  - `includeLicenseScan` parameter on `analyze_project_health` (default: true)

- **New Error Codes**:
  - `SECURITY_CHECK_FAILED` for OSV API failures
  - `LICENSE_CHECK_FAILED` for license parsing failures
  - `RATE_LIMITED` for API throttling scenarios

- **Custom Commands & Prompts**:
  - Claude Code slash commands in `.claude/commands/`: `/deps-check`, `/deps-health`, `/deps-upgrade`, `/deps-age`
  - GitHub Copilot prompts in `.github/prompts/`: dependency-audit, security-scan, upgrade-plan
  - Pre-built workflows for common dependency management tasks

### Changed (2.0.0)

- **Response Models Enhanced**:
  - `VersionComparison` now includes optional `SecuritySummary` field
  - `ProjectHealthAnalysis` now includes `SecurityFindings` and `LicenseFindings` fields
  - `DependencyHealthAnalysis` now includes optional `SecurityAssessment` field
  - All changes are backward-compatible via overloaded constructors

- **Health Recommendations**: `buildSimpleHealthSummary()` and `generateHealthRecommendations()` now factor in security and license findings

- **Code Quality**:
  - Added `SUGGESTION` constant in `McpError` to eliminate string literal duplication
  - License categorization checks weak copyleft patterns before strong copyleft for correct LGPL handling

- **Updated Dependencies**:
  - Spring Boot parent updated to 3.5.9 (from 3.5.8)
  - OkHttp updated to 5.3.2 (from 5.2.1)
  - Maven Artifact updated to 3.9.12 (from 3.9.11)

- **Context7 MCP Server 2.0.0 Compatibility**:
  - Updated orchestration instructions for new tool names (`query-docs` replaces `get-library-docs`)
  - Added required `query` parameter to `resolve-library-id` instructions
  - Updated parameter names (`libraryId` replaces `context7CompatibleLibraryID`)
  - Simplified query-based approach (removed `topic`, `mode`, `page`, `limit` references)

- **Improved Tool Descriptions**:
  - Clearer input requirements: "NO versions in input" vs "versions REQUIRED in input"
  - Cross-references between related tools to reduce LLM confusion
  - `analyze_project_health` marked as "PREFERRED for full audits"

## [1.5.3] - 2025-12-16

**MCP Protocol Compatibility Release** - Fixes MCP server startup failure with latest Copilot/Claude clients by upgrading to Spring AI 1.1.2 GA.

### Changed (1.5.3)

- **Updated Dependencies**:
  - Spring AI updated to 1.1.2 (from 1.1.0-M3) - stable GA release with MCP protocol fixes
  - Spring Boot parent updated to 3.5.8 (from 3.5.6)

### Fixed (1.5.3)

- **MCP Protocol Compatibility**: Fixed `Unrecognized field "form"` error in `McpSchema$ClientCapabilities$Elicitation` that prevented server startup with latest MCP clients (GitHub Copilot, Claude Desktop)

## [1.5.2] - 2025-11-07

**Docker Metadata Accuracy Release** - Ensures published images surface the actual build timestamp for auditability across all deployment targets.

### Changed (1.5.2)

- **CI/CD Workflow**: Set `spring-boot.build-image.createdDate=now` during Docker image builds so Docker Hub reports the real creation time instead of the reproducible-build epoch

### Fixed (1.5.2)

- **Image Timestamp Drift**: Eliminated misleading "45 years ago" timestamps on published images by stamping actual build times during image creation

## [1.5.1] - 2025-10-22

**Corporate Environment Support Release** - Adds dual-image build strategy and comprehensive documentation for corporate networks with SSL inspection/MITM proxies.

### Added (1.5.1)

- **Corporate Certificate Guide**: Complete documentation (`CORPORATE-CERTIFICATES.md`) for building custom native images with corporate SSL certificates using Paketo buildpack certificate bindings
- **Dual-Image Build Strategy**: CI/CD now builds 4 image variants (amd64/arm64, with/without Context7) to support different deployment scenarios
- **Spring Profiles for Context7 Control**:
  - `application-no-context7.yaml` - Disables Context7 integration for corporate environments
  - `application-docker.yaml` - Controls Spring Boot banner for clean MCP protocol compliance
- **Image Variants Documentation**: Added comprehensive table in README explaining when to use each image tag (`latest`, `latest-noc7`, `<version>`, `<version>-noc7`)

### Changed (1.5.1)

- **Build Scripts**: Updated all Unix and Windows build scripts to support `-noc7` image builds with Spring profile activation
- **README**: Added troubleshooting section for corporate SSL environments and link to certificate guide
- **CI/CD Workflow**: Enhanced to build and publish 4 multi-architecture image manifests
- **Updated Dependencies**:
  - Resilience4j updated to 2.3.0 (from 2.2.0)

### Fixed (1.5.1)

- **SSL Handshake Issues**: Resolved Context7 connection failures in corporate environments with SSL inspection by providing `-noc7` image variants and custom certificate build solution
- **MCP Protocol Interference**: Fixed Spring Boot banner appearing before logback initialization by using `application-docker.yaml` profile

## [1.5.0] - 2025-10-19

**Performance & Resilience Release** - Introduces OkHttp 5 for HTTP/2 support, circuit breaker patterns, and improved reliability. Includes code quality improvements and dependency updates.

### Added (1.5.0)

- **OkHttp5 Integration**: Direct HTTP/2 support with connection pooling for improved performance and resource efficiency (5.2.1 - latest stable)
- **Resilience4j Patterns**: Added circuit breaker, retry, and rate limiter patterns to `MavenCentralService` for improved reliability
- **Connection Pool Configuration**: New `maven.central.connection-pool-size` property (default: 50) for tuning OkHttp connection pooling
- **Spring Configuration Metadata**: Added `maven.central.connection-pool-size` property documentation for IDE autocomplete support

### Changed (1.5.0)

- **HTTP Client Architecture**: Introduced OkHttp 5.2.1 as the primary HTTP client (replacing SimpleClientHttpRequestFactory) for HTTP/2 support and improved connection pooling
- **Updated Dependencies**:
  - Spring Boot parent updated to 3.5.6 (from 3.5.4)
  - fmt-maven-plugin updated to 2.29 (from 2.27)
- **MCP Client Transport**: Changed from SYNC SSE client to ASYNC streamable-http transport for better performance and compatibility

### Removed (1.5.0)

- **Test Utilities**: Removed unused `ClientStdio` test class (62 lines)
- **Legacy REST Configuration**: Removed direct `SimpleClientHttpRequestFactory` bean in favor of OkHttp5-backed RestClient

## [1.4.0] - 2025-08-17

**Direct Maven Repository Access Release** - All existing MCP tools and features are fully retained with significantly improved accuracy and performance by reading maven-metadata.xml files directly from Maven Central instead of using the search API.

### Added (1.4.0)

- **Maven Metadata XML Parsing:** Now reads maven-metadata.xml files directly from Maven Central repository for accurate version information
- **Jackson XML Support:** Added XML parsing capabilities for universal JVM build tool support
- **Direct Repository Tests:** Comprehensive test coverage for maven-metadata.xml access functionality
- **Improved Version Accuracy:** Eliminates search API delays and version ordering quirks

### Changed (1.4.0)

- **Data Source:** Now uses `https://repo1.maven.org/maven2` maven-metadata.xml files instead of `search.maven.org` Solr API
- **Timestamp Accuracy:** Implemented a more accurate timestamp retrieval method that fetches real timestamps for recent versions via HTTP HEAD requests.
- **Enhanced Performance:** Smaller XML metadata files provide faster response times than large JSON search results
- **Simplified Configuration:** Removed complex strategy patterns for cleaner, more maintainable codebase
- **Updated Dependencies:** Added Jackson XML module for maven-metadata.xml parsing support

### Fixed (1.4.0)

- **Version Ordering Issues:** Direct repository access provides accurate version ordering without Solr search index delays
- **Date-like Version Anomalies:** Fixed incorrect "latest" results for artifacts like commons-io with date-like versions
- **JGit Release Classification:** Service pack releases with `-r` suffix now correctly classified as stable
- **Timestamp Analysis:** Repository metadata provides authoritative version information for analytical features
- **Error Handling:** Graceful null returns for non-existent artifacts instead of exceptions for better API consistency
- **Date/Time Processing:** Improved timestamp parsing using proper Java time APIs for more accurate analytical features

### Removed (1.4.0)

- **Search API Dependency:** Eliminated reliance on `search.maven.org/solrsearch/select` for core functionality
- **Unused Models:** Removed the obsolete `MavenSearchResponse` model after refactoring.
- **Strategy Configuration:** Removed complex strategy patterns for simplified architecture  
- **Legacy Properties:** Deprecated `maven.central.base-url` in favor of `maven.central.repository-base-url`

## [1.3.0] - 2025-08-09

### Added (1.3.0)

- **Type-safe ToolResponse architecture**: Unified response wrapper for all MCP tools with sealed interface pattern
- **Performance optimizations**: Early-exit algorithms with 50-80% performance improvements
- **Enhanced test coverage**: Critical version parsing test scenarios for complex pre-release versions
- **Simplified Context7 orchestration**: Clear step-by-step tool usage instructions with web search fallback

### Changed (1.3.0)

- **BREAKING**: All MCP tool methods now return `ToolResponse` instead of JSON strings for better type safety
- **Context7Guidance model**: Simplified from 5 fields to single `orchestrationInstructions` field for better clarity
- **Library name resolution**: Now uses Maven artifactId directly instead of ecosystem-specific mapping for universal coverage
- **Response format**: Consistent response structure with `ToolResponse.Success<T>` and `ToolResponse.Error`
- **User-Agent Header**: Updated to Maven-Tools-MCP/1.3.0
- **Native image configuration**: Updated reflection hints to include ToolResponse and nested records
- **Algorithm optimizations**: Implemented early-exit optimization in version type classification
- **Stream operations**: Replaced manual loops with optimized stream operations where beneficial
- **Time calculations**: Deduplicated redundant timestamp arithmetic operations

### Fixed (1.3.0)

- **Critical version parsing bug**: Fixed corruption of pre-release versions (e.g., "2.0.0-M1" was becoming "2-milestone-1")
- **Cache configuration**: Resolved type collision issues by using separate cache instances per region
- **SonarQube warnings**: Resolved string literal duplication, cognitive complexity, and primitive null comparison issues

### Removed (1.3.0)

- **Unused code**: Removed duplicate ToolResponseOperation interface and associated error handling method
- **Obsolete dependencies**: Cleaned up JsonResponseService references and inline imports
- **Context7 complexity**: Eliminated redundant guidance fields (suggestedSearch, searchHints, complexity, documentationFocus)
- **Ecosystem-specific logic**: Removed 70+ lines of hardcoded Spring/Hibernate/Jackson library mapping for maintainability

## [1.2.0] - 2025-07-24

### Added (1.2.0)

- **Guided Delegation Architecture**: Context7 guidance hints in Maven tool responses for intelligent LLM orchestration
- `Context7Properties` configuration with `context7.enabled` setting (defaults to true)
- `Context7Guidance` model with smart search suggestions and ecosystem-specific hints
- Context7 guidance integration in response models (when context7.enabled=true):
  - `VersionComparisonResponse` includes migration guidance hints for updates
  - `DependencyAgeResponse` includes modernization guidance for aging/stale dependencies  
  - `ProjectHealthAnalysis` includes upgrade guidance hints for health issues
- Raw Context7 MCP tools automatically exposed via Spring AI MCP client:
  - `resolve-library-id` - Library search and resolution (when context7.enabled=true)
  - `get-library-docs` - Documentation retrieval with topic queries (when context7.enabled=true)
- Enhanced tool descriptions with Context7 guidance references
- Type-safe record models: `ProjectHealthAnalysis`, `VersionsByType` replacing HashMap usage
- `JacksonConfig` with JDK8 and JSR310 module registration for serialization support

### Changed (1.2.0)

- **Simplified Architecture**: Eliminated complex internal Context7 integration (688 lines removed)
- **Tool Consolidation**: Reduced from 10 to 8 tools for better usability:
  - Enhanced `get_latest_version` to replace `get_stable_version` with `preferStable` parameter
  - Enhanced `check_multiple_dependencies` to replace `check_multiple_stable_versions` with `stableOnly` parameter
- **Guided Delegation**: Maven tools now provide Context7 guidance hints instead of internal documentation calls
- **Conditional Context7 Guidance**: Guidance hints only included when `context7.enabled=true` (enabled by default)
- Removed Context7 parameters from Maven tools (includeMigrationGuidance, includeUpgradeStrategy, includeModernizationGuidance)
- Context7 integration enabled by default (context7.enabled=true) with clean responses when disabled
- Updated tool descriptions to reference separate Context7 tool usage for documentation needs

### Fixed (1.2.0)

- Eliminated Context7 data quality issues through guided delegation approach
- Simplified maintenance by removing complex MCP client orchestration
- Enhanced transparency - LLMs can adapt when Context7 returns incorrect results

### Removed (1.2.0)

- **Complex Context7 Integration**: Removed 688 lines of internal Context7 integration code:
  - `DocumentationEnrichmentService` (replaced with guided delegation)
  - `DocumentationEnrichmentProperties` configuration
  - Complex MCP client orchestration and error handling
- **Context7 Tool Parameters**: Removed from Maven tool method signatures:
  - `includeMigrationGuidance` parameter
  - `includeUpgradeStrategy` parameter  
  - `includeModernizationGuidance` parameter
- **Deprecated Tools**: Removed redundant tools to reduce cognitive overload:
  - `get_stable_version` (functionality moved to `get_latest_version` with `preferStable=true`)
  - `check_multiple_stable_versions` (functionality moved to `check_multiple_dependencies` with `stableOnly=true`)

## [1.1.1] - 2025-07-23

### Fixed (1.1.1)

- Native image configuration for analytical intelligence models
- Added reflection hints for all v1.1.0 analytical model classes (DependencyAgeAnalysis, ReleasePatternAnalysis, VersionTimelineAnalysis)
- Proper native image compatibility for new analytical features

## [1.1.0] - 2025-07-23

### Added (1.1.0)

- **Analytical Intelligence Tools**: Four new MCP tools for advanced dependency analysis
  - `analyze_dependency_age` - Classify dependencies as fresh/current/aging/stale with actionable insights
  - `analyze_release_patterns` - Analyze maintenance activity, release velocity, and predict next releases
  - `get_version_timeline` - Enhanced version timeline with temporal analysis and release gap detection
  - `analyze_project_health` - Comprehensive health scoring for multiple dependencies with risk assessment
- **Enhanced MavenCentralService**: Added timestamp-aware methods for age analysis (`getAllVersionsWithTimestamps`, `getRecentVersionsWithTimestamps`)
- **New Model Classes**: Added comprehensive analytical data structures (`DependencyAgeAnalysis`, `ReleasePatternAnalysis`, `VersionTimelineAnalysis`)
- **Virtual Thread Support**: Concurrent bulk analysis for improved performance
- **New Parameters**: Added analytical parameters (`maxAgeInDays`, `monthsToAnalyze`, `versionCount`)

### Changed (1.1.0)

- **Enhanced Tool Descriptions**: Updated existing tool descriptions for better clarity and universal JVM build tool support
- **Improved Documentation**: Updated README.md and CLAUDE.md with analytical intelligence examples and scope decisions
- **User-Agent Header**: Updated to Maven-Tools-MCP/1.1.0

### Performance

- **Bulk Analysis**: Added concurrent processing for multiple dependency health analysis
- **Caching**: Analytical tools leverage existing 24-hour cache infrastructure
- **Memory Optimization**: Efficient data structures for timeline and pattern analysis

## [1.0.0] - 2025-07-23

### Breaking Changes

This major release updates tool names and adds stability parameters while maintaining compatibility with all JVM build tools.

### ⚠️ BREAKING CHANGES

**Tool Renaming for Universal Appeal:**

- `maven_get_latest` → `get_latest_version`
- `maven_get_stable` → `get_stable_version`
- `maven_check_exists` → `check_version_exists`
- `maven_bulk_check_latest` → `check_multiple_dependencies`
- `maven_bulk_check_stable` → `check_multiple_stable_versions`
- `maven_compare_versions` → `compare_dependency_versions`

### Added (1.0.0)

**New Tool Parameters:**

- `preferStable` parameter for `get_latest_version` - prioritizes stable versions in comprehensive analysis
- `stableOnly` parameter for `check_multiple_dependencies` - filters to production-ready versions only
- `onlyStableTargets` parameter for `compare_dependency_versions` - only suggests stable upgrades for production safety

**JVM Build Tool Support:**

- Support for Maven, Gradle, SBT, Mill, and any JVM build tool
- Standard Maven coordinate format for all tools
- Cross-platform examples and documentation

**Stability Controls:**

- Stability preference controls across all tools
- Filtering options for production deployments
- Upgrade safety controls

### Changed (1.0.0)

**Documentation Updates:**

- Application name remains `maven-tools-mcp` for consistency
- Tool descriptions updated for JVM ecosystem support
- Multi-build tool examples and scenarios
- Examples include Kotlin, Scala, Retrofit, Spark dependencies

**README Updates:**

- Build tool support matrix
- Usage examples with stability controls
- Multi-build tool use cases
- Production deployment examples

**Technical:**

- Updated tool method names and parameters
- Version updated to 1.0.0
- Test suite updated for new signatures

## [0.1.3] - 2025-06-30

### Added (0.1.3)

- Comprehensive version info in dependency check results and improved JSON serialization
- Support for multiple builder platforms in Docker configuration (native AMD64 and ARM64 builds)
- Helpful hints and format examples in tool descriptions for better LLM guidance
- Demo GIF and improved documentation for setup and usage

### Changed (0.1.3)

- Refactored and clarified README with detailed command descriptions, examples, and improved user guidance
- Upgraded Spring Boot to 3.5.3
- Internal refactoring for maintainability and clarity
- Improved formatting and readability of tool descriptions

### Fixed (0.1.3)

- Docker build and manifest creation for multi-architecture images
- Build scripts and Docker image configuration for reliability and compatibility
- Response structure for bulk and compare tools

## [0.1.2] - 2025-06-09

### Added (0.1.2)

- Docker support for MCP server deployment with pre-built images and Docker Compose

### Changed (0.1.2)

- Enhanced build tooling and documentation for Docker deployment
- Use maven-artifact for version comparisons

## [0.1.1] - 2025-06-08

### Added (0.1.1)

- Virtual thread support for optimal I/O-bound performance in bulk operations

### Changed (0.1.1)

- Extended cache TTL from 1 hour to 24 hours for optimal performance

### Removed (0.1.1)

- Support for 'snapshot' version type in all tools, API responses, and documentation. Only stable, rc, beta, alpha, and milestone are now supported.
  - Reason: The underlying Maven Central API used for dependency search does not manage or return snapshot versions, so accurate and reliable snapshot support is not possible.
- All code, documentation, and tests for the `maven_analyze_pom` tool (POM file analysis) have been removed.
  - Reason: Full POM analysis is not efficient or LLM-friendly, and is out of scope for this project. Only direct dependency/version tools are supported.

## [0.1.0] - 2025-06-07

### Added (0.1.0)

- Initial release
- MCP tools for Maven dependency management:
  - `maven_get_latest` - Get latest version (stable, rc, beta, alpha, milestone)
  - `maven_check_exists` - Check if version exists
  - `maven_get_stable` - Get latest stable version
  - `maven_bulk_check_latest` - Bulk version checking
  - `maven_bulk_check_stable` - Bulk stable version checking
  - `maven_analyze_pom` - POM file analysis
  - `maven_compare_versions` - Version comparison
- Caching with 1 hour TTL
- Version classification (stable, rc, beta, alpha, milestone)
- Works with Claude Desktop and GitHub Copilot

### Technical (0.1.0)

- Java 24, Spring Boot 3.5.4, Spring AI
- MCP Protocol 2024-11-05
- Unit and integration tests
- Maven Central API integration

[Unreleased]: https://github.com/arvindand/maven-tools-mcp/compare/v3.4.2...HEAD
[3.4.2]: https://github.com/arvindand/maven-tools-mcp/compare/v3.4.1...v3.4.2
[3.4.1]: https://github.com/arvindand/maven-tools-mcp/compare/v3.4.0...v3.4.1
[3.4.0]: https://github.com/arvindand/maven-tools-mcp/compare/v3.3.1...v3.4.0
[3.3.1]: https://github.com/arvindand/maven-tools-mcp/compare/v3.3.0...v3.3.1
[3.3.0]: https://github.com/arvindand/maven-tools-mcp/compare/v3.2.4...v3.3.0
[3.2.4]: https://github.com/arvindand/maven-tools-mcp/compare/v3.2.3...v3.2.4
[3.2.3]: https://github.com/arvindand/maven-tools-mcp/compare/v3.2.2...v3.2.3
[3.2.2]: https://github.com/arvindand/maven-tools-mcp/compare/v3.2.1...v3.2.2
[3.2.0]: https://github.com/arvindand/maven-tools-mcp/compare/v3.1.2...v3.2.0
[3.1.2]: https://github.com/arvindand/maven-tools-mcp/compare/v3.1.1...v3.1.2
[3.1.1]: https://github.com/arvindand/maven-tools-mcp/compare/v3.1.0...v3.1.1
[3.1.0]: https://github.com/arvindand/maven-tools-mcp/compare/v3.0.1...v3.1.0
[3.0.1]: https://github.com/arvindand/maven-tools-mcp/compare/v3.0.0...v3.0.1
[3.0.0]: https://github.com/arvindand/maven-tools-mcp/compare/v2.1.1...v3.0.0
[2.1.1]: https://github.com/arvindand/maven-tools-mcp/compare/v2.1.0...v2.1.1
[2.1.0]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.7...v2.1.0
[2.0.7]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.6...v2.0.7
[2.0.6]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.5...v2.0.6
[2.0.5]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.4...v2.0.5
[2.0.4]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.3...v2.0.4
[2.0.3]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.2...v2.0.3
[2.0.2]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.1...v2.0.2
[2.0.1]: https://github.com/arvindand/maven-tools-mcp/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/arvindand/maven-tools-mcp/compare/v1.5.3...v2.0.0
[1.5.3]: https://github.com/arvindand/maven-tools-mcp/compare/v1.5.2...v1.5.3
[1.5.2]: https://github.com/arvindand/maven-tools-mcp/compare/v1.5.1...v1.5.2
[1.5.1]: https://github.com/arvindand/maven-tools-mcp/compare/v1.5.0...v1.5.1
[1.5.0]: https://github.com/arvindand/maven-tools-mcp/compare/v1.4.0...v1.5.0
[1.4.0]: https://github.com/arvindand/maven-tools-mcp/compare/v1.3.0...v1.4.0
[1.3.0]: https://github.com/arvindand/maven-tools-mcp/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/arvindand/maven-tools-mcp/compare/v1.1.1...v1.2.0
[1.1.1]: https://github.com/arvindand/maven-tools-mcp/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/arvindand/maven-tools-mcp/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/arvindand/maven-tools-mcp/compare/v0.1.3...v1.0.0
[0.1.3]: https://github.com/arvindand/maven-tools-mcp/compare/v0.1.2...v0.1.3
[0.1.2]: https://github.com/arvindand/maven-tools-mcp/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/arvindand/maven-tools-mcp/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/arvindand/maven-tools-mcp/releases/tag/v0.1.0
