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
 * <p>Each permission has an explicit UUID, which access control entries refer to. Its qualified
 * name is {@code physical_catalog:} followed by the constant's name, such as {@code
 * physical_catalog:TABLE_READ}.
 */
public enum PhysicalCatalogPermission {
  CATALOG_READ(
      "874156db-0664-47c6-83b0-033e3ec3d42c", PhysicalCatalogResourceType.CATALOG, GET_CATALOG),
  CATALOG_WRITE(
      "12b63896-df44-421a-9ff2-3270c906285c",
      PhysicalCatalogResourceType.CATALOG,
      REGISTER_DATA_SOURCE),
  CATALOG_ADMIN(
      "f797f994-184b-45d4-b551-d62704384872",
      PhysicalCatalogResourceType.CATALOG,
      GET_CATALOG,
      DELETE_CATALOG,
      REGISTER_DATA_SOURCE,
      MANAGE_PERMISSIONS),
  DATA_SOURCE_READ(
      "9b979df5-2424-483f-9500-8451878564fd",
      PhysicalCatalogResourceType.DATA_SOURCE,
      GET_DATA_SOURCE),
  DATA_SOURCE_ADMIN(
      "c945a3bd-3701-48ee-b07d-83aed6917e34",
      PhysicalCatalogResourceType.DATA_SOURCE,
      GET_DATA_SOURCE,
      DELETE_DATA_SOURCE),
  NAMESPACE_READ(
      "c6636515-9ece-449a-9729-0a4c6e3dfa04", PhysicalCatalogResourceType.NAMESPACE, GET_NAMESPACE),
  TABLE_READ("1a2f72b2-4cb0-43eb-aa6e-975e7232bf29", PhysicalCatalogResourceType.TABLE, GET_TABLE);

  private final Permission permission;

  PhysicalCatalogPermission(
      String id, PhysicalCatalogResourceType resourceType, Action... actions) {
    this.permission =
        new Permission(UUID.fromString(id), name(), resourceType.resourceType(), Set.of(actions));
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
