/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.repository.impl.spring;

import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.physicalcatalog.CatalogRepository;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogRequirementResolvers;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication(
    exclude = {org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration.class})
public class SpringDataJdbcIntegrationTestConfiguration {
  /** The registry the server assembles, which the access control entry repository reads. */
  @Bean
  AuthorizationRegistry authorizationRegistry(
      CatalogRepository<SpringDataJdbcTransactionContext> catalogRepository,
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      TableRepository<SpringDataJdbcTransactionContext> tableRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> txManager) {
    return PhysicalCatalogRequirementResolvers.registry(
        catalogRepository, dataSourceRepository, namespaceRepository, tableRepository, txManager);
  }
}
