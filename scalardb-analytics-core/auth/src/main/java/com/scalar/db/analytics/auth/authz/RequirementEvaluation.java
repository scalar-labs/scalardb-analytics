/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Evaluates the requirements of actions on resources for one user, in two phases.
 *
 * <ol>
 *   <li>Expansion resolves the requirements of all checks level by level. The resolver of a type is
 *       called once per level and action with all the resources at that level, and a resource and
 *       action reached from several checks is resolved once. A {@link Requirement.Can} that leads
 *       back to a resource and action on its own path is rejected as a cycle.
 *   <li>Evaluation walks each check's requirement in order: {@link Requirement.AnyOf} stops at its
 *       first satisfied option and {@link Requirement.AllOf} at its first unsatisfied part. A grant
 *       evaluator is called only when evaluation reaches a {@link Requirement.Granted} it handles,
 *       and every result is reused within the evaluation.
 * </ol>
 *
 * <p>An instance serves one authorization check or list filter.
 */
final class RequirementEvaluation {
  /** An action on a resource of the action's type. */
  record Node(ResourceRef resource, Action action) {
    Node {
      action.requireAppliesTo(resource);
    }
  }

  private static final Requirement DENIED = new Requirement.AnyOf(List.of());

  private final AuthorizationRegistry registry;
  private final List<GrantEvaluator> grantEvaluators;
  private final UUID userId;
  private final Supplier<List<AccessControlEntry>> accessControlEntries;
  private final Map<Node, Requirement> requirements = new HashMap<>();
  private final Map<ResourceRef, GrantEvaluator> handlers = new HashMap<>();
  private final Map<Node, Boolean> results = new HashMap<>();
  private final Map<Node, Boolean> grants = new HashMap<>();
  private List<AccessControlEntry> loadedEntries = List.of();
  private boolean entriesLoaded;

  RequirementEvaluation(
      AuthorizationRegistry registry,
      List<GrantEvaluator> grantEvaluators,
      UUID userId,
      Supplier<List<AccessControlEntry>> accessControlEntries) {
    this.registry = registry;
    this.grantEvaluators = grantEvaluators;
    this.userId = userId;
    this.accessControlEntries = accessControlEntries;
  }

  /**
   * Resolves the requirements of the checks and the evaluators of their grants. This reads only
   * local metadata, so a caller can run it in one repository transaction.
   */
  void prepare(List<Node> checks) {
    expand(checks);
    detectCycles(checks);
    assignGrantEvaluators();
  }

  /**
   * Returns whether each of the checks is allowed, in the order of the checks. {@link #prepare}
   * must have been called with the same checks.
   */
  List<Boolean> evaluate(List<Node> checks) {
    List<Boolean> allowed = new ArrayList<>(checks.size());
    for (Node check : checks) {
      allowed.add(evaluate(check));
    }
    return allowed;
  }

  private void expand(List<Node> checks) {
    Set<Node> level = new LinkedHashSet<>(checks);
    while (!level.isEmpty()) {
      Map<Action, Set<ResourceRef>> byAction = new LinkedHashMap<>();
      for (Node node : level) {
        byAction.computeIfAbsent(node.action(), a -> new LinkedHashSet<>()).add(node.resource());
      }
      Set<Node> next = new LinkedHashSet<>();
      for (Map.Entry<Action, Set<ResourceRef>> entry : byAction.entrySet()) {
        Action action = entry.getKey();
        if (!registry.isRegistered(action)) {
          throw new IllegalArgumentException("Unregistered action: " + action);
        }
        Set<ResourceRef> resources = Set.copyOf(entry.getValue());
        Map<ResourceRef, Requirement> resolved =
            registry.resolver(action.resourceType()).resolve(resources, action);
        for (ResourceRef resource : entry.getValue()) {
          Requirement requirement = resolved.getOrDefault(resource, DENIED);
          requirements.put(new Node(resource, action), requirement);
          collectCans(requirement, next);
        }
      }
      next.removeAll(requirements.keySet());
      level = next;
    }
  }

