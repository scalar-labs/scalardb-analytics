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

import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.auth.authz.Action;
import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.auth.authz.Requirement;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * The requirement resolvers of the physical catalog. They follow the resource hierarchy: an action
 * on a resource is allowed by a grant on the resource itself, or by the matching action on its
 * parent (a table by reading its namespace, a namespace by reading its data source, and a data
 * source by reading or deleting its catalog).
 *
 * <p>A resolver looks up the resources it resolves with one lookup per type, so an action on a
 * resource that does not exist is denied.
 *
 * @param <T> the type of the transaction context
 */
public final class PhysicalCatalogRequirementResolvers<T extends RepositoryTransactionContext> {
  private final CatalogRepository<T> catalogRepository;
  private final DataSourceRepository<T> dataSourceRepository;
  private final NamespaceRepository<T> namespaceRepository;
  private final TableRepository<T> tableRepository;
  private final RepositoryTransactionManager<T> txManager;
  private final PhysicalCatalogNameResolvers<T> names;

  public PhysicalCatalogRequirementResolvers(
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
    this.names =
        new PhysicalCatalogNameResolvers<>(
            catalogRepository,
            dataSourceRepository,
            namespaceRepository,
            tableRepository,
            txManager);
  }

  /**
   * Returns a registry of the physical catalog alone, as a catalog server without other resource
   * categories assembles it.
   *
   * @param <T> the type of the transaction context
   */
  public static <T extends RepositoryTransactionContext> AuthorizationRegistry registry(
      CatalogRepository<T> catalogRepository,
      DataSourceRepository<T> dataSourceRepository,
      NamespaceRepository<T> namespaceRepository,
      TableRepository<T> tableRepository,
      RepositoryTransactionManager<T> txManager) {
    return new PhysicalCatalogRequirementResolvers<>(
            catalogRepository,
            dataSourceRepository,
            namespaceRepository,
            tableRepository,
            txManager)
        .registerTo(AuthorizationRegistry.builder())
        .build();
  }

  /**
   * Registers the {@code physical_catalog} category, its resource types with their requirement and
   * name resolvers, and its actions and permissions.
   */
  public AuthorizationRegistry.Builder registerTo(AuthorizationRegistry.Builder builder) {
    builder
        .category(PhysicalCatalogResourceType.category())
        .resourceType(
            PhysicalCatalogResourceType.CATALOG.resourceType(),
            this::resolveCatalogs,
            names::catalogs)
        .resourceType(
            PhysicalCatalogResourceType.DATA_SOURCE.resourceType(),
            this::resolveDataSources,
            names::dataSources)
        .resourceType(
            PhysicalCatalogResourceType.NAMESPACE.resourceType(),
            this::resolveNamespaces,
            names::namespaces)
        .resourceType(
            PhysicalCatalogResourceType.TABLE.resourceType(), this::resolveTables, names::tables);
    PhysicalCatalogActions.ALL.forEach(builder::action);
    for (PhysicalCatalogPermission permission : PhysicalCatalogPermission.values()) {
      builder.permission(permission.permission());
    }
    return builder;
  }

  private Map<ResourceRef, Requirement> resolveCatalogs(Set<ResourceRef> resources, Action action) {
    if (!action.equals(GET_CATALOG)
        && !action.equals(DELETE_CATALOG)
        && !action.equals(REGISTER_DATA_SOURCE)
        && !action.equals(MANAGE_PERMISSIONS)) {
      throw unsupported(action);
    }
    return resolve(
        resources, catalogRepository::findByIds, Catalog::getId, catalog -> Requirement.granted());
  }

  private Map<ResourceRef, Requirement> resolveDataSources(
      Set<ResourceRef> resources, Action action) {
    Action catalogAction;
    if (action.equals(GET_DATA_SOURCE)) {
      catalogAction = GET_CATALOG;
    } else if (action.equals(DELETE_DATA_SOURCE)) {
      catalogAction = DELETE_CATALOG;
    } else {
      throw unsupported(action);
    }
    return resolve(
        resources,
        dataSourceRepository::findByIds,
        DataSource::getId,
        dataSource ->
            Requirement.grantedOrCan(
                PhysicalCatalogResourceType.CATALOG.ref(dataSource.getCatalogId()), catalogAction));
  }

  private Map<ResourceRef, Requirement> resolveNamespaces(
      Set<ResourceRef> resources, Action action) {
    if (!action.equals(GET_NAMESPACE)) {
      throw unsupported(action);
    }
    return resolve(
        resources,
        namespaceRepository::findByIds,
        Namespace::getId,
        namespace ->
            Requirement.grantedOrCan(
                PhysicalCatalogResourceType.DATA_SOURCE.ref(namespace.getDataSourceId()),
                GET_DATA_SOURCE));
  }

  private Map<ResourceRef, Requirement> resolveTables(Set<ResourceRef> resources, Action action) {
    if (!action.equals(GET_TABLE)) {
      throw unsupported(action);
    }
    return resolve(
        resources,
        tableRepository::findByIds,
        table -> table.getInfo().getId(),
        table ->
            Requirement.grantedOrCan(
                PhysicalCatalogResourceType.NAMESPACE.ref(table.getInfo().getNamespaceId()),
                GET_NAMESPACE));
  }

  private <E> Map<ResourceRef, Requirement> resolve(
      Set<ResourceRef> resources,
      BiFunction<T, Set<UUID>, List<E>> finder,
      Function<E, UUID> idOf,
      Function<E, Requirement> requirement) {
    Set<UUID> ids = new HashSet<>();
    for (ResourceRef resource : resources) {
      ids.add(resource.resourceId());
    }
    Map<UUID, E> found = new HashMap<>();
    for (E entity : txManager.withTransaction(ctx -> finder.apply(ctx, ids))) {
      found.put(idOf.apply(entity), entity);
    }
    Map<ResourceRef, Requirement> result = new HashMap<>();
    for (ResourceRef resource : resources) {
      E entity = found.get(resource.resourceId());
      if (entity != null) {
        result.put(resource, requirement.apply(entity));
      }
    }
    return result;
  }

  private static IllegalArgumentException unsupported(Action action) {
    return new IllegalArgumentException("Unsupported action: " + action);
  }
}
