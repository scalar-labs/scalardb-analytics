/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_TABLE;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.DataSourceNamespaceTable;
import com.scalar.db.analytics.api.model.DataSourceNamespaceTableDetail;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class TableUseCaseImpl<T extends RepositoryTransactionContext> implements TableUseCase {
  private final DataSourceNamespaceTableQueryService<T> tableQueryService;
  private final RepositoryTransactionManager<T> txManager;
  private final AuthorizationService authorizationService;

  public TableUseCaseImpl(
      DataSourceNamespaceTableQueryService<T> tableQueryService,
      RepositoryTransactionManager<T> txManager,
      AuthorizationService authorizationService) {
    this.tableQueryService = tableQueryService;
    this.txManager = txManager;
    this.authorizationService = authorizationService;
  }

  @Override
  public List<DataSourceNamespaceTable> listTables(UUID userId, String catalogName) {
    List<DataSourceNamespaceTable> tables =
        tableQueryService.listByCatalogName(txManager.single(), catalogName);
    return authorizationService.filterAuthorized(
        userId, GET_TABLE, tables, t -> tableRef(t.getTable().getInfo().getId()));
  }

  @Override
  public List<DataSourceNamespaceTable> listTablesByNamespace(
      UUID userId, String catalogName, String dataSourceName, List<String> namespaceNames) {
    List<DataSourceNamespaceTable> tables =
        tableQueryService.listByNamespaceNames(
            txManager.single(), catalogName, dataSourceName, namespaceNames);
    return authorizationService.filterAuthorized(
        userId, GET_TABLE, tables, t -> tableRef(t.getTable().getInfo().getId()));
  }

  @Override
  public Optional<DataSourceNamespaceTableDetail> describeTable(
      UUID userId,
      String catalogName,
      String dataSourceName,
      List<String> namespaceNames,
      String tableName) {
    Optional<DataSourceNamespaceTableDetail> detail =
        tableQueryService.findDetailByName(
            txManager.single(), catalogName, dataSourceName, namespaceNames, tableName);
    if (detail.isEmpty()) {
      return Optional.empty();
    }
    if (!authorizationService.authorize(
        userId, GET_TABLE, tableRef(detail.get().getTable().getInfo().getId()))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED,
          Map.of(
              "user_id", userId.toString(),
              "catalog_name", catalogName,
              "data_source_name", dataSourceName,
              "table_name", tableName));
    }
    return detail;
  }

  @Override
  public Optional<DataSourceNamespaceTableDetail> describeTableById(UUID userId, UUID tableId) {
    Optional<DataSourceNamespaceTableDetail> detail =
        tableQueryService.findDetailById(txManager.single(), tableId);
    if (detail.isEmpty()) {
      return Optional.empty();
    }
    if (!authorizationService.authorize(
        userId, GET_TABLE, tableRef(detail.get().getTable().getInfo().getId()))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED,
          Map.of("user_id", userId.toString(), "table_name", tableId.toString()));
    }
    return detail;
  }

  private static ResourceRef tableRef(UUID tableId) {
    return PhysicalCatalogResourceType.TABLE.ref(tableId);
  }
}
