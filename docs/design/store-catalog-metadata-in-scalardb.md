# Store catalog metadata in ScalarDB

## Question

Where does the catalog server store its metadata: directly in a relational database, or in
ScalarDB?

## Answer

Catalog metadata is stored in tables defined for ScalarDB. `repository-impl-spring-data-jdbc`
reaches them through ScalarDB SQL (see [Architecture](../architecture.md#catalog-server-structure)).

## Rationale

- **Dogfooding.** The main reason is that ScalarDB Analytics is part of the ScalarDB product
  family and uses ScalarDB itself. The choice is not driven by a capability that only ScalarDB
  provides.
- **One storage interface.** Earlier versions wrote metadata to relational databases directly
  through JDBC, and absorbing the differences between SQL dialects and their error handling was
  costly. ScalarDB hides those differences behind one interface.

## Alternatives

- **Write to a relational database directly through JDBC.** This was the design of earlier
  versions. It gives foreign keys and cascading deletes, but each supported database brings its
  own dialect and error behavior.

## Consequences

- ScalarDB has no foreign keys or cascading deletes, so use cases enforce referential integrity
  themselves: deleting a catalog or data source either fails while it still has children, or,
  when cascading is requested, deletes its descendants in the same transaction.
- Schema design follows ScalarDB's data model: lookups go by partition and clustering keys, and
  cross-partition scans are disabled by default
  (see [Keep one access token per user](keep-one-access-token-per-user.md)).
- Because dogfooding rather than a technical requirement drives the choice, it can be revisited if
  the cost of working within ScalarDB's model outweighs that benefit.
