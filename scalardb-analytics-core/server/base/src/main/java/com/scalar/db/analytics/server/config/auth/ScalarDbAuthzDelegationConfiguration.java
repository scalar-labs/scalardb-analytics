/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config.auth;

import com.scalar.db.analytics.auth.authn.BackendTokenStore;
import com.scalar.db.analytics.auth.authn.PasswordIdentityRepository;
import com.scalar.db.analytics.auth.authz.GrantEvaluator;
import com.scalar.db.analytics.auth.authz.ScalarDbPrivilegeClient;
import com.scalar.db.analytics.grpc.generated.scalardb.cluster.rpc.v1.DistributedTransactionAdminGrpc;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import com.scalar.db.analytics.server.auth.InMemoryBackendTokenStore;
import com.scalar.db.analytics.server.auth.ScalarDbGrantEvaluator;
import com.scalar.db.analytics.server.auth.ScalarDbPrivilegeClientImpl;
import io.grpc.ManagedChannel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration for ScalarDB authorization delegation.
 *
 * <p>Activated when auth is enabled, the ScalarDB Cluster backend is selected, and {@code
 * acl-delegation} is set to {@code true}. Creates the gRPC privilege client and the grant evaluator
 * that checks ScalarDB privileges using the authenticated user's backend token.
 */
@Configuration
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth",
    name = "enabled",
    havingValue = "true")
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth.password",
    name = "backend",
    havingValue = "scalardb-cluster")
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth.password.scalardb-cluster",
    name = "acl-delegation",
    havingValue = "true")
public class ScalarDbAuthzDelegationConfiguration {

  @Bean
  public BackendTokenStore backendTokenStore() {
    return new InMemoryBackendTokenStore();
  }

  @Bean
  public ScalarDbPrivilegeClient scalarDbPrivilegeClient(
      ManagedChannel scalarDbClusterChannel, ScalarDbClusterProperties clusterProperties) {
    DistributedTransactionAdminGrpc.DistributedTransactionAdminBlockingStub adminStub =
        DistributedTransactionAdminGrpc.newBlockingStub(scalarDbClusterChannel);

    return new ScalarDbPrivilegeClientImpl(adminStub, clusterProperties.getDeadlineMillis());
  }

  @Bean
  public GrantEvaluator scalarDbGrantEvaluator(
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      TableRepository<SpringDataJdbcTransactionContext> tableRepository,
      PasswordIdentityRepository<SpringDataJdbcTransactionContext> passwordIdentityRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> txManager,
      ScalarDbPrivilegeClient privilegeClient,
      BackendTokenStore backendTokenStore) {
    return new ScalarDbGrantEvaluator<>(
        dataSourceRepository,
        namespaceRepository,
        tableRepository,
        passwordIdentityRepository,
        txManager,
        privilegeClient,
        backendTokenStore);
  }
}
