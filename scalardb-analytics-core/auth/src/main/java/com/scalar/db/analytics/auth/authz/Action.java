/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

/**
 * An operation that a principal performs on a resource of one type, such as reading a table.
 * Callers ask whether a principal may perform an action; the {@link RequirementResolver} of the
 * resource type decides what that requires.
 *
 * @param name the name of the action, unique among the actions of its resource type
 * @param resourceType the type of the resources the action applies to
 */
public record Action(String name, ResourceType resourceType) {
  public Action {
    if (name.isBlank()) {
      throw new IllegalArgumentException("An action name must not be blank");
    }
  }
}
