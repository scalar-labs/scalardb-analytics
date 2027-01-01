/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.datasource;

import static org.assertj.core.api.Assertions.assertThat;

import com.scalar.db.analytics.api.model.DataSourceNamespaceTable;
import com.scalar.db.analytics.api.model.DataType;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.PostgreSql;
import com.scalar.db.analytics.api.request.RegisterDataSourceRequest;
import com.scalar.db.analytics.api.request.schema.ColumnSchema;
import com.scalar.db.analytics.api.request.schema.DataSourceSchema;
import com.scalar.db.analytics.api.request.schema.NamespaceSchema;
import com.scalar.db.analytics.api.request.schema.TableSchema;
import com.scalar.db.analytics.physicalcatalog.CatalogUseCase;
import com.scalar.db.analytics.physicalcatalog.DataSourceUseCase;
import com.scalar.db.analytics.physicalcatalog.TableUseCase;
import com.scalar.db.analytics.schema.ResolvedSchema;
import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.server.config.UseCaseConfiguration;
import com.scalar.db.analytics.server.config.auth.NoOpAuthzConfiguration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies that an environment that embeds the catalog can choose how a data source's schema is
 * resolved, by importing the use cases without the server's default and declaring its own {@link
 * SchemaResolver}.
 */
@SpringBootTest(classes = SchemaResolverReplacementIntegrationTest.EmbeddingEnvironment.class)
@Testcontainers
class SchemaResolverReplacementIntegrationTest {

  private static final String CATALOG_NAME = "schema_resolver_replacement";

  /** The schema the environment knows for the source, without connecting to it. */
  private static final DataSourceSchema ENVIRONMENT_SCHEMA =
      DataSourceSchema.builder()
          .namespaces(
              List.of(
                  NamespaceSchema.builder()
                      .names(List.of("public"))
                      .tables(
                          List.of(
                              TableSchema.builder()
                                  .name("orders")
                                  .columns(
                                      List.of(
                                          ColumnSchema.builder()
                                              .name("id")
                                              .type(DataType.Int.INSTANCE)
                                              .nullable(false)
                                              .build()))
                                  .build()))
                      .build()))
          .build();

  @Container
  private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16.4");

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registry.add("scalar.db.analytics.server.db.contact-points", POSTGRES::getJdbcUrl);
    registry.add("scalar.db.analytics.server.db.username", POSTGRES::getUsername);
    registry.add("scalar.db.analytics.server.db.password", POSTGRES::getPassword);
  }

  @SpringBootConfiguration
  @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
  @Import({UseCaseConfiguration.class, NoOpAuthzConfiguration.class})
  static class EmbeddingEnvironment {
    @Bean
    SchemaResolver schemaResolver() {
      return (dataSourceId, provider, schema) ->
          ResolvedSchema.fromSupplied(dataSourceId, ENVIRONMENT_SCHEMA);
    }
  }

  @Autowired private CatalogUseCase catalogUseCase;
  @Autowired private DataSourceUseCase dataSourceUseCase;
  @Autowired private TableUseCase tableUseCase;

  @Test
  void register_withDeclaredSchemaResolver_shouldNotConnectToSource() {
    UUID userId = UUID.randomUUID();
    catalogUseCase.createCatalog(userId, CATALOG_NAME);
    // The default resolver would connect to this host and fail; the declared one does not.
    PostgreSql unreachable =
        PostgreSql.builder()
            .host("unreachable.invalid")
            .port(5432)
            .username("user")
            .password("password")
            .database("db")
            .build();

    dataSourceUseCase.register(
        userId, new RegisterDataSourceRequest(CATALOG_NAME, "source", unreachable, null));

    assertThat(tableUseCase.listTables(userId, CATALOG_NAME))
        .extracting(DataSourceNamespaceTable::getTable)
        .extracting(table -> table.getInfo().getName())
        .containsExactly("orders");
  }
}
