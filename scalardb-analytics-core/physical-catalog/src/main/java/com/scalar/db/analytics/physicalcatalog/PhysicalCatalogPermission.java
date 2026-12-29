/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.DELETE_CATALOG;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.DELETE_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_CATALOG;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_NAMESPACE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_TABLE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.MANAGE_PERMISSIONS;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.REGISTER_DATA_SOURCE;
import static java.nio.charset.StandardCharsets.UTF_8;

import com.scalar.db.analytics.auth.authz.Action;
import com.scalar.db.analytics.auth.authz.Permission;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The permissions on physical catalog resources, with the actions each allows on the resource it is
 * granted on. A permission on a resource also allows actions on the resources below it, through the
 * requirements that {@link PhysicalCatalogRequirementResolvers} resolves.
 *
 * <p>Each permission has a stable, deterministic UUID derived from its name, which access control
 * entries refer to.
 */
public enum PhysicalCatalogPermission {
  CATALOG_READ(PhysicalCatalogResourceType.CATALOG, GET_CATALOG),
  CATALOG_WRITE(PhysicalCatalogResourceType.CATALOG, REGISTER_DATA_SOURCE),
  CATALOG_ADMIN(
      PhysicalCatalogResourceType.CATALOG,
      GET_CATALOG,
      DELETE_CATALOG,
      REGISTER_DATA_SOURCE,
      MANAGE_PERMISSIONS),
  DATA_SOURCE_READ(PhysicalCatalogResourceType.DATA_SOURCE, GET_DATA_SOURCE),
  DATA_SOURCE_ADMIN(PhysicalCatalogResourceType.DATA_SOURCE, GET_DATA_SOURCE, DELETE_DATA_SOURCE),
  NAMESPACE_READ(PhysicalCatalogResourceType.NAMESPACE, GET_NAMESPACE),
  TABLE_READ(PhysicalCatalogResourceType.TABLE, GET_TABLE);

  private final Permission permission;

  PhysicalCatalogPermission(PhysicalCatalogResourceType resourceType, Action... actions) {
    UUID id = UUID.nameUUIDFromBytes(("permission:" + name()).getBytes(UTF_8));
    this.permission = new Permission(id, name(), resourceType.resourceType(), Set.of(actions));
  }

  /** Returns the registered permission. */
  public Permission permission() {
    return permission;
  }

  /** Returns the physical catalog permission of {@code permission}, if it is one. */
  public static Optional<PhysicalCatalogPermission> of(Permission permission) {
    return Arrays.stream(values()).filter(p -> p.permission.equals(permission)).findFirst();
  }
}
