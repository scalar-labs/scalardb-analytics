# Run the catalog as a separate server

## Question

Should the catalog be embedded in the query engine, or run as a separate server that query engines
reach over the network?

## Answer

The catalog runs as its own server. The Spark connector and the CLI reach it only through the
catalog's gRPC API, by way of the Java client SDK (see [Architecture](../architecture.md)).

## Rationale

- The first query engine was Apache Spark. A Spark application runs as a driver and executors that
  are distributed and often short-lived, so a shared, long-running catalog server fits its
  deployment better than a catalog embedded in each application.
- One server is the single place where every request is authenticated and authorized, whichever
  engine or tool sends it. The enterprise edition, separated from this repository in 3.20, enforces
  licensing in the same place.
- Several query engines can work against the same catalog, which is the purpose of the decoupled
  design described in the
  [official design document](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/design/#design).

## Alternatives

- **Embed the catalog in the query engine.** This is a workable design, not a rejected one: an
  early prototype of ScalarDB Analytics embedded the catalog, and the current version of
  scalardb-analytics-labs does too. It was not chosen here because of the deployment and
  centralization reasons above.

## Consequences

- Deployments must run and operate the catalog server in addition to the query engine.
- Every catalog access is a remote call. The SDK retries transient failures, so every RPC must be
  idempotent (see [Clients](../architecture.md#clients)).
