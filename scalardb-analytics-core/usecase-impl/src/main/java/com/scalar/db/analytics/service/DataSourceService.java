/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.service;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.DataSourceNamespace;
import com.scalar.db.analytics.api.model.DataSourceNamespaceTable;
import com.scalar.db.analytics.api.model.RegisterDataSourceResult;
import com.scalar.db.analytics.api.request.RegisterDataSourceRequest;
import com.scalar.db.analytics.lib.functional.Throwables;
import com.scalar.db.analytics.repository.CatalogRepository;
import com.scalar.db.analytics.repository.DataSourceNamespaceQueryService;
import com.scalar.db.analytics.repository.DataSourceNamespaceTableQueryService;
import com.scalar.db.analytics.repository.DataSourceRepository;
import com.scalar.db.analytics.repository.NamespaceRepository;
import com.scalar.db.analytics.repository.TableRepository;
import com.scalar.db.analytics.repository.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.schema.ResolvedSchema;
import com.scalar.db.analytics.schema.SchemaMetadataValidator;
import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.schema.SchemaResolverException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DataSourceService<T extends RepositoryTransactionContext> {
  private final CatalogRepository<T> catalogRepository;
  private final DataSourceRepository<T> dataSourceRepository;
  private final NamespaceRepository<T> nameSpaceRepository;
  private final TableRepository<T> tableRepository;
  private final DataSourceNamespaceQueryService<T> namespaceQueryService;
  private final DataSourceNamespaceTableQueryService<T> tableQueryService;
  private final AccessControlEntryRepository<T> aceRepository;
  private final SchemaResolver schemaResolver;

  @SuppressFBWarnings("EI_EXPOSE_REP2")
  public DataSourceService(
      CatalogRepository<T> catalogRepository,
      DataSourceRepository<T> dataSourceRepository,
      NamespaceRepository<T> nameSpaceRepository,
      TableRepository<T> tableRepository,
      DataSourceNamespaceQueryService<T> namespaceQueryService,
      DataSourceNamespaceTableQueryService<T> tableQueryService,
      AccessControlEntryRepository<T> aceRepository,
      SchemaResolver schemaResolver) {
    this.catalogRepository = catalogRepository;
    this.dataSourceRepository = dataSourceRepository;
    this.nameSpaceRepository = nameSpaceRepository;
    this.tableRepository = tableRepository;
    this.namespaceQueryService = namespaceQueryService;
    this.tableQueryService = tableQueryService;
    this.aceRepository = aceRepository;
    this.schemaResolver = schemaResolver;
  }

  /**
   * Registers a data source with the schema that the {@link SchemaResolver} resolves for it.
   *
   * @throws AnalyticsException if the catalog does not exist, or the schema cannot be resolved or
   *     is invalid
   */
  public RegisterDataSourceResult registerDataSource(T ctx, RegisterDataSourceRequest request) {
    Catalog catalog =
        catalogRepository
            .findByName(ctx, request.getCatalogName())
            .orElseThrow(
                () ->
                    new AnalyticsException(
                        AnalyticsErrorCode.CATALOG_NOT_FOUND,
                        Map.of("catalog_name", request.getCatalogName())));

    DataSource dataSource =
        DataSource.create(catalog.getId(), request.getName(), request.getProvider());

    ResolvedSchema resolvedSchema;
    try {
      resolvedSchema =
          schemaResolver.resolve(dataSource.getId(), request.getProvider(), request.getSchema());
      // Every schema, whoever resolves it, is checked before anything is persisted.
      SchemaMetadataValidator.validate(resolvedSchema);
    } catch (SchemaResolverException e) {
      throw DataSourceRegistrationErrors.from(request, e);
    }

    dataSourceRepository.create(ctx, dataSource);
    resolvedSchema
        .getNamespaces()
        .forEach(Throwables.sneakyThrowableConsumer(ns -> nameSpaceRepository.create(ctx, ns)));
    resolvedSchema
        .getTables()
        .forEach(Throwables.sneakyThrowableConsumer(t -> tableRepository.create(ctx, t)));

    return new RegisterDataSourceResult(dataSource, resolvedSchema.getSkippedColumns());
  }

  public void deleteDataSourceCascade(T ctx, UUID dataSourceId) {
    // Explicitly delete all child entities in the correct order

    // 1. Get all namespaces for this data source
    List<DataSourceNamespace> namespaces =
        namespaceQueryService.listByDataSourceId(ctx, dataSourceId);

    // 2. For each namespace, delete all tables
    for (DataSourceNamespace namespace : namespaces) {
      List<DataSourceNamespaceTable> tables =
          tableQueryService.listByNamespaceId(ctx, namespace.getNamespace().getId());

      // 3. Delete each table's ACEs and then the table itself
      for (DataSourceNamespaceTable table : tables) {
        UUID tableId = table.getTable().getInfo().getId();
        aceRepository.deleteByResourceId(ctx, tableId);
        tableRepository.deleteById(ctx, tableId);
      }

      // 4. Delete the namespace's ACEs and then the namespace
      UUID namespaceId = namespace.getNamespace().getId();
      aceRepository.deleteByResourceId(ctx, namespaceId);
      nameSpaceRepository.deleteById(ctx, namespaceId);
    }

    // 5. Delete the data source's ACEs and then the data source itself
    aceRepository.deleteByResourceId(ctx, dataSourceId);
    dataSourceRepository.deleteById(ctx, dataSourceId);
  }
}
