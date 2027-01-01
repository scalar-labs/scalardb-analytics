/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config.auth;

import com.scalar.db.analytics.auth.AuthUserRepository;
import com.scalar.db.analytics.auth.authn.AccessTokenRepository;
import com.scalar.db.analytics.auth.authn.PasswordAuthenticationBackend;
import com.scalar.db.analytics.auth.authn.PasswordIdentityRepository;
import com.scalar.db.analytics.auth.authn.internal.InternalCredentialRepository;
import com.scalar.db.analytics.auth.authn.internal.InternalPasswordBackend;
import com.scalar.db.analytics.auth.authn.internal.InternalUserDirectoryUseCase;
import com.scalar.db.analytics.auth.authn.internal.InternalUserDirectoryUseCaseImpl;
import com.scalar.db.analytics.auth.authn.internal.PasswordHasher;
import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.auth.authz.RoleAssignmentRepository;
import com.scalar.db.analytics.repository.impl.spring.transaction.SpringDataJdbcTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import com.scalar.db.analytics.server.auth.BCryptPasswordHasher;
import com.scalar.db.analytics.server.grpc.InternalUserDirectoryServiceImpl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth",
    name = "enabled",
    havingValue = "true")
@ConditionalOnProperty(
    prefix = "scalar.db.analytics.server.auth.password",
    name = "backend",
    havingValue = "internal",
    matchIfMissing = true)
public class InternalBackendConfiguration {

  @Bean
  public PasswordHasher passwordHasher() {
    return new BCryptPasswordHasher();
  }

  @Bean
  public PasswordAuthenticationBackend passwordAuthenticationBackend(
      InternalCredentialRepository<SpringDataJdbcTransactionContext> internalCredentialRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      PasswordHasher passwordHasher) {
    return new InternalPasswordBackend<>(
        internalCredentialRepository, repositoryTransactionManager, passwordHasher);
  }

  @Bean
  public InternalUserDirectoryUseCase internalUserDirectoryUseCase(
      AuthUserRepository<SpringDataJdbcTransactionContext> authUserRepository,
      PasswordIdentityRepository<SpringDataJdbcTransactionContext> passwordIdentityRepository,
      InternalCredentialRepository<SpringDataJdbcTransactionContext> internalCredentialRepository,
      AccessControlEntryRepository<SpringDataJdbcTransactionContext> aceRepository,
      RoleAssignmentRepository<SpringDataJdbcTransactionContext> roleAssignmentRepository,
      AccessTokenRepository<SpringDataJdbcTransactionContext> accessTokenRepository,
      RepositoryTransactionManager<SpringDataJdbcTransactionContext> repositoryTransactionManager,
      PasswordHasher passwordHasher,
      AuthorizationService authorizationService) {
    return new InternalUserDirectoryUseCaseImpl<>(
        authUserRepository,
        passwordIdentityRepository,
        internalCredentialRepository,
        aceRepository,
        roleAssignmentRepository,
        accessTokenRepository,
        repositoryTransactionManager,
        passwordHasher,
        authorizationService);
  }

  @Bean
  public InternalUserDirectoryServiceImpl internalUserDirectoryService(
      InternalUserDirectoryUseCase internalUserDirectoryUseCase) {
    return new InternalUserDirectoryServiceImpl(internalUserDirectoryUseCase);
  }
}
