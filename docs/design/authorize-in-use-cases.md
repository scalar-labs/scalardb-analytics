# Authorize in use cases

## Question

Where does the catalog server check whether a caller may perform an operation: in the gRPC layer,
for example in an interceptor, or in the use cases?

## Answer

Each use case authorizes its own operation. It checks the caller's permissions before it returns
protected results or makes a change, and list operations filter their results item by item. The
gRPC layer only translates messages and errors (see [Authorization](../authorization.md)).

## Rationale

- **The check needs data that only the use case reads.** An interceptor sees the RPC name and the
  request message. Deciding which permissions apply requires resolving names to IDs and loading
  the resource and its ancestors, which the use case does anyway to perform the operation.
- **Authorization must hold for every entry point.** The use cases are not reached only through
  gRPC: an environment that embeds the catalog calls them directly. Checking in the use case
  keeps authorization attached to the operation, whatever calls it.
- A use case can run the check inside the operation's transaction, so that the decision and the
  change see the same state. Deleting a catalog, registering or deleting a data source, and
  granting or revoking a permission do so. Operations that only SUPERADMIN may perform, such as
  managing users and roles, check before their transaction starts.
- List operations need their results before they can filter them, which the gRPC layer can do only
  by duplicating the use case's work.

## Alternatives

- **Authorize each RPC in a gRPC interceptor.** This keeps use cases free of authorization code,
  but the interceptor would have to load the same resources as the use case, would not protect
  callers that bypass gRPC, and could not filter list results.

## Consequences

- Every new use case must call the authorization service; nothing in the gRPC layer catches one
  that forgets.
- Use cases depend on the authorization service and receive the caller's identity as a parameter.
