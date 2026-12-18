# ScalarDB Analytics Spark

ScalarDB Analytics Spark provides the `ScalarDbAnalyticsCatalog` connector.
The connector retrieves catalog metadata over gRPC and reads registered data sources with Apache Spark.
See the [official design](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/design/) for the request and data flow.

## Build and test

The build resolves ScalarDB Analytics client artifacts from Maven Local.
Follow the root [build instructions](../README.md#build-the-core-artifacts-used-by-spark) before running Mill.

```bash
./mill __.compile
./mill __.test
./mill 'sparkAll[2.13,4.1].assembly'
```

Build the assembly from `sparkAll`, not `spark`. Mill can assemble any module, so
`spark[…].assembly` also succeeds, but it produces a jar without the generated license texts
that is not the published artifact.

Use these commands to format or check Scala sources:

```bash
./mill mill.scalalib.scalafmt/reformatAll
./mill mill.scalalib.scalafmt/checkFormatAll
```

Use these commands to check dependency licenses and generate third-party notices:

```bash
./mill checkLicense
./mill 'sparkAll[2.13,4.1].generateLicenseReport'
```

The notices are generated into the assembly at packaging time and are not committed. See
[`licenses/DEPENDENCY-LICENSE-POLICY.md`](../licenses/DEPENDENCY-LICENSE-POLICY.md).

## Cross-build matrix

| Scala | Spark |
| --- | --- |
| 2.13.16 | 4.0.5 |
| 2.13.17 | 4.1.4 |
| 2.13.18 | 4.2.1 |
| 2.13.18 | 4.3.0 |

Spark 4 is published for Scala 2.13 only, so the build has no Scala 2.12 variant.
Each variant compiles with the Scala version that its Spark release line is built with, because that is the `scala-library` the connector runs on: Scala patch releases are only backward compatible, so code compiled with a newer patch can call library methods that the Spark runtime lacks.
WartRemover runs only on the `[2.13,4.3]` variant, because it is published per full Scala version and no release covers all of the versions above.
Spark 4.0, 4.1, 4.2, and 4.3 share all sources, so the build has no version-specific source directories.

## Submodules

| Module | Description |
| --- | --- |
| `compat/` | Wrappers around Spark APIs whose signature or behavior changed between Spark releases |
| `lib/` | Shared connector implementation |
| `spark/` | Connector implementation. Published to Maven Local only, for builds that compile against it |
| `sparkAll` | Published assembly, `scalardb-analytics-spark-all-<spark>_<scala>`. No sources of its own: it assembles `spark` and its dependencies |
| `datasource/scalardb/` | ScalarDB data source |
| `datasource/dynamodb/` | DynamoDB data source |

Mill 1.0.6 builds the module with JDK 21, the newest JDK that every supported Spark version supports and the one that Microsoft Fabric Runtime 2.0 runs on.
Spark 4.0 and 4.1 run on Java 17 and 21, and Spark 4.2 and 4.3 also on Java 25.
The Scala compiler targets Java 17 (`-release:17`), the oldest JDK that Spark 4 supports, so the connector runs on every Java version that its Spark version supports.
All tests run on JDK 21 by default.
`-release:17` does not check the dependencies, so the weekly CI also runs the unit and integration tests of the `[2.13,4.2]` variant on Java 17 and on Java 25, to catch a dependency class or code path that does not work on them.
To run the tests on another JVM, set `SCALARDB_ANALYTICS_TEST_JVM` to its JVM ID, which Mill downloads:

```bash
SCALARDB_ANALYTICS_TEST_JVM=temurin:25 ./mill 'ciTest[2.13,4.2].unitTest'
```

The assembly relocates selected transitive libraries to avoid conflicts with the Spark runtime.

## License

ScalarDB Analytics Spark is dual-licensed under both the Apache 2.0 License
(found in the [LICENSE](../LICENSE) file) and a commercial license. You may
select, at your option, one of the licenses. For more information about the
commercial license, please [contact us](https://www.scalar-labs.com/contact-us).
