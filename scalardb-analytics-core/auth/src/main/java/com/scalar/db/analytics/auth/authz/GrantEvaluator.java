/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.Set;
import java.util.UUID;

/**
 * Decides {@link Requirement.Granted} for resources whose grants are kept outside the access
 * control entries, such as the namespaces and tables whose privileges ScalarDB Cluster manages. The
 * access control entries decide the resources that no evaluator handles.
 *
 * <p>Evaluators are passed to the authorization service in order; the first that handles a resource
 * decides its grants.
 */
public interface GrantEvaluator {
  /**
   * Returns those of {@code resources} whose grants this evaluator decides, for every action on
   * them. Authorization calls this for all the resources it has resolved, including those that
   * evaluation never reaches, so it must only look up local metadata and never call the external
   * system.
   *
   * @param resources the resources to check
   * @return the subset of {@code resources} that this evaluator handles
   */
  Set<ResourceRef> handledAmong(Set<ResourceRef> resources);

  /**
   * Returns whether {@code action} is granted to the user on a resource this evaluator handles.
   * Called only when evaluation reaches the grant, so this is where the external system is called.
   * The evaluator must decide every registered action of the resource types it handles.
   *
   * @param userId the user to check
   * @param resource a resource that {@link #handledAmong} returned
   * @param action the action being resolved on the resource
   * @return whether the action is granted
   */
  boolean isGranted(UUID userId, ResourceRef resource, Action action);
}