  private static void collectCans(Requirement requirement, Set<Node> into) {
    switch (requirement) {
      case Requirement.Granted granted -> {}
      case Requirement.Can can -> into.add(new Node(can.resource(), can.action()));
      case Requirement.AnyOf anyOf -> anyOf.options().forEach(o -> collectCans(o, into));
      case Requirement.AllOf allOf -> allOf.parts().forEach(p -> collectCans(p, into));
    }
  }

  private void detectCycles(List<Node> checks) {
    Set<Node> done = new HashSet<>();
    for (Node check : checks) {
      visit(check, new LinkedHashSet<>(), done);
    }
  }

  private void visit(Node node, Set<Node> path, Set<Node> done) {
    if (done.contains(node)) {
      return;
    }
    if (!path.add(node)) {
      throw new IllegalStateException("Cyclic authorization requirements: " + path + " -> " + node);
    }
    Set<Node> children = new LinkedHashSet<>();
    collectCans(requirementOf(node), children);
    for (Node child : children) {
      visit(child, path, done);
    }
    path.remove(node);
    done.add(node);
  }

  private void assignGrantEvaluators() {
    if (grantEvaluators.isEmpty()) {
      return;
    }
    Set<ResourceRef> remaining =
        requirements.entrySet().stream()
            .filter(e -> containsGranted(e.getValue()))
            .map(e -> e.getKey().resource())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    for (GrantEvaluator evaluator : grantEvaluators) {
      if (remaining.isEmpty()) {
        return;
      }
      Set<ResourceRef> handled = new HashSet<>(evaluator.handledAmong(Set.copyOf(remaining)));
      handled.retainAll(remaining);
      for (ResourceRef resource : handled) {
        handlers.put(resource, evaluator);
      }
      remaining.removeAll(handled);
    }
  }

  private static boolean containsGranted(Requirement requirement) {
    return switch (requirement) {
      case Requirement.Granted granted -> true;
      case Requirement.Can can -> false;
      case Requirement.AnyOf anyOf ->
          anyOf.options().stream().anyMatch(RequirementEvaluation::containsGranted);
      case Requirement.AllOf allOf ->
          allOf.parts().stream().anyMatch(RequirementEvaluation::containsGranted);
    };
  }

  private Requirement requirementOf(Node node) {
    Requirement requirement = requirements.get(node);
    if (requirement == null) {
      throw new IllegalStateException("Unexpanded node: " + node);
    }
    return requirement;
  }

  private boolean evaluate(Node node) {
    Boolean cached = results.get(node);
    if (cached != null) {
      return cached;
    }
    boolean result = evaluate(node, requirementOf(node));
    results.put(node, result);
    return result;
  }

  private boolean evaluate(Node node, Requirement requirement) {
    return switch (requirement) {
      case Requirement.Granted granted -> isGranted(node);
      case Requirement.Can can -> evaluate(new Node(can.resource(), can.action()));
      case Requirement.AnyOf anyOf -> {
        for (Requirement option : anyOf.options()) {
          if (evaluate(node, option)) {
            yield true;
          }
        }
        yield false;
      }
      case Requirement.AllOf allOf -> {
        for (Requirement part : allOf.parts()) {
          if (!evaluate(node, part)) {
            yield false;
          }
        }
        yield true;
      }
    };
  }

  /**
   * Returns whether a satisfying permission of the node's action is granted on its resource. The
   * result is kept, because a requirement can name {@link Requirement.Granted} more than once.
   */
  private boolean isGranted(Node node) {
    Boolean cached = grants.get(node);
    if (cached != null) {
      return cached;
    }
    boolean granted = checkGrant(node);
    grants.put(node, granted);
    return granted;
  }

  private boolean checkGrant(Node node) {
    GrantEvaluator handler = handlers.get(node.resource());
    if (handler != null) {
      return handler.isGranted(userId, node.resource(), node.action());
    }
    Set<UUID> satisfying =
        registry.satisfyingPermissions(node.action()).stream()
            .map(Permission::id)
            .collect(Collectors.toSet());
    UUID resourceId = node.resource().resourceId();
    return entries().stream()
        .anyMatch(
            ace ->
                ace.resourceId().equals(resourceId) && satisfying.contains(ace.permission().id()));
  }

  private List<AccessControlEntry> entries() {
    if (!entriesLoaded) {
      loadedEntries = accessControlEntries.get();
      entriesLoaded = true;
    }
    return loadedEntries;
  }
}
