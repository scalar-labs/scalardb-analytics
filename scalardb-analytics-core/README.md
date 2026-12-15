# ScalarDB Analytics Core

ScalarDB Analytics Core contains the catalog server, Java client SDK, CLI, and shared APIs.
For product concepts and usage, see the [official documentation](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/design/).

## Build

Use JDK 25 and the included Gradle wrapper:

```bash
./gradlew check
```

Publish the same artifacts to Maven Local before building the Spark connector:

```bash
./gradlew publishToMavenLocal
```

## Architecture

The core modules follow dependency inversion: the server depends on use cases and repository interfaces, while infrastructure modules implement those interfaces.

```text
server/base (gRPC + DI) --> usecase-impl --> service --> repository
                                  |             |           |
                                  v             v           v
                               usecase       domain       repository-impl-*
                                  |             |
                                  +------+------+
                                         v
                                        api
```

## Modules

| Module | Description |
| --- | --- |
| `api/` | Models and types shared by the server and clients |
| `lib/` | Utilities and annotations shared across core modules |
| `auth/` | Authentication and authorization component: principals, access tokens, roles, permissions, and the authorization service |
| `physical-catalog/` | Catalogs, data sources, namespaces, tables, and columns: their use cases, including granting permissions by resource name, and their data-access interfaces |
| `repository-transaction/` | Transaction contract of the data-access interfaces: the transaction context and manager, and how transaction failures are reported |
| `repository-impl-spring-data-jdbc/` | Spring Data JDBC repository implementation |
| [`grpc/`](grpc/README.md) | Protocol Buffers definitions and generated gRPC stubs |
| `grpc-common/` | Shared gRPC utilities |
| [`server/`](server/README.md) | Catalog server distributions |
| `client-sdk/` | Java client SDK |
| [`client/cli/`](client/cli/README.md) | Command-line client |
| `schema-resolver/` | `SchemaResolver` contract, resolved schema model, its validation, and the schema resolution exceptions |
| `datasource-jdbc/` | Schema readers for JDBC data sources |
| `datasource-scalardb/` | Schema reader for ScalarDB data sources |

### Catalog components

`auth` and `physical-catalog` are catalog components: products other than the catalog server, such as ScalarDB Analytics labs, embed them and implement their persistence SPIs with their own store. A component therefore must not depend on ScalarDB, ScalarDB SQL, or Spring, directly or transitively, and `auth` must not depend on `physical-catalog`. The `build-logic.catalog-component` plugin applies this rule, and its `checkComponentDependencies` task, part of `check`, fails the build when a component breaks it. Something a component needs from such a library, such as password hashing, is an interface of the component that the product implements (`PasswordHasher`).

## Ports and configuration

- Catalog gRPC port: `11051` (`scalar.db.analytics.server.catalog.port`)

For authentication and authorization settings, see the [official guide](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/authentication-and-authorization).

## License

ScalarDB Analytics Core is dual-licensed under both the Apache 2.0 License
(found in the [LICENSE](../LICENSE) file) and a commercial license. You may
select, at your option, one of the licenses. For more information about the
commercial license, please [contact us](https://www.scalar-labs.com/contact-us).
