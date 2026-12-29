# Architecture

ScalarDB Analytics runs analytical queries across heterogeneous databases. Two components divide
that work, and they meet only through the catalog's gRPC API:

- The **catalog server** (`scalardb-analytics-core`) owns metadata and access control. It records
  which data sources exist, how to connect to them, and which namespaces, tables, and columns they
  expose, and it decides who may see them.
- The **Spark connector** (`scalardb-analytics-spark`) runs inside Apache Spark. It reads metadata
  from the catalog server through the Java client SDK and reads the data itself directly from the
  registered data sources.

The catalog server never reads table data, and the Spark connector never writes catalog metadata.
Why the catalog is a separate server rather than embedded in the query engine is recorded in
[Run the catalog as a separate server](design/run-the-catalog-as-a-separate-server.md). For the
product-level design, see the
[official design document](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/design/).

## Core concepts

- **Catalog**: the top-level container that users create and that the Spark connector exposes as
  a Spark catalog.
- **Data source**: one external database registered in a catalog, described by a provider payload
  (see [Data sources](data-sources.md)).
- **Namespace** and **table**: the structure discovered from, or declared for, a data source when
  it is registered. Columns carry ScalarDB Analytics data types rather than source-specific types.
- **User**, **role**, and **permission**: the principals and grants that control access to these
  resources (see [Authentication](authentication.md) and [Authorization](authorization.md)).

These resources form one hierarchy, which both the metadata model and authorization follow:

```text
Catalog
  └── Data source
        └── Namespace
              └── Table
                    └── Column
```

## Catalog server structure

The catalog server is a Spring Boot application. Its modules do not form a strict stack: the use
cases and the domain services depend on interfaces (`usecase`, `repository`,
`repository-transaction`, `schema-resolver`), and only `server/base`, which wires the application
together, depends on the implementations. The graph below shows the main-code dependencies between
the server modules; every module also depends on `api` and `lib`, and those edges are left out:

```mermaid
flowchart TD
  base["server/base<br/>gRPC services, interceptors, configuration, dependency injection"]
  usecase["usecase<br/>use case interfaces"]
  usecaseImpl["usecase-impl<br/>one use case per operation: authorization, transactions, orchestration"]
  service["service<br/>domain services such as authorization"]
  repository["repository<br/>data-access interfaces"]
  repositoryTransaction["repository-transaction<br/>transaction contract of the data-access interfaces"]
  repositoryImpl["repository-impl-spring-data-jdbc<br/>data access through ScalarDB SQL"]
  schemaResolver["schema-resolver<br/>SchemaResolver contract"]
  datasource["datasource-jdbc, datasource-scalardb<br/>schema readers"]
  grpc["grpc<br/>Protocol Buffers contract and mappers"]
  domain["domain<br/>server-internal domain objects"]

  base --> usecase & usecaseImpl & service & repositoryImpl & schemaResolver & datasource & grpc
  usecaseImpl --> usecase & service & repository & schemaResolver
  service --> repository
  repositoryImpl --> repository
  datasource --> schemaResolver
  usecaseImpl & service & repository & repositoryImpl --> repositoryTransaction
  usecase & usecaseImpl & service & repository & repositoryImpl --> domain
```

`server/base` also depends on `repository`, `repository-transaction`, and `domain` directly; those
three edges are left out to keep the graph readable.

- `api` holds the models, error codes, and codecs shared with clients. `lib` holds small,
  dependency-free utilities such as functional interfaces that may throw. Both target Java 8 and
  must not depend on server modules, gRPC, or Spring; a new utility that any module may use goes in
  `lib`.
- `grpc-common` holds the client-side gRPC plumbing (channel creation, TLS configuration, health
  checks) shared by `client-sdk` and the CLI. It targets Java 8, and the server does not use it.
- `grpc` holds the Protocol Buffers contract and the MapStruct mappers between protobuf messages
  and `api` models. Both the server and the client SDK depend on it.
- `schema-resolver` defines `SchemaResolver`, the contract for resolving the structure of a data
  source during registration, together with the resolved schema model, its validation, and the
  schema resolution exceptions. `usecase-impl` depends only on this contract. The server's
  implementation, `DefaultSchemaResolver` in `server/base`, reads the source with the readers in
  `datasource-jdbc` and `datasource-scalardb`. An environment that embeds the catalog can declare
  its own `SchemaResolver` instead (see [Data sources](data-sources.md)).
- `repository-transaction` holds the transaction contract that every data-access interface shares:
  `RepositoryTransactionContext`, which each repository operation takes explicitly, and
  `RepositoryTransactionManager`, through which use cases open transactions and which defines how
  an implementation reports a conflict or a commit of unknown outcome. It holds nothing else, so
  that data-access interfaces that cannot depend on each other can still run in one transaction.
- `repository-impl-spring-data-jdbc` stores catalog metadata, whose tables are defined for
  ScalarDB. ScalarDB has no foreign keys or cascading deletes, so use cases enforce referential
  integrity themselves. Why the metadata is stored in ScalarDB is recorded in
  [Store catalog metadata in ScalarDB](design/store-catalog-metadata-in-scalardb.md).

