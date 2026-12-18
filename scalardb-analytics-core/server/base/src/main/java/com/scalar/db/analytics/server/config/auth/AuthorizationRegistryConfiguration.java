/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config.auth;

import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.physicalcatalog.CatalogRepository;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogRequirementResolvers;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The authorization registry of the server: the physical catalog's resource types, actions, and
 * permissions. It exists whether or not authorization is enabled, because the access control entry
 * repository reads permissions from it.
 */
@Configuration
public class AuthorizationRegistryConfiguration {
  @Bean
  public AuthorizationRegistry authorizationRegistry(
      CatalogRepository<SpringDataJdbcTransactionContext> catalogRepository,
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      TableRepository<SpringDataJdbcTransactionContext> tableRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> txManager) {
    return PhysicalCatalogRequirementResolvers.registry(
        catalogRepository, dataSourceRepository, namespaceRepository, tableRepository, txManager);
  }
}
