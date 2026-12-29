/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.DELETE_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.REGISTER_DATA_SOURCE;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.DataSourceNamespace;
import com.scalar.db.analytics.api.model.RegisterDataSourceResult;
import com.scalar.db.analytics.api.request.RegisterDataSourceRequest;
import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import com.scalar.db.analytics.schema.SchemaResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class DataSourceUseCaseImpl<T extends RepositoryTransactionContext>
    implements DataSourceUseCase {
  private final CatalogRepository<T> catalogRepository;
  private final DataSourceRepository<T> dataSourceRepository;
  private final DataSourceQueryService<T> dataSourceQueryService;
  private final DataSourceNamespaceQueryService<T> dataSourceNamespaceQueryService;
  private final RepositoryTransactionManager<T> txManager;
  private final DataSourceService<T> dataSourceService;
  private final AccessControlEntryRepository<T> aceRepository;
  private final AuthorizationService authorizationService;

  @SuppressFBWarnings("EI_EXPOSE_REP2")
  public DataSourceUseCaseImpl(
      CatalogRepository<T> catalogRepository,
      DataSourceRepository<T> dataSourceRepository,
      NamespaceRepository<T> namespaceRepository,
      TableRepository<T> tableRepository,
      DataSourceQueryService<T> dataSourceQueryService,
      RepositoryTransactionManager<T> txManager,
      DataSourceNamespaceQueryService<T> dataSourceNamespaceQueryService,
      DataSourceNamespaceTableQueryService<T> dataSourceNamespaceTableQueryService,
      AccessControlEntryRepository<T> aceRepository,
      AuthorizationService authorizationService,
      SchemaResolver schemaResolver) {
    this.catalogRepository = catalogRepository;
    this.dataSourceRepository = dataSourceRepository;
    this.dataSourceQueryService = dataSourceQueryService;
    this.dataSourceNamespaceQueryService = dataSourceNamespaceQueryService;
    this.txManager = txManager;
    this.aceRepository = aceRepository;
    this.authorizationService = authorizationService;

    this.dataSourceService =
        new DataSourceService<>(
            catalogRepository,
            dataSourceRepository,
            namespaceRepository,
            tableRepository,
            dataSourceNamespaceQueryService,
            dataSourceNamespaceTableQueryService,
            aceRepository,
            schemaResolver);
  }

  @Override
  public Optional<DataSource> findDataSource(
      UUID userId, String catalogName, String dataSourceName) {
    Optional<DataSource> dataSource =
        dataSourceQueryService.findByName(txManager.single(), catalogName, dataSourceName);
    if (dataSource.isEmpty()) {
      return Optional.empty();
    }
    if (!authorizationService.authorize(userId, GET_DATA_SOURCE, dataSourceRef(dataSource.get()))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED,
          Map.of(
              "user_id", userId.toString(),
              "catalog_name", catalogName,
              "data_source_name", dataSourceName));
    }
    return dataSource;
  }

  @Override
  public Optional<DataSource> describeDataSourceById(UUID userId, UUID dataSourceId) {
    Optional<DataSource> dataSource =
        dataSourceRepository.findById(txManager.single(), dataSourceId);
    if (dataSource.isEmpty()) {
      return Optional.empty();
    }
    if (!authorizationService.authorize(userId, GET_DATA_SOURCE, dataSourceRef(dataSource.get()))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED,
          Map.of("user_id", userId.toString(), "data_source_name", dataSourceId.toString()));
    }
    return dataSource;
  }

  @Override
  public List<DataSource> listDataSources(UUID userId, String catalogName) {
    List<DataSource> dataSources =
        dataSourceQueryService.listByCatalogName(txManager.single(), catalogName);
    return authorizationService.filterAuthorized(
        userId, GET_DATA_SOURCE, dataSources, DataSourceUseCaseImpl::dataSourceRef);
  }

  @Override
  public RegisterDataSourceResult register(UUID userId, RegisterDataSourceRequest request) {
    return txManager.withTransaction(
        (ctx) -> {
          Optional<Catalog> catalog = catalogRepository.findByName(ctx, request.getCatalogName());
          if (catalog.isEmpty()) {
            throw new AnalyticsException(
                AnalyticsErrorCode.CATALOG_NOT_FOUND,
                Map.of("catalog_name", request.getCatalogName()));
          }
          if (!authorizationService.authorize(
              userId,
              REGISTER_DATA_SOURCE,
              PhysicalCatalogResourceType.CATALOG.ref(catalog.get().getId()))) {
            throw new AnalyticsException(
                AnalyticsErrorCode.ACCESS_DENIED,
                Map.of(
                    "user_id", userId.toString(),
                    "catalog_name", request.getCatalogName()));
          }
          return this.dataSourceService.registerDataSource(ctx, request);
        });
  }

  @Override
  public boolean deleteDataSource(
      UUID userId, String catalogName, String dataSourceName, boolean cascade) {
    return txManager.withTransaction(
        (ctx) -> {
          Optional<DataSource> dataSource =
              dataSourceQueryService.findByName(ctx, catalogName, dataSourceName);
          if (dataSource.isEmpty()) {
            return false;
          }
          if (!authorizationService.authorize(
              userId, DELETE_DATA_SOURCE, dataSourceRef(dataSource.get()))) {
            throw new AnalyticsException(
                AnalyticsErrorCode.ACCESS_DENIED,
                Map.of(
                    "user_id", userId.toString(),
                    "catalog_name", catalogName,
                    "data_source_name", dataSourceName));
          }
          deleteImpl(ctx, dataSource.get(), cascade);
          return true;
        });
  }

  @Override
  public boolean deleteDataSourceById(UUID userId, UUID dataSourceId, boolean cascade) {
    return txManager.withTransaction(
        (ctx) -> {
          Optional<DataSource> dataSource = dataSourceRepository.findById(ctx, dataSourceId);
          if (dataSource.isEmpty()) {
            return false;
          }
          if (!authorizationService.authorize(
              userId, DELETE_DATA_SOURCE, dataSourceRef(dataSource.get()))) {
            throw new AnalyticsException(
                AnalyticsErrorCode.ACCESS_DENIED,
                Map.of("user_id", userId.toString(), "data_source_name", dataSourceId.toString()));
          }
          deleteImpl(ctx, dataSource.get(), cascade);
          return true;
        });
  }

  private void deleteImpl(T ctx, DataSource dataSource, boolean cascade) {

    if (!cascade) {
      List<DataSourceNamespace> namespaces =
          dataSourceNamespaceQueryService.listByDataSourceId(ctx, dataSource.getId());
      if (!namespaces.isEmpty()) {
        throw new AnalyticsException(
            AnalyticsErrorCode.DATA_SOURCE_NOT_EMPTY,
            Map.of("data_source_name", dataSource.getName()));
      }
      aceRepository.deleteByResourceId(ctx, dataSource.getId());
      dataSourceRepository.deleteById(ctx, dataSource.getId());
    } else {
      dataSourceService.deleteDataSourceCascade(ctx, dataSource.getId());
    }
  }

  private static ResourceRef dataSourceRef(DataSource dataSource) {
    return PhysicalCatalogResourceType.DATA_SOURCE.ref(dataSource.getId());
  }
}
