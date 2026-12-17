/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Looks up the names of resources of one type, for showing the resources that permissions are
 * granted on. The owner of a resource type writes it and registers it with the type.
 */
@FunctionalInterface
public interface ResourceNameResolver {
  /**
   * Returns the path of each of {@code resourceIds} that exists.
   *
   * @param resourceIds IDs of resources of the resolver's type
   * @return the path of each resource that exists; a resource that does not exist is left out
   */
  Map<UUID, ResourcePath> resolveNames(Set<UUID> resourceIds);
}
