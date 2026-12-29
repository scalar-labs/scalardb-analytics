/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Authorizes actions by resolving their requirements through the resolvers of an {@link
 * AuthorizationRegistry} and evaluating them against the user's grants.
 *
 * <p>A grant on a resource is decided by the first {@link GrantEvaluator} that handles the
 * resource, or by the user's access control entries (direct and through roles) when none does.
 *
 * @param <T> the type of the transaction context
 */
public class AuthorizationServiceImpl<T extends RepositoryTransactionContext>
    implements AuthorizationService {
  private static final Logger logger = LoggerFactory.getLogger(AuthorizationServiceImpl.class);

  private final AuthorizationRegistry registry;
  private final RoleAssignmentRepository<T> roleAssignmentRepository;
  private final AccessControlEntryRepository<T> aceRepository;
  private final RepositoryTransactionManager<T> txManager;
  private final List<GrantEvaluator> grantEvaluators;
  private final SuperAdminBypass<T> superAdminBypass;

  @SuppressFBWarnings("EI_EXPOSE_REP2")
  public AuthorizationServiceImpl(
      AuthorizationRegistry registry,
      RoleRepository<T> roleRepository,
      RoleAssignmentRepository<T> roleAssignmentRepository,
      AccessControlEntryRepository<T> aceRepository,
      RepositoryTransactionManager<T> txManager,
      List<GrantEvaluator> grantEvaluators) {
    this.registry = registry;
    this.roleAssignmentRepository = roleAssignmentRepository;
    this.aceRepository = aceRepository;
    this.txManager = txManager;
    this.grantEvaluators = List.copyOf(grantEvaluators);
    this.superAdminBypass =
        new SuperAdminBypass<>(roleRepository, roleAssignmentRepository, txManager);
  }

  @Override
  public boolean authorizeSuperAdmin(UUID userId) {
    if (!superAdminBypass.appliesTo(userId)) {
      logger.warn("SUPERADMIN authorization denied for user: {}", userId);
      return false;
    }
    return true;
  }

  @Override
  public boolean authorize(UUID userId, Action action, ResourceRef resource) {
    if (superAdminBypass.appliesTo(userId)) {
      return true;
    }
    boolean allowed =
        evaluate(userId, List.of(new RequirementEvaluation.Node(resource, action))).get(0);
    if (!allowed) {
      logger.warn(
          "Authorization denied for user {}: action {} on {} {}",
          userId,
          action.qualifiedName(),
          resource.resourceType().qualifiedName(),
          resource.resourceId());
    }
    return allowed;
  }

  @Override
  public boolean isAclDelegated(ResourceRef resource) {
    Set<ResourceRef> resources = Set.of(resource);
    return grantEvaluators.stream()
        .anyMatch(evaluator -> evaluator.handledAmong(resources).contains(resource));
  }

  @Override
  public <R> List<R> filterAuthorized(
      UUID userId, Action action, List<R> items, Function<R, ResourceRef> resourceMapper) {
    if (items.isEmpty()) {
      return List.of();
    }
    if (superAdminBypass.appliesTo(userId)) {
      return List.copyOf(items);
    }
    List<RequirementEvaluation.Node> checks = new ArrayList<>(items.size());
    for (R item : items) {
      checks.add(new RequirementEvaluation.Node(resourceMapper.apply(item), action));
    }
    List<Boolean> allowed = evaluate(userId, checks);
    List<R> result = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      if (allowed.get(i)) {
        result.add(items.get(i));
      }
    }
    return result;
  }

  private List<Boolean> evaluate(UUID userId, List<RequirementEvaluation.Node> checks) {
    RequirementEvaluation evaluation =
        new RequirementEvaluation(
            registry, grantEvaluators, userId, () -> loadAccessControlEntries(userId));
    // The transactions that the resolvers and the evaluators' handledAmong open join this one, as
    // RepositoryTransactionManager#withTransaction requires, so that all levels are resolved in one
    // transaction. Evaluation runs outside it, because it may call external systems.
    txManager.withTransaction(
        ctx -> {
          evaluation.prepare(checks);
          return null;
        });
    return evaluation.evaluate(checks);
  }

  private List<AccessControlEntry> loadAccessControlEntries(UUID userId) {
    return txManager.withTransaction(
        ctx -> {
          List<AccessControlEntry> entries =
              new ArrayList<>(aceRepository.findByGrantee(ctx, GranteeType.USER, userId));
          for (RoleAssignment assignment : roleAssignmentRepository.findByUserId(ctx, userId)) {
            entries.addAll(aceRepository.findByGrantee(ctx, GranteeType.ROLE, assignment.roleId()));
          }
          return entries;
        });
  }
}
