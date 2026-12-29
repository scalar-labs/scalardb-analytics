/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config;

import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.physicalcatalog.CatalogRepository;
import com.scalar.db.analytics.physicalcatalog.CatalogUseCase;
import com.scalar.db.analytics.physicalcatalog.CatalogUseCaseImpl;
import com.scalar.db.analytics.physicalcatalog.DataSourceNamespaceQueryService;
import com.scalar.db.analytics.physicalcatalog.DataSourceNamespaceTableQueryService;
import com.scalar.db.analytics.physicalcatalog.DataSourceQueryService;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.DataSourceUseCase;
import com.scalar.db.analytics.physicalcatalog.DataSourceUseCaseImpl;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceUseCase;
import com.scalar.db.analytics.physicalcatalog.NamespaceUseCaseImpl;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.physicalcatalog.TableUseCase;
import com.scalar.db.analytics.physicalcatalog.TableUseCaseImpl;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.server.config.auth.AuthorizationRegistryConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * The use cases of the physical catalog. It imports the authorization registry, because the access
 * control entry repository the use cases depend on reads permissions from it, so that an
 * environment that embeds the catalog by importing this configuration has the registry as well.
 */
@Configuration
@Import(AuthorizationRegistryConfiguration.class)
public class UseCaseConfiguration {

  @Bean
  public CatalogUseCase catalogUseCase(
      CatalogRepository<SpringDataJdbcTransactionContext> catalogRepository,
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      DataSourceQueryService<SpringDataJdbcTransactionContext> dataSourceQueryService,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      TableRepository<SpringDataJdbcTransactionContext> tableRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      DataSourceNamespaceQueryService<SpringDataJdbcTransactionContext>
          dataSourceNamespaceQueryService,
      DataSourceNamespaceTableQueryService<SpringDataJdbcTransactionContext>
          dataSourceNamespaceTableQueryService,
      AccessControlEntryRepository<SpringDataJdbcTransactionContext> aceRepository,
      AuthorizationService authorizationService,
      SchemaResolver schemaResolver) {
    return new CatalogUseCaseImpl<>(
        catalogRepository,
        dataSourceRepository,
        dataSourceQueryService,
        namespaceRepository,
        tableRepository,
        repositoryTransactionManager,
        dataSourceNamespaceQueryService,
        dataSourceNamespaceTableQueryService,
        aceRepository,
        authorizationService,
        schemaResolver);
  }

  @Bean
  public DataSourceUseCase dataSourceUseCase(
      CatalogRepository<SpringDataJdbcTransactionContext> catalogRepository,
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      TableRepository<SpringDataJdbcTransactionContext> tableRepository,
      DataSourceQueryService<SpringDataJdbcTransactionContext> dataSourceQueryService,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      DataSourceNamespaceQueryService<SpringDataJdbcTransactionContext>
          dataSourceNamespaceQueryService,
      DataSourceNamespaceTableQueryService<SpringDataJdbcTransactionContext>
          dataSourceNamespaceTableQueryService,
      AccessControlEntryRepository<SpringDataJdbcTransactionContext> aceRepository,
      AuthorizationService authorizationService,
      SchemaResolver schemaResolver) {
    return new DataSourceUseCaseImpl<>(
        catalogRepository,
        dataSourceRepository,
        namespaceRepository,
        tableRepository,
        dataSourceQueryService,
        repositoryTransactionManager,
        dataSourceNamespaceQueryService,
        dataSourceNamespaceTableQueryService,
        aceRepository,
        authorizationService,
        schemaResolver);
  }

  @Bean
  public NamespaceUseCase namespaceUseCase(
      DataSourceNamespaceQueryService<SpringDataJdbcTransactionContext>
          dataSourceNamespaceQueryService,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      AuthorizationService authorizationService) {
    return new NamespaceUseCaseImpl<>(
        dataSourceNamespaceQueryService,
        namespaceRepository,
        dataSourceRepository,
        repositoryTransactionManager,
        authorizationService);
  }

  @Bean
  public TableUseCase tableUseCase(
      DataSourceNamespaceTableQueryService<SpringDataJdbcTransactionContext>
          dataSourceNamespaceTableQueryService,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      AuthorizationService authorizationService) {
    return new TableUseCaseImpl<>(
        dataSourceNamespaceTableQueryService, repositoryTransactionManager, authorizationService);
  }
}
