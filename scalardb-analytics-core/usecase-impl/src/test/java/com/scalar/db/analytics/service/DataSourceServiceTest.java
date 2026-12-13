/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.DataSourceNamespace;
import com.scalar.db.analytics.api.model.DataSourceNamespaceTable;
import com.scalar.db.analytics.api.model.DataType;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.api.model.RegisterDataSourceResult;
import com.scalar.db.analytics.api.model.Table;
import com.scalar.db.analytics.api.model.TableDetail;
import com.scalar.db.analytics.api.model.TableInfo;
import com.scalar.db.analytics.api.model.datasource.DataSourceProvider;
import com.scalar.db.analytics.api.model.datasource.provider.DynamoDbProvider;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.PostgreSql;
import com.scalar.db.analytics.api.request.RegisterDataSourceRequest;
import com.scalar.db.analytics.api.request.schema.ColumnSchema;
import com.scalar.db.analytics.api.request.schema.DataSourceSchema;
import com.scalar.db.analytics.api.request.schema.NamespaceSchema;
import com.scalar.db.analytics.api.request.schema.TableSchema;
import com.scalar.db.analytics.repository.CatalogRepository;
import com.scalar.db.analytics.repository.DataSourceNamespaceQueryService;
import com.scalar.db.analytics.repository.DataSourceNamespaceTableQueryService;
import com.scalar.db.analytics.repository.DataSourceRepository;
import com.scalar.db.analytics.repository.NamespaceRepository;
import com.scalar.db.analytics.repository.TableRepository;
import com.scalar.db.analytics.repository.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.schema.InvalidDataSourceConfigurationException;
import com.scalar.db.analytics.schema.InvalidSchemaMetadataException;
import com.scalar.db.analytics.schema.ResolvedSchema;
import com.scalar.db.analytics.schema.SchemaMetadataValidator;
import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.schema.SchemaResolverException;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException.Reason;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DataSourceServiceTest {

  private static final String CATALOG_NAME = "test-catalog";
  private static final String DATA_SOURCE_NAME = "test-datasource";

  @Mock private CatalogRepository<RepositoryTransactionContext> catalogRepository;
  @Mock private DataSourceRepository<RepositoryTransactionContext> dataSourceRepository;
  @Mock private NamespaceRepository<RepositoryTransactionContext> namespaceRepository;
  @Mock private TableRepository<RepositoryTransactionContext> tableRepository;
  @Mock private DataSourceNamespaceQueryService<RepositoryTransactionContext> namespaceQueryService;

  @Mock
  private DataSourceNamespaceTableQueryService<RepositoryTransactionContext>
      namespaceTableQueryService;

  @Mock private AccessControlEntryRepository<RepositoryTransactionContext> aceRepository;

  private DataSourceService<RepositoryTransactionContext> service;

  private final RepositoryTransactionContext ctx = new RepositoryTransactionContext() {};
  private final UUID catalogId = UUID.randomUUID();

  private static final PostgreSql POSTGRESQL =
      PostgreSql.builder()
          .host("localhost")
          .port(5432)
          .username("user")
          .password("pass")
          .database("db")
          .build();

  @BeforeEach
  void setUp() {
    service =
        new DataSourceService<>(
            catalogRepository,
            dataSourceRepository,
            namespaceRepository,
            tableRepository,
            namespaceQueryService,
            namespaceTableQueryService,
            aceRepository,
            new SuppliedSchemaResolver());
  }

  @Test
  void registerDataSource_withManualSchema_shouldPersistEntities() {
    // Arrange
    DataSourceSchema schema = createSchema("ns", "tbl", "id");
    RegisterDataSourceRequest request =
        new RegisterDataSourceRequest(
            CATALOG_NAME,
            DATA_SOURCE_NAME,
            DynamoDbProvider.builder().region("us-east-1").build(),
            schema);

    when(catalogRepository.findByName(ctx, CATALOG_NAME))
        .thenReturn(Optional.of(Catalog.of(catalogId, CATALOG_NAME)));

    // Act
    RegisterDataSourceResult result = service.registerDataSource(ctx, request);

    // Assert
    assertThat(result.getDataSource().getName()).isEqualTo(DATA_SOURCE_NAME);
    assertThat(result.getSkippedColumns()).isEmpty();
    ArgumentCaptor<DataSource> captor = ArgumentCaptor.forClass(DataSource.class);
    verify(dataSourceRepository).create(any(), captor.capture());
    assertThat(captor.getValue().getCatalogId()).isEqualTo(catalogId);
    verify(namespaceRepository).create(any(), any());
    verify(tableRepository).create(any(), any());
  }

  @Test
  void registerDataSource_withManualSchemaContainingControlCharacter_shouldThrowInvalidMetadata() {
    DataSourceSchema schema = createSchema("ns", "tbl", "id\u001b[2J");
    RegisterDataSourceRequest request =
        new RegisterDataSourceRequest(
            CATALOG_NAME,
            DATA_SOURCE_NAME,
            DynamoDbProvider.builder().region("us-east-1").build(),
            schema);

    when(catalogRepository.findByName(ctx, CATALOG_NAME))
        .thenReturn(Optional.of(Catalog.of(catalogId, CATALOG_NAME)));

    assertThatThrownBy(() -> service.registerDataSource(ctx, request))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode()).isEqualTo(AnalyticsErrorCode.INVALID_SCHEMA_METADATA);
              assertThat(ex.getMetadata())
                  .containsEntry("catalog_name", CATALOG_NAME)
                  .containsEntry("data_source_name", DATA_SOURCE_NAME)
                  .containsEntry("field", SchemaMetadataValidator.Field.COLUMN.label())
                  .containsEntry("path", "\"ns\".\"tbl\".\"id\\u001b[2J\"");
              assertThat(ex.getCause()).isInstanceOf(InvalidSchemaMetadataException.class);
            });

    verify(dataSourceRepository, never()).create(any(), any());
    verify(namespaceRepository, never()).create(any(), any());
    verify(tableRepository, never()).create(any(), any());
  }

  @Test
  void registerDataSource_withManualSchemaInJapanese_shouldPersistEntities() {
    DataSourceSchema schema = createSchema("販売", "注文", "顧客名");
    RegisterDataSourceRequest request =
        new RegisterDataSourceRequest(
            CATALOG_NAME,
            DATA_SOURCE_NAME,
            DynamoDbProvider.builder().region("us-east-1").build(),
            schema);

    when(catalogRepository.findByName(ctx, CATALOG_NAME))
        .thenReturn(Optional.of(Catalog.of(catalogId, CATALOG_NAME)));

    service.registerDataSource(ctx, request);

    verify(dataSourceRepository).create(any(), any());
    verify(namespaceRepository).create(any(), any());
    verify(tableRepository).create(any(), any());
  }

  @Test
  void registerDataSource_whenCatalogDoesNotExist_shouldThrowCatalogNotFound() {
    RegisterDataSourceRequest request =
        new RegisterDataSourceRequest(
            CATALOG_NAME,
            DATA_SOURCE_NAME,
            DynamoDbProvider.builder().region("us-east-1").build(),
            createSchema("ns", "tbl", "id"));

    when(catalogRepository.findByName(ctx, CATALOG_NAME)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.registerDataSource(ctx, request))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode()).isEqualTo(AnalyticsErrorCode.CATALOG_NOT_FOUND);
              assertThat(ex.getMetadata()).isEqualTo(Map.of("catalog_name", CATALOG_NAME));
            });

    verify(dataSourceRepository, never()).create(any(), any());
  }

  @Test
  void registerDataSource_whenResolverRequiresSuppliedSchema_shouldThrowInvalidArgument() {
    RegisterDataSourceRequest request =
        requestFor(DynamoDbProvider.builder().region("us-east-1").build());
    DataSourceService<RepositoryTransactionContext> service =
        serviceWith(
            (dataSourceId, provider, schema) -> {
              throw new SuppliedSchemaRejectedException(Reason.REQUIRED_FOR_PROVIDER, "required");
            });

    assertThatThrownBy(() -> service.registerDataSource(ctx, request))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode()).isEqualTo(AnalyticsErrorCode.INVALID_ARGUMENT);
              assertThat(ex.getMetadata())
                  .isEqualTo(
                      Map.of(
                          "field",
                          "schema_json",
                          "reason",
                          "required_for_provider",
                          "catalog_name",
                          CATALOG_NAME,
                          "data_source_name",
                          DATA_SOURCE_NAME,
                          "provider_type",
                          DynamoDbProvider.TYPE));
            });

    verify(dataSourceRepository, never()).create(any(), any());
  }

  @Test
  void registerDataSource_whenResolverRefusesSuppliedSchema_shouldThrowInvalidArgument() {
    RegisterDataSourceRequest request = requestFor(POSTGRESQL);
    DataSourceService<RepositoryTransactionContext> service =
        serviceWith(
            (dataSourceId, provider, schema) -> {
              throw new SuppliedSchemaRejectedException(
                  Reason.NOT_ALLOWED_FOR_PROVIDER, "not allowed");
            });

    assertThatThrownBy(() -> service.registerDataSource(ctx, request))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode()).isEqualTo(AnalyticsErrorCode.INVALID_ARGUMENT);
              assertThat(ex.getMetadata())
                  .isEqualTo(
                      Map.of(
                          "field",
                          "schema_json",
                          "reason",
                          "not_allowed_for_provider",
                          "catalog_name",
                          CATALOG_NAME,
                          "data_source_name",
                          DATA_SOURCE_NAME,
                          "provider_type",
                          PostgreSql.TYPE));
            });

    verify(dataSourceRepository, never()).create(any(), any());
  }

  @Test
  void registerDataSource_whenResolverRejectsConfiguration_shouldThrowInvalidArgument() {
    RegisterDataSourceRequest request = requestFor(POSTGRESQL);
    DataSourceService<RepositoryTransactionContext> service =
        serviceWith(
            (dataSourceId, provider, schema) -> {
              throw new InvalidDataSourceConfigurationException(
                  "Invalid configuration",
                  new IllegalArgumentException("password=secret is invalid"));
            });

    assertThatThrownBy(() -> service.registerDataSource(ctx, request))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode()).isEqualTo(AnalyticsErrorCode.INVALID_ARGUMENT);
              assertThat(ex.getMetadata())
                  .isEqualTo(
                      Map.of(
                          "field",
                          "provider_payload_json",
                          "reason",
                          "invalid_configuration",
                          "catalog_name",
                          CATALOG_NAME,
                          "data_source_name",
                          DATA_SOURCE_NAME,
                          "provider_type",
                          PostgreSql.TYPE));
              assertThat(ex.getCause())
                  .isInstanceOf(InvalidDataSourceConfigurationException.class)
                  .hasCauseInstanceOf(IllegalArgumentException.class);
              // The library's message is logged through the cause, not returned to the caller.
              assertThat(ex.getMessage()).doesNotContain("secret");
            });

    verify(dataSourceRepository, never()).create(any(), any());
  }

  @Test
  void registerDataSource_whenResolverCannotReadSource_shouldThrowDataSourceUnreachable() {
    RegisterDataSourceRequest request = requestFor(POSTGRESQL);
    DataSourceService<RepositoryTransactionContext> service =
        serviceWith(
            (dataSourceId, provider, schema) -> {
              throw new SchemaResolverException("Connection refused");
            });

    assertThatThrownBy(() -> service.registerDataSource(ctx, request))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode()).isEqualTo(AnalyticsErrorCode.DATA_SOURCE_UNREACHABLE);
              assertThat(ex.getCause()).isInstanceOf(SchemaResolverException.class);
            });

    verify(dataSourceRepository, never()).create(any(), any());
  }

  @Test
  void registerDataSource_withSchemaFromResolver_shouldPersistWhatResolverReturns() {
    // The environment resolves the schema without a supplied one and without connecting.
    RegisterDataSourceRequest request = requestFor(POSTGRESQL);
    DataSourceService<RepositoryTransactionContext> service =
        serviceWith(
            (dataSourceId, provider, schema) ->
                ResolvedSchema.fromSupplied(dataSourceId, createSchema("public", "orders", "id")));

    RegisterDataSourceResult result = service.registerDataSource(ctx, request);

    ArgumentCaptor<TableDetail> captor = ArgumentCaptor.forClass(TableDetail.class);
    verify(tableRepository).create(any(), captor.capture());
    assertThat(captor.getValue().getInfo().getName()).isEqualTo("orders");
    assertThat(result.getDataSource().getProvider()).isEqualTo(POSTGRESQL);
  }

  @Test
  void deleteDataSourceCascade_shouldDeleteAcesForTablesNamespacesAndDataSource() throws Exception {
    UUID dataSourceId = UUID.randomUUID();
    UUID namespaceId = UUID.randomUUID();
    UUID tableId = UUID.randomUUID();

    DataSource dataSource =
        new DataSource(
            dataSourceId,
            catalogId,
            DATA_SOURCE_NAME,
            DynamoDbProvider.builder().region("us-east-1").build());
    Namespace namespace = new Namespace(namespaceId, dataSourceId, List.of("ns1"));
    DataSourceNamespace dsNamespace = new DataSourceNamespace(dataSource, namespace);

    TableInfo tableInfo = new TableInfo(tableId, namespaceId, "tbl1");
    Table table = new Table(tableInfo);
    DataSourceNamespaceTable dsTable = new DataSourceNamespaceTable(dataSource, namespace, table);

    when(namespaceQueryService.listByDataSourceId(ctx, dataSourceId))
        .thenReturn(List.of(dsNamespace));
    when(namespaceTableQueryService.listByNamespaceId(ctx, namespaceId))
        .thenReturn(List.of(dsTable));

    service.deleteDataSourceCascade(ctx, dataSourceId);

    // Verify ACEs are deleted for table, namespace, and data source
    verify(aceRepository).deleteByResourceId(ctx, tableId);
    verify(aceRepository).deleteByResourceId(ctx, namespaceId);
    verify(aceRepository).deleteByResourceId(ctx, dataSourceId);

    // Verify entities are deleted
    verify(tableRepository).deleteById(ctx, tableId);
    verify(namespaceRepository).deleteById(ctx, namespaceId);
    verify(dataSourceRepository).deleteById(ctx, dataSourceId);
  }

  private DataSourceService<RepositoryTransactionContext> serviceWith(SchemaResolver resolver) {
    when(catalogRepository.findByName(ctx, CATALOG_NAME))
        .thenReturn(Optional.of(Catalog.of(catalogId, CATALOG_NAME)));
    return new DataSourceService<>(
        catalogRepository,
        dataSourceRepository,
        namespaceRepository,
        tableRepository,
        namespaceQueryService,
        namespaceTableQueryService,
        aceRepository,
        resolver);
  }

  private static RegisterDataSourceRequest requestFor(DataSourceProvider provider) {
    return new RegisterDataSourceRequest(CATALOG_NAME, DATA_SOURCE_NAME, provider, null);
  }

  private static DataSourceSchema createSchema(String namespace, String table, String column) {
    return DataSourceSchema.builder()
        .namespaces(
            List.of(
                NamespaceSchema.builder()
                    .names(List.of(namespace))
                    .tables(
                        List.of(
                            TableSchema.builder()
                                .name(table)
                                .columns(
                                    List.of(
                                        ColumnSchema.builder()
                                            .name(column)
                                            .type(DataType.Text.INSTANCE)
                                            .nullable(false)
                                            .build()))
                                .build()))
                    .build()))
        .build();
  }
}
