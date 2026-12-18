/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config.auth;

import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.auth.authz.AuthorizationServiceImpl;
import com.scalar.db.analytics.auth.authz.GrantEvaluator;
import com.scalar.db.analytics.auth.authz.RoleAssignmentRepository;
import com.scalar.db.analytics.auth.authz.RoleRepository;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth",
    name = "enabled",
    havingValue = "true")
public class AuthzServiceConfiguration {
  /**
   * The authorization service. The grant evaluators, such as the one for ScalarDB Cluster
   * privileges, are those the enabled configurations define, in their bean order; there may be
   * none.
   */
  @Bean
  public AuthorizationService authorizationService(
      AuthorizationRegistry authorizationRegistry,
      RoleRepository<SpringDataJdbcTransactionContext> roleRepository,
      RoleAssignmentRepository<SpringDataJdbcTransactionContext> roleAssignmentRepository,
      AccessControlEntryRepository<SpringDataJdbcTransactionContext> aceRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> txManager,
      ObjectProvider<GrantEvaluator> grantEvaluators) {
    return new AuthorizationServiceImpl<>(
        authorizationRegistry,
        roleRepository,
        roleAssignmentRepository,
        aceRepository,
        txManager,
        grantEvaluators.orderedStream().toList());
  }
}
