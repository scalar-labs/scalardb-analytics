# ScalarDB Analytics

ScalarDB Analytics enables analytical queries across heterogeneous databases managed by ScalarDB. It consists of two decoupled components: a **Universal Data Catalog** (hierarchical metadata management for catalogs, data sources, namespaces, and tables) and a **Query Engine** (Apache Spark connector that fetches metadata from the catalog and reads data from sources). For detailed design, see the [official design document](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/design/).

## Repository Layout

| Directory | Description |
|-----------|-------------|
| [`scalardb-analytics-core/`](scalardb-analytics-core/README.md) | Java server, CLI, client SDK (Gradle) |
| [`scalardb-analytics-spark/`](scalardb-analytics-spark/README.md) | Scala Spark connector (Mill) |
| [`docs/`](docs/README.md) | Developer documentation: architecture and design decisions |

## Where to Find Information

| Topic | Reference |
|-------|-----------|
| Project design & concepts | [Official design document](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/design/) |
| Running analytical queries | [Official query guide](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/run-analytical-queries) |
| Authentication & authorization | [Official auth guide](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/authentication-and-authorization) |
| Architecture, components & flows | [docs/architecture.md](docs/architecture.md) |
| Design decisions & rationale | [docs/design/](docs/design/) |
| Core build & module list | [scalardb-analytics-core/README.md](scalardb-analytics-core/README.md) |
| Spark build & cross-build | [scalardb-analytics-spark/README.md](scalardb-analytics-spark/README.md) |
| Server startup & Docker | [server/README.md](scalardb-analytics-core/server/README.md), [docker/server/README.md](scalardb-analytics-core/docker/server/README.md) |
| CLI usage & commands | [client/cli/README.md](scalardb-analytics-core/client/cli/README.md) |
| Third-party dependency licenses & notices | [licenses/DEPENDENCY-LICENSE-POLICY.md](licenses/DEPENDENCY-LICENSE-POLICY.md) |
| Release process | [.claude/skills/release-process/SKILL.md](.claude/skills/release-process/SKILL.md) |
| Issues, labels, milestones, commits & CHANGELOG | [docs/issue-workflow.md](docs/issue-workflow.md) |

## Development Rules

### Commits, PRs & CHANGELOG

- Follow [docs/issue-workflow.md](docs/issue-workflow.md) for Conventional Commit types and scopes, PR titles, Issue labels and milestones, and when and how to update `CHANGELOG.md`

### Documentation

- **Root README.md**: Project overview, prerequisites, getting started, module links, license
- **Developer documentation** (`docs/`): Architecture, component boundaries, representative flows, and design decisions. Follow the layers and placement rules in [docs/README.md](docs/README.md)
  - Design decisions go to `docs/design/<question>.md`, one question per file, and are rewritten in place when the decision changes. Do not add numbered or immutable ADRs
  - When a change alters a documented boundary, flow, invariant, or decision, update `docs/` in the same PR
- **Module READMEs** (`scalardb-analytics-core/README.md`, `scalardb-analytics-spark/README.md`) and **sub-module READMEs** (e.g., `server/`, `grpc/`, `client/cli/`): Build commands, module listings, configuration, and local orientation. Link to `docs/` instead of explaining architecture
- Do not duplicate information from the official docs — link to them instead

### Code Style & Formatting

- **Java (Core)**: Google Java Format via Spotless, SpotBugs, ErrorProne
- **Scala (Spark)**: Scalafmt, Scalafix, WartRemover
- **Lefthook**: Pre-commit hooks handle trailing space removal, EOF newline enforcement, and `spotlessApply` for Java and Gradle Kotlin DSL files (`.java`, `.kts`). See `lefthook.yml` for details.
- **Source license headers**: Every tracked `.java`, `.scala`, `.kt`, `.kts`, `.py`, and `.mill` file must carry `Copyright Scalar, Inc.` and `SPDX-License-Identifier: Apache-2.0` within its first 12 lines. Spotless inserts the header only for `src/*/java/**/*.java`, so files of the other types need it written by hand. Verify with `./scripts/check-source-license-headers.sh`.

### Java Version Rules

**Policy**: Client-facing modules use Java 8 for broad compatibility. Internal/server-side modules use the latest LTS.

**Client-side modules (Java 8 target)**: `api`, `lib`, `client-sdk`, `client/cli`, `grpc`, `grpc-common`. These are compiled with a modern JDK using `--release 8` (so current Error Prone / NullAway tooling can run) and have their tests executed on a real Java 8 runtime — see `build-logic.java8-conventions`.

**Server-side modules (Java 25)**: `domain`, `usecase`, `usecase-impl`, `service`, `repository`, `repository-transaction`, `repository-impl-spring-data-jdbc`, `server/*`, `tools/*`, `schema-resolver`, `datasource-jdbc`, `datasource-scalardb`. The `build-logic.java-common-conventions` default toolchain is Java 25; modules fall through to it unless they opt into `java8-conventions`.

**Spark module (Java 21, targets Java 17)**: Mill build uses `temurin:21` and compiles with `-release:17`.

> **Note**: The Spark Mill JVM is `temurin:21` because Spark 4.0 and 4.1 run on Java 17 and 21 only: 21 is the newest version that every supported Spark release supports, and Microsoft Fabric Runtime 2.0 runs on it. Spark 4.2 and 4.3 also run on Java 25, but Java 25 is not the Mill JVM until every supported Spark release supports it (Spark 4.0 and 4.1 do not). The Scala compiler uses `-release:17` so the connector still runs on Java 17, the oldest version Spark 4 supports. Every test runs on JDK 21 in the pull request CI. `-release:17` checks only the connector's own code, so the weekly CI (`ci-spark-weekly.yaml`) also runs the unit and integration tests of the `[2.13,4.2]` variant on `temurin:17` and on `temurin:25`: setting `SCALARDB_ANALYTICS_TEST_JVM` to a JVM ID runs every test module on that JVM (`TestJvm` in `build.mill`), so a dependency class or code path that does not work on Java 17 or 25 fails them.

### Build Dependencies

- **Private Maven Repository**: Requires `GPR_USERNAME` / `GPR_PASSWORD` environment variables (or Gradle properties `gprUsername` / `gprPassword`) for `https://maven.pkg.github.com/scalar-labs/scalardb-sql`, which `repository-impl-spring-data-jdbc` resolves. This is a temporary state until ScalarDB SQL is published under an open license.
- **Spark depends on Core**: The Spark module depends on Core artifacts in Maven Local. Run `./gradlew publishToMavenLocal` in `scalardb-analytics-core/` before building Spark.

## Docker

| Image | Purpose |
|-------|---------|
| `ghcr.io/scalar-labs/scalardb-analytics-server` | Catalog server, built from the `server:app` distribution |
| `ghcr.io/scalar-labs/scalardb-analytics-cli` | Command-line client |

Base image: `eclipse-temurin` 25 with the `-jdk-resolute` (server) / `-jre-resolute` (CLI runtime) tag suffix, Ubuntu 26.04, pinned by tag and digest in the Dockerfiles. Dependabot updates the pinned tag, so see the Dockerfiles for the exact version. Runs as non-root user `scalardb` (UID 201) with a nologin shell; the application files stay owned by root.
