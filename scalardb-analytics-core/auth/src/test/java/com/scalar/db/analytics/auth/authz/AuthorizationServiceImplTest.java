/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.BUNDLE_READ;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.DELETE_FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.DOCUMENT_READ;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_ADMIN;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_READ;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_BUNDLE;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_DOCUMENT;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.bundle;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.document;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.folder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.auth.authz.TestAuthorizationModel.ResolverCall;
import com.scalar.db.analytics.lib.functional.ThrowableFunction;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AuthorizationServiceImplTest {
  private static final UUID USER_ID = UUID.randomUUID();
  private static final Role REGULAR_ROLE = new Role(UUID.randomUUID(), "analyst", false);

  private TestAuthorizationModel model;
  private FakeStore store;

  @BeforeEach
  void setUp() {
    model = new TestAuthorizationModel();
    store = new FakeStore();
  }

  private AuthorizationServiceImpl<RepositoryTransactionContext> service(
      GrantEvaluator... evaluators) {
    return service(model.registry(), evaluators);
  }

  private AuthorizationServiceImpl<RepositoryTransactionContext> service(
      AuthorizationRegistry registry, GrantEvaluator... evaluators) {
    return new AuthorizationServiceImpl<>(
        registry, store, store, store, new PassthroughTransactionManager(), List.of(evaluators));
  }

  @Nested
  class AuthorizeSuperAdmin {
    @Test
    void withSuperAdminRole_shouldPass() {
      store.assignSuperAdmin(USER_ID);

      assertThat(service().authorizeSuperAdmin(USER_ID)).isTrue();
    }

    @Test
    void withoutRoles_shouldReturnFalse() {
      assertThat(service().authorizeSuperAdmin(USER_ID)).isFalse();
    }

    @Test
    void withRegularRoleOnly_shouldReturnFalse() {
      store.assign(USER_ID, REGULAR_ROLE);

      assertThat(service().authorizeSuperAdmin(USER_ID)).isFalse();
    }

    @Test
    void withNonBuiltInRoleNamedSuperAdmin_shouldReturnFalse() {
      store.assign(USER_ID, new Role(UUID.randomUUID(), BuiltInRole.SUPERADMIN_NAME, false));

      assertThat(service().authorizeSuperAdmin(USER_ID)).isFalse();
    }
  }

  @Nested
  class Authorize {
    @Test
    void withDirectUserGrant_shouldPass() {
      UUID folderId = model.addFolder();
      store.grantToUser(USER_ID, folderId, FOLDER_READ);

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(folderId))).isTrue();
    }

    @Test
    void withGrantThroughRole_shouldPass() {
      UUID folderId = model.addFolder();
      store.assign(USER_ID, REGULAR_ROLE);
      store.grantToRole(REGULAR_ROLE.id(), folderId, FOLDER_READ);

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(folderId))).isTrue();
    }

    @Test
    void withGrantOnParent_shouldPassForChild() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      store.grantToUser(USER_ID, folderId, FOLDER_ADMIN);

      assertThat(service().authorize(USER_ID, READ_DOCUMENT, document(documentId))).isTrue();
    }

    @Test
    void withGrantOnChild_shouldNotPassForParent() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      store.grantToUser(USER_ID, documentId, DOCUMENT_READ);

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(folderId))).isFalse();
    }

    @Test
    void withPermissionThatDoesNotAllowTheAction_shouldReturnFalse() {
      UUID folderId = model.addFolder();
      store.grantToUser(USER_ID, folderId, FOLDER_READ);

      assertThat(service().authorize(USER_ID, DELETE_FOLDER, folder(folderId))).isFalse();
    }

    @Test
    void withGrantOnAnotherResource_shouldReturnFalse() {
      UUID folderId = model.addFolder();
      store.grantToUser(USER_ID, model.addFolder(), FOLDER_READ);

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(folderId))).isFalse();
    }

    @Test
    void withNoGrant_shouldReturnFalse() {
      UUID folderId = model.addFolder();

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(folderId))).isFalse();
    }

    @Test
    void onResourceThatDoesNotExist_shouldReturnFalse() {
      UUID missing = UUID.randomUUID();
      store.grantToUser(USER_ID, missing, FOLDER_READ);

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(missing))).isFalse();
    }

    @Test
    void withAllOf_shouldNeedEveryPart() {
      UUID folderId = model.addFolder();
      UUID first = model.addDocument(folderId);
      UUID second = model.addDocument(folderId);
      UUID bundleId = model.addBundle(first, second);
      store.grantToUser(USER_ID, bundleId, BUNDLE_READ);
      store.grantToUser(USER_ID, first, DOCUMENT_READ);

      assertThat(service().authorize(USER_ID, READ_BUNDLE, bundle(bundleId))).isFalse();

      store.grantToUser(USER_ID, second, DOCUMENT_READ);

      assertThat(service().authorize(USER_ID, READ_BUNDLE, bundle(bundleId))).isTrue();
    }

    @Test
    void withAllOf_shouldNotBeSatisfiedByTheOtherPartsAlone() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      UUID bundleId = model.addBundle(documentId);
      store.grantToUser(USER_ID, folderId, FOLDER_READ);

      assertThat(service().authorize(USER_ID, READ_BUNDLE, bundle(bundleId))).isFalse();
    }

    @Test
    void withSuperAdminRole_shouldBypassResolution() {
      store.assignSuperAdmin(USER_ID);

      assertThat(service().authorize(USER_ID, READ_FOLDER, folder(UUID.randomUUID()))).isTrue();
      assertThat(model.calls()).isEmpty();
    }

    @Test
    void withUnregisteredAction_shouldThrow() {
      Action unregistered = new Action("Rename", TestAuthorizationModel.FOLDER);

      assertThatThrownBy(
              () -> service().authorize(USER_ID, unregistered, folder(model.addFolder())))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withResourceOfAnotherType_shouldThrowWithoutResolving() {
      UUID folderId = model.addFolder();
      store.grantToUser(USER_ID, folderId, FOLDER_READ);

      assertThatThrownBy(() -> service().authorize(USER_ID, READ_FOLDER, document(folderId)))
          .isInstanceOf(IllegalArgumentException.class);
      assertThat(model.calls()).isEmpty();
    }

    @Test
    void withRepositoryFailure_shouldPropagate() {
      UUID folderId = model.addFolder();
      store.failOnGrantLookup =
          new AnalyticsException(AnalyticsErrorCode.ANALYTICS_DB_TRANSACTION_CONFLICT);

      assertThatThrownBy(() -> service().authorize(USER_ID, READ_FOLDER, folder(folderId)))
          .isSameAs(store.failOnGrantLookup);
    }

    @Test
    void withCyclicRequirements_shouldThrow() {
      ResourceRef a = folder(UUID.randomUUID());
      ResourceRef b = folder(UUID.randomUUID());
      AuthorizationRegistry registry =
          AuthorizationRegistry.builder()
              .category(TestAuthorizationModel.CATEGORY)
              .resourceType(
                  TestAuthorizationModel.FOLDER,
                  (resources, action) -> {
                    Map<ResourceRef, Requirement> result = new HashMap<>();
                    for (ResourceRef resource : resources) {
                      ResourceRef other = resource.equals(a) ? b : a;
                      result.put(resource, Requirement.grantedOrCan(other, READ_FOLDER));
                    }
                    return result;
                  },
                  TestAuthorizationModel.NO_NAMES)
              .action(READ_FOLDER)
              .build();

      assertThatThrownBy(() -> service(registry).authorize(USER_ID, READ_FOLDER, a))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Cyclic");
    }
  }

  @Nested
  class FilterAuthorized {
    @Test
    void withEmptyList_shouldReturnEmpty() {
      assertThat(
              service().filterAuthorized(USER_ID, READ_FOLDER, List.<UUID>of(), id -> folder(id)))
          .isEmpty();
    }

    @Test
    void withSuperAdmin_shouldReturnAllItems() {
      store.assignSuperAdmin(USER_ID);
      List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID());

      assertThat(service().filterAuthorized(USER_ID, READ_FOLDER, ids, id -> folder(id)))
          .containsExactlyElementsOf(ids);
      assertThat(model.calls()).isEmpty();
    }

    @Test
    void shouldKeepOnlyAllowedItemsInOrder() {
      UUID allowedFolder = model.addFolder();
      UUID otherFolder = model.addFolder();
      UUID d1 = model.addDocument(allowedFolder);
      UUID d2 = model.addDocument(otherFolder);
      UUID d3 = model.addDocument(otherFolder);
      UUID d4 = model.addDocument(allowedFolder);
      store.grantToUser(USER_ID, allowedFolder, FOLDER_READ);
      store.grantToUser(USER_ID, d3, DOCUMENT_READ);

      assertThat(
              service()
                  .filterAuthorized(
                      USER_ID, READ_DOCUMENT, List.of(d1, d2, d3, d4), id -> document(id)))
          .containsExactly(d1, d3, d4);
    }

    @Test
    void shouldResolveEachLevelOnceAndSharedParentsOnce() {
      UUID folderId = model.addFolder();
      List<UUID> documents =
          List.of(
              model.addDocument(folderId),
              model.addDocument(folderId),
              model.addDocument(folderId));

      service().filterAuthorized(USER_ID, READ_DOCUMENT, documents, id -> document(id));

      assertThat(model.calls())
          .containsExactly(
              new ResolverCall(
                  READ_DOCUMENT,
                  Set.of(
                      document(documents.get(0)),
                      document(documents.get(1)),
                      document(documents.get(2)))),
              new ResolverCall(READ_FOLDER, Set.of(folder(folderId))));
    }

    @Test
    void withResourceOfAnotherType_shouldThrowWithoutResolving() {
      UUID folderId = model.addFolder();
      store.grantToUser(USER_ID, folderId, FOLDER_READ);

      assertThatThrownBy(
              () ->
                  service()
                      .filterAuthorized(
                          USER_ID, READ_FOLDER, List.of(folderId), id -> document(id)))
          .isInstanceOf(IllegalArgumentException.class);
      assertThat(model.calls()).isEmpty();
    }

    @Test
    void shouldReadGrantsOnce() {
      UUID folderId = model.addFolder();
      List<UUID> documents = List.of(model.addDocument(folderId), model.addDocument(folderId));

      service().filterAuthorized(USER_ID, READ_DOCUMENT, documents, id -> document(id));

      assertThat(store.grantLookups).isEqualTo(1);
    }
  }

  @Nested
  class GrantEvaluators {
    @Test
    void handledResource_shouldBeDecidedByTheEvaluatorAndNotByGrants() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      store.grantToUser(USER_ID, documentId, DOCUMENT_READ);
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(document(documentId)), false);

      assertThat(service(evaluator).authorize(USER_ID, READ_DOCUMENT, document(documentId)))
          .isFalse();
      assertThat(evaluator.checks).containsExactly(document(documentId));
    }

    @Test
    void handledResource_shouldPassWhenTheEvaluatorGrants() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(document(documentId)), true);

      assertThat(service(evaluator).authorize(USER_ID, READ_DOCUMENT, document(documentId)))
          .isTrue();
    }

    @Test
    void whenEvaluatorDenies_grantsOnTheParentShouldStillApply() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      store.grantToUser(USER_ID, folderId, FOLDER_READ);
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(document(documentId)), false);

      assertThat(service(evaluator).authorize(USER_ID, READ_DOCUMENT, document(documentId)))
          .isTrue();
    }

    @Test
    void evaluator_shouldBeCalledOnlyWhenEvaluationReachesIt() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      UUID bundleId = model.addBundle(documentId);
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(document(documentId)), true);

      assertThat(service(evaluator).authorize(USER_ID, READ_BUNDLE, bundle(bundleId))).isFalse();
      assertThat(evaluator.checks).isEmpty();
    }

    @Test
    void evaluatorResult_shouldBeReusedWithinOneFilter() {
      UUID folderId = model.addFolder();
      UUID documentId = model.addDocument(folderId);
      UUID b1 = model.addBundle(documentId);
      UUID b2 = model.addBundle(documentId);
      store.grantToUser(USER_ID, b1, BUNDLE_READ);
      store.grantToUser(USER_ID, b2, BUNDLE_READ);
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(document(documentId)), true);

      assertThat(
              service(evaluator)
                  .filterAuthorized(USER_ID, READ_BUNDLE, List.of(b1, b2), id -> bundle(id)))
          .containsExactly(b1, b2);
      assertThat(evaluator.checks).containsExactly(document(documentId));
    }

    @Test
    void evaluatorResult_shouldBeReusedWhenARequirementNamesTheGrantTwice() {
      ResourceRef target = folder(UUID.randomUUID());
      ResourceRef a = folder(UUID.randomUUID());
      ResourceRef b = folder(UUID.randomUUID());
      AuthorizationRegistry registry =
          AuthorizationRegistry.builder()
              .category(TestAuthorizationModel.CATEGORY)
              .resourceType(
                  TestAuthorizationModel.FOLDER,
                  (resources, action) ->
                      resources.contains(target)
                          ? Map.of(
                              target,
                              Requirement.anyOf(
                                  Requirement.allOf(
                                      Requirement.granted(), Requirement.can(a, READ_FOLDER)),
                                  Requirement.allOf(
                                      Requirement.granted(), Requirement.can(b, READ_FOLDER))))
                          : Map.of(),
                  TestAuthorizationModel.NO_NAMES)
              .action(READ_FOLDER)
              .build();
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(target), true);

      assertThat(service(registry, evaluator).authorize(USER_ID, READ_FOLDER, target)).isFalse();
      assertThat(evaluator.checks).containsExactly(target);
    }

    @Test
    void firstEvaluatorThatHandlesAResource_shouldDecide() {
      UUID folderId = model.addFolder();
      FakeEvaluator first = new FakeEvaluator(Set.of(folder(folderId)), true);
      FakeEvaluator second = new FakeEvaluator(Set.of(folder(folderId)), false);

      assertThat(service(first, second).authorize(USER_ID, READ_FOLDER, folder(folderId))).isTrue();
      assertThat(second.checks).isEmpty();
    }

    @Test
    void evaluatorFailure_shouldPropagate() {
      UUID folderId = model.addFolder();
      AnalyticsException failure =
          new AnalyticsException(AnalyticsErrorCode.SCALARDB_BACKEND_TOKEN_EXPIRED);
      FakeEvaluator evaluator = new FakeEvaluator(Set.of(folder(folderId)), true);
      evaluator.failure = failure;

      assertThatThrownBy(() -> service(evaluator).authorize(USER_ID, READ_FOLDER, folder(folderId)))
          .isSameAs(failure);
    }

    @Test
    void isAclDelegated_shouldReflectWhetherAnEvaluatorHandlesTheResource() {
      ResourceRef handled = folder(UUID.randomUUID());
      ResourceRef other = folder(UUID.randomUUID());
      AuthorizationService service = service(new FakeEvaluator(Set.of(handled), true));

      assertThat(service.isAclDelegated(handled)).isTrue();
      assertThat(service.isAclDelegated(other)).isFalse();
      assertThat(service().isAclDelegated(handled)).isFalse();
    }
  }

  /** A grant evaluator that handles a fixed set of resources with a fixed answer. */
  private static final class FakeEvaluator implements GrantEvaluator {
    private final Set<ResourceRef> handled;
    private final boolean granted;
    private final List<ResourceRef> checks = new ArrayList<>();
    private @Nullable RuntimeException failure;

    private FakeEvaluator(Set<ResourceRef> handled, boolean granted) {
      this.handled = handled;
      this.granted = granted;
    }

    @Override
    public Set<ResourceRef> handledAmong(Set<ResourceRef> resources) {
      Set<ResourceRef> result = new HashSet<>(resources);
      result.retainAll(handled);
      return result;
    }

    @Override
    public boolean isGranted(UUID userId, ResourceRef resource, Action action) {
      if (failure != null) {
        throw failure;
      }
      checks.add(resource);
      return granted;
    }
  }

  /** In-memory roles, role assignments, and access control entries. */
  private static final class FakeStore
      implements RoleRepository<RepositoryTransactionContext>,
          RoleAssignmentRepository<RepositoryTransactionContext>,
          AccessControlEntryRepository<RepositoryTransactionContext> {
    private final List<Role> roles = new ArrayList<>(List.of(BuiltInRole.superadmin()));
    private final List<RoleAssignment> assignments = new ArrayList<>();
    private final List<AccessControlEntry> entries = new ArrayList<>();
    private int grantLookups;
    private @Nullable RuntimeException failOnGrantLookup;

    void assignSuperAdmin(UUID userId) {
      assignments.add(new RoleAssignment(userId, BuiltInRole.SUPERADMIN_ID));
    }

    void assign(UUID userId, Role role) {
      roles.add(role);
      assignments.add(new RoleAssignment(userId, role.id()));
    }

    void grantToUser(UUID userId, UUID resourceId, Permission permission) {
      entries.add(AccessControlEntry.create(GranteeType.USER, userId, resourceId, permission));
    }

    void grantToRole(UUID roleId, UUID resourceId, Permission permission) {
      entries.add(AccessControlEntry.create(GranteeType.ROLE, roleId, resourceId, permission));
    }

    @Override
    public List<AccessControlEntry> findByGrantee(
        RepositoryTransactionContext ctx, GranteeType granteeType, UUID granteeId) {
      if (failOnGrantLookup != null) {
        throw failOnGrantLookup;
      }
      if (granteeType == GranteeType.USER) {
        grantLookups++;
      }
      return entries.stream()
          .filter(e -> e.granteeType() == granteeType && e.granteeId().equals(granteeId))
          .toList();
    }

    @Override
    public List<RoleAssignment> findByUserId(RepositoryTransactionContext ctx, UUID userId) {
      return assignments.stream().filter(a -> a.userId().equals(userId)).toList();
    }

    @Override
    public Optional<Role> findByName(RepositoryTransactionContext ctx, String name) {
      // The last role of a name wins, so that a test can shadow the built-in role.
      Role found = null;
      for (Role role : roles) {
        if (role.name().equals(name)) {
          found = role;
        }
      }
      return Optional.ofNullable(found);
    }

    @Override
    public Optional<Role> findById(RepositoryTransactionContext ctx, UUID id) {
      return roles.stream().filter(r -> r.id().equals(id)).findFirst();
    }

    @Override
    public List<Role> findAll(RepositoryTransactionContext ctx) {
      return List.copyOf(roles);
    }

    @Override
    public void create(RepositoryTransactionContext ctx, Role role) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void deleteById(RepositoryTransactionContext ctx, UUID id) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void create(RepositoryTransactionContext ctx, RoleAssignment assignment) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void delete(RepositoryTransactionContext ctx, UUID userId, UUID roleId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void deleteByUserId(RepositoryTransactionContext ctx, UUID userId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void deleteByRoleId(RepositoryTransactionContext ctx, UUID roleId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<RoleAssignment> findByRoleId(RepositoryTransactionContext ctx, UUID roleId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void create(RepositoryTransactionContext ctx, AccessControlEntry entry) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void delete(
        RepositoryTransactionContext ctx,
        GranteeType granteeType,
        UUID granteeId,
        UUID resourceId,
        Permission permission) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void deleteByGrantee(
        RepositoryTransactionContext ctx, GranteeType granteeType, UUID granteeId) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void deleteByResourceId(RepositoryTransactionContext ctx, UUID resourceId) {
      throw new UnsupportedOperationException();
    }
  }

  /** Runs the function directly, with a new context. */
  private static final class PassthroughTransactionManager
      implements RepositoryTransactionManager<RepositoryTransactionContext> {
    @Override
    public <R extends @Nullable Object, E extends Throwable> R withTransaction(
        ThrowableFunction<RepositoryTransactionContext, R, E> f) throws E {
      return f.apply(new RepositoryTransactionContext() {});
    }

    @Override
    public RepositoryTransactionContext single() {
      return new RepositoryTransactionContext() {};
    }
  }
}
