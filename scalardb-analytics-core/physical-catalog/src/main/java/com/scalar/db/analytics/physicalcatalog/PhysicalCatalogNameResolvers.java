/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.api.model.Table;
import com.scalar.db.analytics.auth.authz.ResourcePath;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The name resolvers of the physical catalog. The path of a resource runs from its catalog down to
 * the resource; each level is looked up once for all the resources asked for, so resources that
 * share a parent resolve it once. A resource whose parent is missing is left out, as one that does
 * not exist.
 *
 * @param <T> the type of the transaction context
 */
final class PhysicalCatalogNameResolvers<T extends RepositoryTransactionContext> {
  private final CatalogRepository<T> catalogRepository;
  private final DataSourceRepository<T> dataSourceRepository;
  private final NamespaceRepository<T> namespaceRepository;
  private final TableRepository<T> tableRepository;
  private final RepositoryTransactionManager<T> txManager;

  PhysicalCatalogNameResolvers(
      CatalogRepository<T> catalogRepository,
      DataSourceRepository<T> dataSourceRepository,
      NamespaceRepository<T> namespaceRepository,
      TableRepository<T> tableRepository,
      RepositoryTransactionManager<T> txManager) {
    this.catalogRepository = catalogRepository;
    this.dataSourceRepository = dataSourceRepository;
    this.namespaceRepository = namespaceRepository;
    this.tableRepository = tableRepository;
    this.txManager = txManager;
  }

  Map<UUID, ResourcePath> catalogs(Set<UUID> ids) {
    Map<UUID, ResourcePath> result = new HashMap<>();
    for (Catalog catalog :
        txManager.withTransaction(ctx -> catalogRepository.findByIds(ctx, ids))) {
      result.put(
          catalog.getId(),
          new ResourcePath(List.of(part(PhysicalCatalogResourceType.CATALOG, catalog.getName()))));
    }
    return result;
  }

  Map<UUID, ResourcePath> dataSources(Set<UUID> ids) {
    List<DataSource> dataSources =
        txManager.withTransaction(ctx -> dataSourceRepository.findByIds(ctx, ids));
    Set<UUID> catalogIds = new HashSet<>();
    dataSources.forEach(ds -> catalogIds.add(ds.getCatalogId()));
    Map<UUID, ResourcePath> catalogs = catalogs(catalogIds);
    Map<UUID, ResourcePath> result = new HashMap<>();
    for (DataSource dataSource : dataSources) {
      ResourcePath parent = catalogs.get(dataSource.getCatalogId());
      if (parent != null) {
        result.put(
            dataSource.getId(),
            extend(parent, part(PhysicalCatalogResourceType.DATA_SOURCE, dataSource.getName())));
      }
    }
    return result;
  }

  Map<UUID, ResourcePath> namespaces(Set<UUID> ids) {
    List<Namespace> namespaces =
        txManager.withTransaction(ctx -> namespaceRepository.findByIds(ctx, ids));
    Set<UUID> dataSourceIds = new HashSet<>();
    namespaces.forEach(ns -> dataSourceIds.add(ns.getDataSourceId()));
    Map<UUID, ResourcePath> dataSources = dataSources(dataSourceIds);
    Map<UUID, ResourcePath> result = new HashMap<>();
    for (Namespace namespace : namespaces) {
      ResourcePath parent = dataSources.get(namespace.getDataSourceId());
      if (parent != null) {
        result.put(
            namespace.getId(),
            extend(
                parent,
                new ResourcePath.Part(
                    PhysicalCatalogResourceType.NAMESPACE.resourceType(), namespace.getNames())));
      }
    }
    return result;
  }

  Map<UUID, ResourcePath> tables(Set<UUID> ids) {
    List<Table> tables = txManager.withTransaction(ctx -> tableRepository.findByIds(ctx, ids));
    Set<UUID> namespaceIds = new HashSet<>();
    tables.forEach(table -> namespaceIds.add(table.getInfo().getNamespaceId()));
    Map<UUID, ResourcePath> namespaces = namespaces(namespaceIds);
    Map<UUID, ResourcePath> result = new HashMap<>();
    for (Table table : tables) {
      ResourcePath parent = namespaces.get(table.getInfo().getNamespaceId());
      if (parent != null) {
        result.put(
            table.getInfo().getId(),
            extend(parent, part(PhysicalCatalogResourceType.TABLE, table.getInfo().getName())));
      }
    }
    return result;
  }

  private static ResourcePath.Part part(PhysicalCatalogResourceType type, String name) {
    return new ResourcePath.Part(type.resourceType(), List.of(name));
  }

  private static ResourcePath extend(ResourcePath parent, ResourcePath.Part part) {
    List<ResourcePath.Part> parts = new ArrayList<>(parent.parts());
    parts.add(part);
    return new ResourcePath(parts);
  }
}
