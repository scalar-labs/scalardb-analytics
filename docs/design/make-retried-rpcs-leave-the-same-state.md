# Make retried RPCs leave the same state

## Question

The client SDK retries transient gRPC failures, so one client call may reach the server more than
once. What must an RPC guarantee when it receives the same request again, and how does it achieve
that?

## Answer

Idempotency is defined by the final state: executing a request again must leave the catalog in the
same state as executing it once. The response may differ, because the server does not remember
which requests it has already processed. Each kind of RPC meets this as follows:

| Kind | A repeated request | Final state |
| --- | --- | --- |
| Create, register, grant | Fails with the matching `*_ALREADY_EXISTS`, `PERMISSION_ALREADY_GRANTED`, or `ROLE_ALREADY_ASSIGNED` | Unchanged by the repetition |
| Delete, unregister, revoke | Finds nothing to remove: a delete returns `false`, and a revoke succeeds without effect | Unchanged by the repetition |
| Link, unlink a backend user | Fails with `BACKEND_USER_ALREADY_LINKED` or `BACKEND_USER_LINK_NOT_FOUND` | Unchanged by the repetition |
| Read and list | Returns the current state | Not changed |
| Sign-in | Replaces the user's token again; the token in the last response is the valid one | One token per user (see [Keep one access token per user](keep-one-access-token-per-user.md)) |

A new RPC complies when each of its effects is keyed by the names or IDs in the request, so that a
repetition finds the effect already applied, and when it sets values rather than applying
increments. Callers that see `*_ALREADY_EXISTS` after a call that may have been retried cannot tell
whether their own earlier attempt created the entity.

## Rationale

- Catalog resources are identified by names that are unique within their parent, so the uniqueness
  check that rejects a duplicate create is what makes the repetition harmless. No extra mechanism
  is needed.
- Remembering processed requests would need a table of request IDs and a way to remove old entries.
  ScalarDB disables cross-partition scans by default, so removing them would need the same kind of
  auxiliary, time-bucketed design that
  [Keep one access token per user](keep-one-access-token-per-user.md) avoids.

## Alternatives

- **Deduplicate by request ID.** The client attaches an ID to each call, and the server stores the
  IDs and responses of processed requests and replays the stored response for a repetition. This
  would make a retried call return the same response as the first attempt, at the cost of the
  storage and cleanup described above.

## Consequences

- A retried create can report `*_ALREADY_EXISTS` even though the caller's own first attempt
  created the entity, and a retried delete can report that nothing was deleted.
- An RPC whose effect is not keyed by the request, such as one that appends a record with a
  server-generated ID or increments a counter, does not comply and needs a different design.
