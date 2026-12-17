/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.repository.impl.spring.repository.authz;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.auth.authz.Permission;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Resolves between permissions and the IDs that access control entries store, through the
 * permissions registered in the {@link AuthorizationRegistry}.
 */
@Component
public class PermissionIdResolver {
  private final AuthorizationRegistry registry;

  public PermissionIdResolver(AuthorizationRegistry registry) {
    this.registry = registry;
  }

  /** Returns the ID of a permission. */
  public UUID resolveId(Permission permission) {
    return permission.id();
  }

  /**
   * Returns the registered permission with the given ID.
   *
   * @throws AnalyticsException with {@code DATA_INCONSISTENCY} if no permission has the ID, as for
   *     an access control entry stored before the permission IDs changed
   */
  public Permission resolvePermission(UUID permissionId) {
    return registry
        .findPermission(permissionId)
        .orElseThrow(
            () ->
                new AnalyticsException(
                    AnalyticsErrorCode.DATA_INCONSISTENCY,
                    Map.of("field_name", "permission_id", "entity_name", permissionId.toString())));
  }
}
