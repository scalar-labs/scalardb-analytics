# Delegate ScalarDB resource authorization to ScalarDB Cluster

## Question

When users sign in through ScalarDB Cluster, which system decides access to the namespaces and
tables of ScalarDB data sources?

## Answer

When `acl-delegation` is enabled in the ScalarDB Cluster backend settings, ScalarDB Cluster decides
the namespace and table permission checks for ScalarDB data sources. For a namespace or table of a
ScalarDB data source, Analytics checks that the user holds `SELECT` on the corresponding ScalarDB
namespace or table instead of evaluating its own entries on that resource. Granting Analytics
permissions on such resources is rejected. Catalogs, data sources, and resources of other data
sources stay under Analytics authorization. Delegation is off unless enabled.

Delegation replaces only those namespace and table checks, not the whole authorization of an
operation. An operation that also accepts a permission on an ancestor, such as `CATALOG_READ` for
reading a table, still allows a user who holds that Analytics permission without the ScalarDB
privilege, and SUPERADMIN bypasses the checks as for any other resource.

The behavior of the check is described in
[Authorization](../authorization.md#scalardb-cluster-delegation).

## Rationale

- **One source of truth**: ScalarDB Cluster's privileges already govern the ScalarDB data. Users
  expect them to be authoritative, and maintaining matching grants in two systems is confusing.
- **Scope**: ScalarDB privileges exist at the namespace and table level, which map directly to
  Analytics namespaces and tables. Catalogs and data sources have no ScalarDB equivalent, and other
  data source types offer no comparable privilege system.
- **Permission mapping**: Analytics operations on these resources only read metadata and data, so
  ScalarDB `SELECT` is the privilege that corresponds to `NAMESPACE_READ` and `TABLE_READ`.
- **Identity**: ScalarDB Cluster privileges belong to ScalarDB users, so only users linked to a
  ScalarDB Cluster identity can hold them. For a user without one, the delegated namespace or table
  check fails; the operation is still allowed if the user satisfies another of its requirements,
  such as an Analytics permission on an ancestor.
- **Opt-in**: delegation changes who controls access to existing resources, so operators must
  enable it knowingly.

## Alternatives

- **Evaluate Analytics entries alongside ScalarDB privileges**, allowing access when either system
  allows it, or only when both do. Either way, administrators maintain grants for the same
  resources in two systems, and the effective access is harder to explain than one authoritative
  answer.
- **Synchronize grants between the two systems**, so that Analytics entries mirror ScalarDB
  privileges. This keeps evaluation local, but needs a synchronization mechanism, and access is
  wrong whenever the copy lags behind or diverges from ScalarDB Cluster.

## Consequences

- Access to delegated resources depends on ScalarDB Cluster being reachable; when it is not, the
  check fails with a retryable error rather than falling back.
- The server keeps each user's ScalarDB Cluster token in memory to query privileges on their
  behalf. After a server restart, users must sign in again before they can reach delegated
  resources.
- Privilege results are cached briefly, so a privilege change in ScalarDB Cluster takes effect
  after the cache entry expires.
