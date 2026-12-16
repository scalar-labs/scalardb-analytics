/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.UUID;

/**
 * The one rule that bypasses authorization: a user who holds the built-in SUPERADMIN role may
 * perform every action. Authorization applies it before it resolves any requirement, and nowhere
 * else, so the requirements and the grant evaluators never need to know about it.
 *
 * @param <T> the type of the transaction context
 */
final class SuperAdminBypass<T extends RepositoryTransactionContext> {
  private final RoleRepository<T> roleRepository;
  private final RoleAssignmentRepository<T> roleAssignmentRepository;
  private final RepositoryTransactionManager<T> txManager;

  SuperAdminBypass(
      RoleRepository<T> roleRepository,
      RoleAssignmentRepository<T> roleAssignmentRepository,
      RepositoryTransactionManager<T> txManager) {
    this.roleRepository = roleRepository;
    this.roleAssignmentRepository = roleAssignmentRepository;
    this.txManager = txManager;
  }

  /** Returns whether the user bypasses authorization. */
  boolean appliesTo(UUID userId) {
    return txManager.withTransaction(
        ctx ->
            roleRepository
                .findByName(ctx, BuiltInRole.SUPERADMIN_NAME)
                .filter(Role::builtIn)
                .map(
                    superAdmin ->
                        roleAssignmentRepository.findByUserId(ctx, userId).stream()
                            .anyMatch(a -> a.roleId().equals(superAdmin.id())))
                .orElse(false));
  }
}
