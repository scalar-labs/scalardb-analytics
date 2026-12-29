# Authorization

Authorization decides whether an authenticated user may perform an operation on a catalog
resource. It combines access control entries on individual resources, role-based grants, a
built-in superuser role, and, for ScalarDB data sources, delegation to ScalarDB Cluster's own
privileges. Authorization runs only when authentication is enabled
(see [Authentication](authentication.md)); otherwise a no-op `AuthorizationService` allows
everything.

The [official guide](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/authentication-and-authorization#authorization)
defines the model that users see: the permissions, the resource hierarchy, what each operation
requires, SUPERADMIN, and what is delegated to ScalarDB Cluster. This document explains how the
server implements that model.

## Permissions and requirements

A **permission** (`Permission`, in `domain`) names both a resource type and an operation level, so
it is meaningful only on resources of that type. The Java enums are the source of truth. Each
permission and resource type has a deterministic UUID derived from its name, which the stored grants
reference, so renaming an enum value is a breaking change.

Permissions do not include one another, and inheritance through the resource hierarchy is not
stored either. Instead, each operation declares, for every level of the target's ancestry, which
permissions are enough (`PermissionRequirement`), and the requirements are combined with OR. They
are declared next to each operation in `usecase-impl`, which is the canonical list. A broader
permission still allows a narrower operation because the operation lists it: `CATALOG_ADMIN` does
not imply `CATALOG_READ`, but every operation that `CATALOG_READ` allows on a catalog also accepts
`CATALOG_ADMIN`.

## Grants and roles

An **access control entry** (`AccessControlEntry`) grants one permission on one resource to a
grantee, which is either a user or a **role**, and a `RoleAssignment` assigns a role to a user. The
RPC names follow `GRANT` and `REVOKE` in ScalarDB SQL, but the model differs where Analytics has its
own resource types: permissions are specific to a resource type, and there is no grant option.

SUPERADMIN is not a permission but a built-in role (`BuiltInRole`) with a fixed ID, which cannot be
deleted.

Users may list their own effective permissions. Listing those of another user or of a role requires
SUPERADMIN.

## Checking an operation

`AuthorizationServiceImpl` in `service` implements the check, and each use case calls it before
returning protected results or making a change. A use case may load the resource and its ancestors
first to build the requirements:

1. If the user holds SUPERADMIN, allow.
2. For each declared requirement, if the resource is under
   [ScalarDB Cluster delegation](#scalardb-cluster-delegation), ask ScalarDB Cluster; otherwise
   match the user's direct and role entries against the requirement.
3. Allow if any requirement is satisfied; otherwise the use case fails with `ACCESS_DENIED`.

List operations apply the same check to each item and return only the items the user may see.
They load the user's roles and entries once and evaluate the items in memory.

## ScalarDB Cluster delegation

With `acl-delegation` enabled in the ScalarDB Cluster backend settings, ScalarDB Cluster's privileges
replace Analytics entries for the namespaces and tables of ScalarDB data sources. The
[official guide](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/authentication-and-authorization#scalardb-authorization-delegation)
lists which system is responsible for each resource.

Delegation replaces only the check on the namespace or table itself. Requirements on ancestors,
such as `CATALOG_READ` for reading a table, are still evaluated against Analytics entries, so a
user who holds such a permission is allowed without the ScalarDB privilege. SUPERADMIN bypasses the
check as usual.

For a delegated resource, `ScalarDbAuthorizationDelegateImpl` maps the user to their ScalarDB
Cluster username through the user's link, then checks that the user holds `SELECT` on the ScalarDB
namespace or table, using the ScalarDB Cluster token kept from the user's sign-in. Results are cached
briefly per user and resource. For a user without a ScalarDB Cluster identity, the delegated check
fails. If the server no longer holds the user's ScalarDB Cluster token, for example after a
restart, the request fails with `SCALARDB_BACKEND_TOKEN_EXPIRED`, which requires the client to sign
in again and so refreshes both tokens. Granting an Analytics permission on a delegated resource
fails with `RESOURCE_UNDER_ACL_DELEGATION`, because the entry would never be evaluated.

Why ScalarDB Cluster, rather than both systems, decides these resources is recorded in
[design/delegate-scalardb-resource-authorization.md](design/delegate-scalardb-resource-authorization.md).
