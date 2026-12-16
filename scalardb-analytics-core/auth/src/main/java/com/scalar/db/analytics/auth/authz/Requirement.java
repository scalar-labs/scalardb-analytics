/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.List;

/**
 * What a principal needs to perform an action on a resource, as a {@link RequirementResolver}
 * resolves it. A requirement is a tree whose leaves are the grants on the resource being resolved
 * ({@link Granted}) and the requirements of actions on other resources ({@link Can}), combined with
 * {@link AnyOf} and {@link AllOf}.
 *
 * <p>Requirements are evaluated in order: {@link AnyOf} stops at its first satisfied option, and
 * {@link AllOf} at its first unsatisfied part.
 */
public sealed interface Requirement
    permits Requirement.Granted, Requirement.Can, Requirement.AnyOf, Requirement.AllOf {

  /**
   * Satisfied when one of the satisfying permissions of the action being resolved is granted on the
   * resource being resolved, to the principal directly or through one of its roles. Which grants
   * count is decided by the evaluator that handles the resource: the access control entries, or an
   * external system such as ScalarDB Cluster privileges.
   */
  record Granted() implements Requirement {}

  /**
   * Satisfied when the principal may perform {@code action} on {@code resource}, as the resolver of
   * that resource's type decides.
   *
   * @param resource the resource the action is performed on
   * @param action the action, of the resource's type
   */
  record Can(ResourceRef resource, Action action) implements Requirement {
    public Can {
      if (!action.resourceType().equals(resource.resourceType())) {
        throw new IllegalArgumentException(
            "Action "
                + action.name()
                + " of resource type "
                + action.resourceType().name()
                + " does not apply to a resource of type "
                + resource.resourceType().name());
      }
    }
  }

  /**
   * Satisfied when any of the options is satisfied. With no options it is never satisfied.
   *
   * @param options the alternatives, evaluated in order
   */
  record AnyOf(List<Requirement> options) implements Requirement {
    public AnyOf {
      options = List.copyOf(options);
    }
  }

  /**
   * Satisfied when all of the parts are satisfied.
   *
   * @param parts the parts, evaluated in order; at least one
   */
  record AllOf(List<Requirement> parts) implements Requirement {
    public AllOf {
      if (parts.isEmpty()) {
        throw new IllegalArgumentException("AllOf needs at least one part");
      }
      parts = List.copyOf(parts);
    }
  }

  /** Returns the requirement that the action is allowed by a grant on the resource itself. */
  static Requirement granted() {
    return new Granted();
  }

  /** Returns the requirement that the principal may perform {@code action} on {@code resource}. */
  static Requirement can(ResourceRef resource, Action action) {
    return new Can(resource, action);
  }

  /** Returns the requirement that any of the options is satisfied. */
  static Requirement anyOf(Requirement... options) {
    return new AnyOf(List.of(options));
  }

  /** Returns the requirement that all of the parts are satisfied. */
  static Requirement allOf(Requirement... parts) {
    return new AllOf(List.of(parts));
  }

  /**
   * Returns the common requirement of a resource that inherits from another one: a grant on the
   * resource itself, or the requirement of {@code action} on {@code resource}, such as reading the
   * parent of the resource.
   */
  static Requirement grantedOrCan(ResourceRef resource, Action action) {
    return anyOf(granted(), can(resource, action));
  }
}
