/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config.auth;

import com.scalar.db.analytics.auth.AuthUserRepository;
import com.scalar.db.analytics.auth.authn.AccessTokenRepository;
import com.scalar.db.analytics.auth.authn.AuthenticationUseCase;
import com.scalar.db.analytics.auth.authn.AuthenticationUseCaseImpl;
import com.scalar.db.analytics.auth.authn.BackendTokenStore;
import com.scalar.db.analytics.auth.authn.PasswordAuthenticationBackend;
import com.scalar.db.analytics.auth.authn.PasswordIdentityRepository;
import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.auth.authz.RoleAssignmentRepository;
import com.scalar.db.analytics.auth.authz.RoleRepository;
import com.scalar.db.analytics.auth.authz.RoleUseCase;
import com.scalar.db.analytics.auth.authz.RoleUseCaseImpl;
import com.scalar.db.analytics.physicalcatalog.CatalogRepository;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.PermissionUseCase;
import com.scalar.db.analytics.physicalcatalog.PermissionUseCaseImpl;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth",
    name = "enabled",
    havingValue = "true")
public class AuthUseCaseConfiguration {

  @Bean
  public AuthenticationUseCase authenticationUseCase(
      AuthUserRepository<SpringDataJdbcTransactionContext> authUserRepository,
      PasswordIdentityRepository<SpringDataJdbcTransactionContext> passwordIdentityRepository,
      AccessTokenRepository<SpringDataJdbcTransactionContext> accessTokenRepository,
      RoleAssignmentRepository<SpringDataJdbcTransactionContext> roleAssignmentRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      PasswordAuthenticationBackend passwordAuthenticationBackend,
      AuthServerProperties authServerProperties,
      Optional<BackendTokenStore> backendTokenStore) {
    Duration tokenTtl = Duration.ofSeconds(authServerProperties.getPassword().getTokenTtlSeconds());
    return new AuthenticationUseCaseImpl<>(
        authUserRepository,
        passwordIdentityRepository,
        accessTokenRepository,
        roleAssignmentRepository,
        repositoryTransactionManager,
        passwordAuthenticationBackend,
        tokenTtl,
        authServerProperties.getInitialAdminUsername(),
        backendTokenStore.orElse(null));
  }

  @Bean
  public RoleUseCase roleUseCase(
      RoleRepository<SpringDataJdbcTransactionContext> roleRepository,
      RoleAssignmentRepository<SpringDataJdbcTransactionContext> roleAssignmentRepository,
      AuthUserRepository<SpringDataJdbcTransactionContext> authUserRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      AuthorizationService authorizationService) {
    return new RoleUseCaseImpl<>(
        roleRepository,
        roleAssignmentRepository,
        authUserRepository,
        repositoryTransactionManager,
        authorizationService);
  }

  @Bean
  public PermissionUseCase permissionUseCase(
      AccessControlEntryRepository<SpringDataJdbcTransactionContext> aceRepository,
      RoleRepository<SpringDataJdbcTransactionContext> roleRepository,
      RoleAssignmentRepository<SpringDataJdbcTransactionContext> roleAssignmentRepository,
      CatalogRepository<SpringDataJdbcTransactionContext> catalogRepository,
      DataSourceRepository<SpringDataJdbcTransactionContext> dataSourceRepository,
      NamespaceRepository<SpringDataJdbcTransactionContext> namespaceRepository,
      TableRepository<SpringDataJdbcTransactionContext> tableRepository,
      AuthUserRepository<SpringDataJdbcTransactionContext> authUserRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      AuthorizationService authorizationService,
      AuthorizationRegistry authorizationRegistry) {
    return new PermissionUseCaseImpl<>(
        aceRepository,
        roleRepository,
        roleAssignmentRepository,
        catalogRepository,
        dataSourceRepository,
        namespaceRepository,
        tableRepository,
        authUserRepository,
        repositoryTransactionManager,
        authorizationService,
        authorizationRegistry);
  }
}
