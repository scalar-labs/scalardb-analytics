/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.Map;
import java.util.Set;

/**
 * Resolves what an action on resources of one type requires. The owner of a resource type writes
 * its resolver and registers it in an {@link AuthorizationRegistry}.
 *
 * <p>A resolver takes the resources of one authorization check or list filter together, so that it
 * can look them up in one pass.
 */
@FunctionalInterface
public interface RequirementResolver {
  /**
   * Resolves the requirement of {@code action} on each of {@code resources}.
   *
   * @param resources resources of the resolver's type
   * @param action an action of the resolver's type
   * @return the requirement of each resource that exists. A resource that is left out does not
   *     exist, and the action on it is denied.
   */
  Map<ResourceRef, Requirement> resolve(Set<ResourceRef> resources, Action action);
}
