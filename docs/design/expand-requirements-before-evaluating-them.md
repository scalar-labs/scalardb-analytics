# Expand requirements before evaluating them

## Question

How is a requirement tree evaluated, so that checking a list stays cheap while the decision, and
the errors it can raise, stay those of checking the requirements in order?

## Answer

Authorization runs in two phases for all the resources of one check or list filter.

1. **Expansion** resolves the requirements level by level. Each level calls the resolver of a type
   once with all the resources at that level, and a resource and action reached from several items
   is resolved once. Expansion also assigns each `Granted` to the grant evaluator that handles its
   resource and detects cycles.
2. **Evaluation** walks each item's requirement in order. `AnyOf` stops at its first satisfied
   option and `AllOf` at its first unsatisfied part. A grant evaluator, which may call an external
   system such as ScalarDB Cluster, is called only when evaluation reaches a `Granted` it handles,
   and each grant is decided once per check.

The steps are listed in [Authorization](../authorization.md#checking-an-operation).

## Rationale

- **Lookups grow with the depth of the hierarchy, not with the number of items.** Resolving the
  resources of one level together, and each shared parent once, keeps the number of resolver calls
  to the number of levels and types.
- **External checks keep the order of the requirements.** Calls to an external system are the
  expensive and failure-prone part. Making them only when evaluation reaches them preserves the
  short-circuit of `AnyOf`, so a check allows and denies, and fails with an error such as an expired
  ScalarDB Cluster token, exactly as checking the requirements in order would.
- **Each phase stays simple.** Expansion only gathers requirements, and resolvers have a single
  form that takes a set of resources. Evaluation only walks trees whose requirements are all known.
- **Cycles are detected.** Resolvers are code that different products register, so requirements can
  refer to one another in a loop; expansion rejects a `Can` that leads back to a resource and action
  on its own path.

## Alternatives

- **Resolve and evaluate one item at a time.** The simplest form, but the lookups grow with the
  number of items in a list.
- **Evaluate partially expanded trees with three-valued logic and expand only undecided items.** This
  reads the least, but interleaves lookups with evaluation, which makes both harder to follow, for a
  saving bounded by the depth of the hierarchy.
- **Let callers pass the resources they have already loaded.** This avoids reading them again, but
  widens the authorization API with resolution hints.

## Consequences

- Expansion also resolves branches that evaluation does not reach, bounded by the depth of the
  hierarchy.
- A list check reads its items and their ancestors by ID, one lookup per type and level, even though
  the list query has already read them. On ScalarDB SQL, one lookup of a set of IDs still reads one
  key at a time.
- Grant evaluators classify every expanded grant before evaluation, so that classification must
  read only local metadata and must not call the external system.
