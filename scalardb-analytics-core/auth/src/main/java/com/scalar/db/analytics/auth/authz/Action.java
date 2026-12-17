/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

/**
 * An operation that a principal performs on a resource of one type, such as reading a table.
 * Callers ask whether a principal may perform an action; the {@link RequirementResolver} of the
 * resource type decides what that requires. An action is identified by its qualified name, such as
 * {@code physical_catalog:GetTable}.
 *
 * @param name the name of the action within the category of its resource type
 * @param resourceType the type of the resources the action applies to
 */
public record Action(String name, ResourceType resourceType) {
  public Action {
    LocalNames.check("action", name);
  }

  /** Returns the name qualified by the category, such as {@code physical_catalog:GetTable}. */
  public String qualifiedName() {
    return resourceType.category().qualify(name);
  }

  /**
   * Throws if this action does not apply to the resource, because the resource is of another type.
   *
   * @param resource the resource the action is asked for
   * @throws IllegalArgumentException if the resource is not of this action's resource type
   */
  public void requireAppliesTo(ResourceRef resource) {
    if (!resourceType.equals(resource.resourceType())) {
      throw new IllegalArgumentException(
          "Action "
              + qualifiedName()
              + " does not apply to a resource of type "
              + resource.resourceType().qualifiedName());
    }
  }
}
