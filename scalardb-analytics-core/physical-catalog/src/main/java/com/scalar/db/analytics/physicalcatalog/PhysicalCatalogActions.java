/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.CATALOG;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.NAMESPACE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.TABLE;

import com.scalar.db.analytics.auth.authz.Action;
import java.util.List;

/** The actions on physical catalog resources that the physical catalog use cases authorize. */
public final class PhysicalCatalogActions {
  /** Reading a catalog, including listing catalogs. */
  public static final Action GET_CATALOG = new Action("GetCatalog", CATALOG.resourceType());

  /** Deleting a catalog. */
  public static final Action DELETE_CATALOG = new Action("DeleteCatalog", CATALOG.resourceType());

  /** Registering a data source in a catalog. */
  public static final Action REGISTER_DATA_SOURCE =
      new Action("RegisterDataSource", CATALOG.resourceType());

  /** Granting and revoking permissions on a catalog and the resources in it. */
  public static final Action MANAGE_PERMISSIONS =
      new Action("ManagePermissions", CATALOG.resourceType());

  /** Reading a data source, including listing data sources. */
  public static final Action GET_DATA_SOURCE =
      new Action("GetDataSource", DATA_SOURCE.resourceType());

  /** Deleting a data source. */
  public static final Action DELETE_DATA_SOURCE =
      new Action("DeleteDataSource", DATA_SOURCE.resourceType());

  /** Reading a namespace, including listing namespaces. */
  public static final Action GET_NAMESPACE = new Action("GetNamespace", NAMESPACE.resourceType());

  /** Reading a table, including listing tables. */
  public static final Action GET_TABLE = new Action("GetTable", TABLE.resourceType());

  /** All actions of the physical catalog. */
  public static final List<Action> ALL =
      List.of(
          GET_CATALOG,
          DELETE_CATALOG,
          REGISTER_DATA_SOURCE,
          MANAGE_PERMISSIONS,
          GET_DATA_SOURCE,
          DELETE_DATA_SOURCE,
          GET_NAMESPACE,
          GET_TABLE);

  private PhysicalCatalogActions() {}
}
