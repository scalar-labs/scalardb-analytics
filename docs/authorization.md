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

## Actions, permissions, and requirements

Authorization answers one question: may this user perform this **action** on this resource? A use
case names the action and the resource, such as `GetTable` on a table, and `auth` decides. What an
action needs is not written in the use case; it comes from what the owner of the resource type
registered in the `AuthorizationRegistry` (in `auth`):

- **Resource types** (`ResourceType`), such as catalog, data source, namespace, and table, and the
  **actions** (`Action`) on each.
- **Permissions** (`Permission`): what an administrator grants on a resource. Each permission
  declares the actions it allows on resources of its own type, such as `CATALOG_ADMIN` allowing
  `GetCatalog`, `DeleteCatalog`, `RegisterDataSource`, and `ManagePermissions` on a catalog. The
  permissions that allow an action are its *satisfying permissions*.
- A **requirement resolver** (`RequirementResolver`) for each resource type, which maps resources
  and an action to the action's requirement: a tree of `Granted` (a satisfying permission of the
  action is granted on the resource itself) and `Can` (another action on another resource), combined
  with `AnyOf` and `AllOf`.

Each resource type also registers a **name resolver** (`ResourceNameResolver`), which returns the
path of names of a resource from the top of its hierarchy (`ResourcePath`) for listing permissions.

Resource types, actions, and permissions are named under a **prefix** (`NamePrefix`), which the
module that owns them registers once, such as `physical_catalog`. Their qualified names are the
prefix and the name, such as `physical_catalog:TABLE_READ`. A permission also has an explicit UUID,
written in code, which the stored grants reference; resource types and actions are identified by
their qualified names. The registry rejects a duplicate prefix, qualified name, or permission UUID,
and it is the only definition of these: the database keeps no copy of them. Why they are named and
identified this way is recorded in
[Qualify authorization names by prefix](design/qualify-authorization-names-by-prefix.md).

`physical-catalog` registers the `physical_catalog` prefix, its four resource types, their actions,
the seven permissions, and resolvers that follow the resource hierarchy
(`PhysicalCatalogRequirementResolvers`). An action on a
resource is allowed by a grant on the resource itself or by the matching action on its parent:
reading a table is `AnyOf(Granted, Can(namespace, GetNamespace))`, and so on up to the catalog. A
resource that the resolver does not find is denied.

Permissions do not include one another. A broader permission allows a narrower operation because it
lists the operation's action, and a permission on a parent allows an operation on a child through
the child's resolver. Why the model is built this way is recorded in
[Authorize by action through registered resolvers](design/authorize-by-action-through-registered-resolvers.md).

## Grants and roles

An **access control entry** (`AccessControlEntry`) grants one permission on one resource to a
grantee, which is either a user or a **role**, and a `RoleAssignment` assigns a role to a user. The
RPC names follow `GRANT` and `REVOKE` in ScalarDB SQL, but the model differs where Analytics has its
own resource types: permissions are specific to a resource type, and there is no grant option.

SUPERADMIN is not a permission but a built-in role (`BuiltInRole`) with a fixed ID, which cannot be
deleted.

Users may list their own effective permissions. Listing those of another user or of a role requires
SUPERADMIN. A listing reads the grants, maps each stored permission UUID to the registered
permission, and adds the names of each resource through the name resolver of its type; a resource
that can no longer be found is listed without names. A grant whose permission UUID no registered
permission has fails the listing and the checks of its grantee with `DATA_INCONSISTENCY`.

## Checking an operation

`AuthorizationServiceImpl` in `auth` implements the check, and each use case calls it before
returning protected results or making a change, with `authorize(user, action, resource)` or, for
lists, `filterAuthorized(user, action, items, item -> resource)`. Operations with no resource, such
as creating a catalog or managing users and roles, use `authorizeSuperAdmin`.

1. If the user holds SUPERADMIN, allow. `SuperAdminBypass` is the only place of this rule; the
   requirements and the grant evaluators never see it.
2. Expand the requirements of every checked resource, level by level. Each level calls the resolver
   of a type once with all the resources at that level, and a resource and action reached from
   several items is resolved once. A `Can` that leads back to a resource and action on its own path
   fails as a cycle.
3. Evaluate each item in order. An `AnyOf` stops at its first satisfied option and an `AllOf` at its
   first unsatisfied part. A `Granted` on a resource that a grant evaluator handles, such as a
   [delegated](#scalardb-cluster-delegation) namespace or table, is decided by that evaluator, only
   when evaluation reaches it; any other `Granted` is matched against the user's direct and role
   entries, which are read once per check. Each grant is decided once per check.
4. Allow if the requirement is satisfied; otherwise the use case fails with `ACCESS_DENIED`, and a
   list omits the item.

Asking for an action of one resource type on a resource of another type fails before anything is
resolved. Why expansion and evaluation are separate is recorded in
[Expand requirements before evaluating them](design/expand-requirements-before-evaluating-them.md).

## ScalarDB Cluster delegation

With `acl-delegation` enabled in the ScalarDB Cluster backend settings, ScalarDB Cluster's privileges
replace Analytics entries for the namespaces and tables of ScalarDB data sources. The
[official guide](https://scalardb.scalar-labs.com/docs/latest/scalardb-analytics/authentication-and-authorization#scalardb-authorization-delegation)
lists which system is responsible for each resource.

Delegation replaces only the check on the namespace or table itself. Requirements on ancestors,
such as `CATALOG_READ` for reading a table, are still evaluated against Analytics entries, so a
user who holds such a permission is allowed without the ScalarDB privilege. SUPERADMIN bypasses the
check as usual.

Delegation is a grant evaluator (`GrantEvaluator`), registered with the authorization service when
delegation is enabled. `ScalarDbGrantEvaluator` in `server/base` handles the namespaces and tables
whose data source is a ScalarDB data source, which it looks up itself. For such a resource, it maps
the user to their ScalarDB Cluster username through the user's link, then checks that the user holds
`SELECT` on the ScalarDB namespace or table for the read actions, using the ScalarDB Cluster token
kept from the user's sign-in. Results are cached briefly per user and resource. For a user without a
ScalarDB Cluster identity, the delegated check fails. If the server no longer holds the user's
ScalarDB Cluster token, for example after a restart, the request fails with
`SCALARDB_BACKEND_TOKEN_EXPIRED`, which requires the client to sign in again and so refreshes both
tokens. Granting an Analytics permission on a delegated resource fails with
`RESOURCE_UNDER_ACL_DELEGATION`, because the entry would never be evaluated.

Why ScalarDB Cluster, rather than both systems, decides these resources is recorded in
[design/delegate-scalardb-resource-authorization.md](design/delegate-scalardb-resource-authorization.md).
