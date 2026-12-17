/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Domain service for authorization checks on resource operations. */
public interface AuthorizationService {
  /**
   * Checks if the user has the SUPERADMIN role. Used for operations that have no resource to
   * authorize against and are restricted to SUPERADMIN (e.g., CreateCatalog, RegisterUser).
   *
   * @param userId the user ID to check
   * @return true if authorized, false otherwise
   */
  boolean authorizeSuperAdmin(UUID userId);

  /**
   * Checks if the user may perform the action on the resource, as the requirement resolver of the
   * resource's type decides. SUPERADMIN users may perform every action.
   *
   * @param userId the user ID to check
   * @param action the action, of the resource's type
   * @param resource the resource the action is performed on
   * @return true if authorized, false otherwise
   */
  boolean authorize(UUID userId, Action action, ResourceRef resource);

  /**
   * Checks if authorization for the resource is delegated to an external privilege system, in which
   * case Analytics ACL entries on the resource are not evaluated.
   *
   * @param resource the resource to check
   * @return true if the resource is under ACL delegation, false otherwise
   */
  boolean isAclDelegated(ResourceRef resource);

  /**
   * Filters items, returning only those on whose resource the user may perform the action.
   *
   * <p>The requirements of all items are resolved together, and the user's access control entries
   * are read once. SUPERADMIN users get all items returned unfiltered.
   *
   * @param <R> the type of items to filter
   * @param userId the user ID to check authorization for
   * @param action the action, of the type of the items' resources
   * @param items the items to filter
   * @param resourceMapper a function that returns the resource of each item
   * @return the filtered list of authorized items
   */
  <R> List<R> filterAuthorized(
      UUID userId, Action action, List<R> items, Function<R, ResourceRef> resourceMapper);
}
