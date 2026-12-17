/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.Set;
import java.util.UUID;

/**
 * What an administrator grants on a resource: the permission allows a set of actions on that
 * resource. The permissions that allow an action are the action's satisfying permissions.
 *
 * <p>Whether a principal may perform an action can also depend on permissions granted on other
 * resources, such as the parents of the resource. The {@link RequirementResolver} of the resource
 * type expresses that; a permission lists only the actions it allows on the resource it is granted
 * on.
 *
 * <p>A permission is identified by an explicit UUID, which access control entries store, and by its
 * qualified name, such as {@code physical_catalog:TABLE_READ}.
 *
 * @param id the identifier of the permission, which access control entries refer to
 * @param name the name of the permission within the category of its resource type
 * @param resourceType the type of the resources the permission can be granted on
 * @param actions the actions the permission allows, all of {@code resourceType}
 */
public record Permission(UUID id, String name, ResourceType resourceType, Set<Action> actions) {
  public Permission {
    LocalNames.check("permission", name);
    actions = Set.copyOf(actions);
    for (Action action : actions) {
      if (!action.resourceType().equals(resourceType)) {
        throw new IllegalArgumentException(
            "Permission "
                + resourceType.category().qualify(name)
                + " of resource type "
                + resourceType.qualifiedName()
                + " cannot allow action "
                + action.qualifiedName());
      }
    }
  }

  /** Returns the name qualified by the category, such as {@code physical_catalog:TABLE_READ}. */
  public String qualifiedName() {
    return resourceType.category().qualify(name);
  }

  /** Returns whether this permission allows the action on the resource it is granted on. */
  public boolean allows(Action action) {
    return actions.contains(action);
  }
}
