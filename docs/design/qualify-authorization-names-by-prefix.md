# Qualify authorization names by prefix

## Question

How are the resource types, actions, and permissions that different modules register named and
identified, so that they cannot collide and the stored grants keep referring to the right
permission?

## Answer

- Every resource type belongs to a **name prefix**, such as `physical_catalog`, which the module
  that owns the type registers once. Resource types, actions, and permissions have names under the
  prefix of their resource type, and their qualified names, such as `physical_catalog:TABLE_READ`,
  are formed from it. A prefix is chosen for a set of resource types, not for a product, and says
  nothing about the resources themselves.
- A **permission** also has an explicit UUID, written in code, which access control entries store.
  Resource types and actions have no ID of their own; they are identified by their qualified names.
- The **registry is the only definition** of resource types, actions, and permissions. The database
  keeps no copy of them.

The registry rejects a duplicate prefix, a duplicate qualified name across resource types, actions,
and permissions, and a duplicate permission UUID. [Authorization](../authorization.md) describes
how the names and IDs are used.

## Rationale

- **Modules register independently.** A product that embeds the catalog registers its own types
  next to the catalog's. A prefix owned by one module keeps their names apart, and registering the
  prefix once stops two modules from sharing it by accident.
- **The prefix qualifies names and nothing else.** Naming it after what the resources are, such as a
  category, would suggest a classification that authorization does not use. Choosing it for a set of
  resource types rather than a product keeps the names when the types move between products.
- **Consistency by construction.** Permissions and actions take their prefix from their resource
  type, so a permission cannot carry a prefix that differs from the type it is granted on.
- **IDs only where they are stored.** Access control entries store permission IDs, so a permission
  needs an ID that does not change when its name does. Nothing stores the ID of a resource type or an
  action, so an ID there would be one more thing to keep unique for no use.
- **Explicit rather than derived IDs.** An ID derived from the name would change with the name and
  break every stored grant; an explicit ID makes renaming safe and makes the stored contract visible
  in code, where a test pins it.
- **One source of truth.** A copy of the registry in the database has to be kept in step with the
  code and is read by nothing.

## Alternatives

- **Name the prefix a namespace.** The catalog already has namespaces as resources, and ScalarDB
  Cluster has namespaces too, so `physical_catalog:NAMESPACE` would read ambiguously.
- **Name it a scope, a domain, a realm, or a group.** In authorization these usually mean a set of
  granted rights (OAuth scopes), a tenant (Casbin domains, Keycloak realms), or a set of users, which
  the prefix is not.
- **Give resource types and actions UUIDs too.** No stored data refers to them, so the IDs would only
  add another uniqueness rule.
- **Keep permissions and resource types as master tables seeded from the code.** The tables
  duplicated the registry, and nothing read them.

## Consequences

- An access control entry stored with a permission UUID that the registry does not know fails with
  `DATA_INCONSISTENCY` when it is read. Changing a permission's UUID therefore invalidates its
  grants; the UUIDs are pinned by a test.
- The registry must be built wherever access control entries are read, including when authorization
  is disabled and when the catalog is embedded.
- Two names under one prefix cannot coincide even across kinds: a resource type and an action, for
  example, cannot both be `physical_catalog:TABLE`.