Use cases own authorization: each operation asks whether the caller may perform its action on the
resource before it returns protected results or makes a change, and list operations filter their
results the same way. Which permissions allow the action is decided by the requirement resolvers
that the owner of each resource type registers (see [Authorization](authorization.md)). The gRPC
layer only translates messages and errors. Why authorization
lives in use cases rather than in the gRPC layer is recorded in
[Authorize in use cases](design/authorize-in-use-cases.md).

## Clients

The **Java client SDK** (`client-sdk`) is the only supported way to call the catalog server. It
wraps every gRPC service in a blocking client, manages the channel, TLS, authentication headers,
and retries, and converts every failure into an `AnalyticsException`. The **CLI**
(`client/cli`) and the Spark connector are both built on the SDK, so the SDK and its dependencies
(`api`, `lib`, `grpc`, `grpc-common`) target Java 8.

The SDK retries transient gRPC failures (`UNAVAILABLE`, `DEADLINE_EXCEEDED`,
`RESOURCE_EXHAUSTED`) by default, so any RPC may reach the server more than once for one client
call. **Every RPC must therefore be idempotent** in its final state: receiving the same request
again must leave the catalog as receiving it once would. The response may differ: a repeated create
reports that the entity already exists, and a repeated delete finds nothing to delete. How RPCs meet
this, and why the server does not deduplicate requests, is recorded in
[Make retried RPCs leave the same state](design/make-retried-rpcs-leave-the-same-state.md).

## Spark connector

The Spark connector exposes each catalog as a Spark catalog. When Spark plans a query, the
connector resolves catalogs, namespaces, and tables through the SDK and builds a reader for the
data source's provider. ScalarDB and DynamoDB have their own readers in the connector's
`datasource/` modules; relational databases are read through Spark's JDBC data source. The connector cross-builds for
several Spark and Scala versions; see the [Spark module README](../scalardb-analytics-spark/README.md).

## Representative flow: register a data source

This flow follows one request across the boundaries of the architectural units. The details of
registration itself are in [Data sources](data-sources.md#registration).

1. The CLI sends the provider payload with the catalog and data source names; the SDK attaches the
   access token and calls `DataSourceService.Register`.
2. The authentication interceptor validates the token (see [Authentication](authentication.md)).
3. The gRPC service decodes the payload into a provider object and calls the use case.
4. The use case checks the caller's permission on the catalog
   (see [Authorization](authorization.md)).
5. The use case resolves the structure of the source and stores it in one transaction
   (see [Data sources](data-sources.md#registration)).
6. Any failure surfaces as an `AnalyticsException`, which crosses the gRPC boundary as a status
   (see [Error handling](error-handling.md)).

## Architectural units

| Unit | Explains |
| --- | --- |
| [Data sources](data-sources.md) | Provider payloads, their codecs, and how registration discovers structure |
| [Authentication](authentication.md) | Users, identities, password backends, and access tokens |
| [Authorization](authorization.md) | How permissions, roles, and ScalarDB Cluster delegation are implemented and checked |
| [Error handling](error-handling.md) | The single error code taxonomy and how errors cross the gRPC boundary |

## Design decisions

Each record under [`design/`](design/) answers one design question that shapes the system or one
of the units above:

| Scope | Record | Question |
| --- | --- | --- |
| System | [Run the catalog as a separate server](design/run-the-catalog-as-a-separate-server.md) | Is the catalog embedded in the query engine or run as a separate server? |
| System | [Store catalog metadata in ScalarDB](design/store-catalog-metadata-in-scalardb.md) | Where is catalog metadata stored? |
| System | [Make retried RPCs leave the same state](design/make-retried-rpcs-leave-the-same-state.md) | What must an RPC guarantee when a retry delivers the same request again? |
| Data sources | [Serialize each provider with its own codec](design/serialize-each-provider-with-its-own-codec.md) | How are provider payloads converted between JSON and provider objects? |
| Data sources | [Resolve file references in the CLI](design/resolve-file-references-in-the-cli.md) | Where are `${file:<path>}` references replaced with file contents? |
| Authentication | [Keep one access token per user](design/keep-one-access-token-per-user.md) | How many access tokens can a user hold at once? |
| Authentication | [Read CLI credentials from configuration](design/read-cli-credentials-from-configuration.md) | How does the CLI accept the credentials it signs in with? |
| Authorization | [Authorize in use cases](design/authorize-in-use-cases.md) | In which layer are operations authorized? |
| Authorization | [Delegate ScalarDB resource authorization to ScalarDB Cluster](design/delegate-scalardb-resource-authorization.md) | Which system decides access to the namespaces and tables of ScalarDB data sources? |
| Authorization | [Authorize by action through registered resolvers](design/authorize-by-action-through-registered-resolvers.md) | How does authorization know which permissions allow an operation, and how is it extended? |
| Authorization | [Expand requirements before evaluating them](design/expand-requirements-before-evaluating-them.md) | How are requirements evaluated so that list checks stay cheap and decisions keep their order? |
| Authorization | [Qualify authorization names by prefix](design/qualify-authorization-names-by-prefix.md) | How are registered resource types, actions, and permissions named and identified without colliding? |
| Error handling | [Define error codes per user action](design/define-error-codes-per-user-action.md) | What does one error code represent? |
| Error handling | [Drive control flow from the error code](design/drive-control-flow-from-the-error-code.md) | What decides how code reacts to an error? |
| Error handling | [Use an unchecked AnalyticsException](design/use-an-unchecked-analytics-exception.md) | Is `AnalyticsException` checked or unchecked? |
