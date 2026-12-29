# Authorize by action through registered resolvers

## Question

How does authorization know which permissions allow an operation, and how does a product that
embeds the catalog extend it with resource types of its own?

## Answer

A use case asks only whether the user may perform an action on a resource. The owner of each
resource type registers, in the `AuthorizationRegistry`:

- the actions on the type;
- its permissions, each declaring the actions it allows on resources of that type;
- a requirement resolver, which maps an action on resources of the type to a requirement: `Granted`
  (a permission granted on the resource itself allows the action) and `Can` (another action on
  another resource), combined with `AnyOf` and `AllOf`.

Inheritance along a hierarchy is written from the child: an action on a child accepts the matching
action on its parent, such as reading a table accepting reading its namespace. Permissions do not
include one another. `auth` evaluates requirements against grants and owns neither a resource
hierarchy nor the mapping from actions to permissions. [Authorization](../authorization.md)
describes the model and the check.

## Rationale

- **Products add resource types.** A product that embeds the catalog, such as ScalarDB Analytics
  labs with its Semantic Catalog, authorizes its own resources with the same grants and roles.
  Requirements registered per resource type extend authorization without editing the catalog's use
  cases.
- **Requirements need AND and references to other resources.** A resource can need access to
  several others, such as a semantic model built from tables of several data sources. A tree of
  `Granted` and `Can` with `AnyOf` and `AllOf` expresses that; an OR over one line of ancestors does
  not.
- **One place per resource type.** What an operation needs is defined next to the resource type,
  by its owner, instead of being rebuilt in every use case.
- **Inheritance from the child keeps ancestors unchanged.** A permission lists only the actions of
  its own type, and a child refers to its parent's action. Adding a resource type below an existing
  one changes no definition of the ancestors, and resource types can have different sets of
  permissions.
- **Actions instead of permission inclusion.** That `CATALOG_ADMIN` allows what `CATALOG_READ`
  allows holds because the actions of `CATALOG_ADMIN` contain `GetCatalog`. There is no inclusion
  relation between permissions to maintain or evaluate.
- **`Granted` takes no arguments.** It always means the resource and action being resolved, so it
  cannot be confused with `Can`, which always refers to another resource or action.

## Alternatives

- **Each use case lists the permissions that suffice at each level of the resource's ancestry**,
  combined with OR. This was the previous design. It spreads the knowledge over the callers, offers
  no way for a product to add resource types, and cannot express AND.
- **Define on each permission the actions it allows on the descendants of the resource it is granted
  on**, as Cedar's action groups or Casbin's grouping of actions do. A check is then only "the
  resource is below the grant and the action is in the permission". Every ancestor's permissions
  must list the actions of every descendant type, so adding a type changes the ancestors, and a set
  of actions cannot express AND across resources without separate conditions.
- **Store the relations between resources as data and let the engine follow them**, as Zanzibar
  does. Resolvers would do no lookups, but requirements such as "every source table" need more
  relation constructs than the catalog needs today.
- **Use an external engine such as Casbin or Cedar.** What they add, such as conditions, policy
  analysis, and partial evaluation, is not needed yet; the registry and the evaluation can be
  replaced behind the same interface later.

## Consequences

- Every resource type needs a resolver and permission definitions. Asking for an unregistered
  action, or for an action of another type than the resource, fails.
- Resolvers look up the resources they resolve, so a check reads metadata that the use case may
  already hold.
- Resolvers are code that products add independently, so requirements can loop; a cycle fails at
  run time (see [Expand requirements before evaluating them](expand-requirements-before-evaluating-them.md)).
