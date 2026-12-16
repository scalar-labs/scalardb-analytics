/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.auth;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_NAMESPACE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_TABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.scalar.db.analytics.api.auth.PasswordBackendType;
import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.api.model.Table;
import com.scalar.db.analytics.api.model.TableInfo;
import com.scalar.db.analytics.api.model.datasource.provider.DynamoDbProvider;
import com.scalar.db.analytics.api.model.datasource.provider.ScalarDbProvider;
import com.scalar.db.analytics.auth.authn.BackendAuthResult;
import com.scalar.db.analytics.auth.authn.BackendTokenStore;
import com.scalar.db.analytics.auth.authn.PasswordIdentity;
import com.scalar.db.analytics.auth.authn.PasswordIdentityRepository;
import com.scalar.db.analytics.auth.authz.Action;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.auth.authz.ScalarDbPrivilegeClient;
import com.scalar.db.analytics.lib.functional.ThrowableFunction;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScalarDbGrantEvaluatorTest {
  @Mock private DataSourceRepository<RepositoryTransactionContext> dataSourceRepository;
  @Mock private NamespaceRepository<RepositoryTransactionContext> namespaceRepository;
  @Mock private TableRepository<RepositoryTransactionContext> tableRepository;
  @Mock private PasswordIdentityRepository<RepositoryTransactionContext> passwordIdentityRepository;
  @Mock private RepositoryTransactionManager<RepositoryTransactionContext> txManager;
  @Mock private ScalarDbPrivilegeClient privilegeClient;
  @Mock private BackendTokenStore backendTokenStore;

  private ScalarDbGrantEvaluator<RepositoryTransactionContext> evaluator;

  private static final UUID USER_ID = UUID.randomUUID();
  private static final UUID CATALOG_ID = UUID.randomUUID();
  private static final String SCALARDB_USERNAME = "alice";
  private static final String NAMESPACE_NAME = "my_namespace";
  private static final String TABLE_NAME = "my_table";
  private static final String BACKEND_TOKEN = "backend-auth-token";

  private static final DataSource SCALARDB_DATA_SOURCE =
      new DataSource(
          UUID.randomUUID(),
          CATALOG_ID,
          "scalardb_ds",
          ScalarDbProvider.builder()
              .configs(Collections.singletonMap("scalar.db.storage", "cassandra"))
              .build());
  private static final DataSource DYNAMODB_DATA_SOURCE =
      new DataSource(
          UUID.randomUUID(),
          CATALOG_ID,
          "dynamodb_ds",
          DynamoDbProvider.builder().region("us-east-1").build());

  private static final Namespace NAMESPACE =
      new Namespace(UUID.randomUUID(), SCALARDB_DATA_SOURCE.getId(), List.of(NAMESPACE_NAME));
  private static final Table TABLE =
      new Table(new TableInfo(UUID.randomUUID(), NAMESPACE.getId(), TABLE_NAME));
  private static final Namespace DYNAMODB_NAMESPACE =
      new Namespace(UUID.randomUUID(), DYNAMODB_DATA_SOURCE.getId(), List.of("other"));

  private static final ResourceRef NAMESPACE_REF =
      PhysicalCatalogResourceType.NAMESPACE.ref(NAMESPACE.getId());
  private static final ResourceRef TABLE_REF =
      PhysicalCatalogResourceType.TABLE.ref(TABLE.getInfo().getId());

  private static final PasswordIdentity SCALARDB_IDENTITY =
      new PasswordIdentity(
          UUID.randomUUID(), USER_ID, PasswordBackendType.SCALARDB_CLUSTER, SCALARDB_USERNAME);
  private static final PasswordIdentity INTERNAL_IDENTITY =
      new PasswordIdentity(
          UUID.randomUUID(), USER_ID, PasswordBackendType.INTERNAL, "internal-user");

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() throws Exception {
    evaluator =
        new ScalarDbGrantEvaluator<>(
            dataSourceRepository,
            namespaceRepository,
            tableRepository,
            passwordIdentityRepository,
            txManager,
            privilegeClient,
            backendTokenStore);
    lenient()
        .when(txManager.withTransaction(any()))
        .thenAnswer(
            invocation ->
                ((ThrowableFunction<RepositoryTransactionContext, Object, Throwable>)
                        invocation.getArgument(0))
                    .apply(mock(RepositoryTransactionContext.class)));
    lenient().when(namespaceRepository.findById(any(), any())).thenReturn(Optional.empty());
    lenient().when(tableRepository.findById(any(), any())).thenReturn(Optional.empty());
    lenient().when(dataSourceRepository.findById(any(), any())).thenReturn(Optional.empty());
    lenient()
        .when(namespaceRepository.findById(any(), eq(NAMESPACE.getId())))
        .thenReturn(Optional.of(NAMESPACE));
    lenient()
        .when(namespaceRepository.findById(any(), eq(DYNAMODB_NAMESPACE.getId())))
        .thenReturn(Optional.of(DYNAMODB_NAMESPACE));
    lenient()
        .when(tableRepository.findById(any(), eq(TABLE.getInfo().getId())))
        .thenReturn(Optional.of(TABLE));
    lenient()
        .when(dataSourceRepository.findById(any(), eq(SCALARDB_DATA_SOURCE.getId())))
        .thenReturn(Optional.of(SCALARDB_DATA_SOURCE));
    lenient()
        .when(dataSourceRepository.findById(any(), eq(DYNAMODB_DATA_SOURCE.getId())))
        .thenReturn(Optional.of(DYNAMODB_DATA_SOURCE));
    lenient()
        .when(tableRepository.findByIds(any(), any()))
        .thenAnswer(inv -> among(inv.getArgument(1), List.of(TABLE), t -> t.getInfo().getId()));
    lenient()
        .when(namespaceRepository.findByIds(any(), any()))
        .thenAnswer(
            inv ->
                among(
                    inv.getArgument(1), List.of(NAMESPACE, DYNAMODB_NAMESPACE), Namespace::getId));
    lenient()
        .when(dataSourceRepository.findByIds(any(), any()))
        .thenAnswer(
            inv ->
                among(
                    inv.getArgument(1),
                    List.of(SCALARDB_DATA_SOURCE, DYNAMODB_DATA_SOURCE),
                    DataSource::getId));
  }

  private static <E> List<E> among(Set<UUID> ids, List<E> entities, Function<E, UUID> idOf) {
    return entities.stream().filter(e -> ids.contains(idOf.apply(e))).toList();
  }

  private void stubScalarDbUser() {
    when(passwordIdentityRepository.findByUserId(any(), eq(USER_ID)))
        .thenReturn(List.of(SCALARDB_IDENTITY));
    when(backendTokenStore.get(USER_ID))
        .thenReturn(Optional.of(new BackendAuthResult(SCALARDB_USERNAME, BACKEND_TOKEN)));
  }

  // --- Which resources are handled ---

  @Test
  void handledAmong_shouldBeTheNamespacesAndTablesOfScalarDbDataSources() {
    ResourceRef dynamoDbNamespace =
        PhysicalCatalogResourceType.NAMESPACE.ref(DYNAMODB_NAMESPACE.getId());
    ResourceRef dataSource =
        PhysicalCatalogResourceType.DATA_SOURCE.ref(SCALARDB_DATA_SOURCE.getId());
    ResourceRef catalog = PhysicalCatalogResourceType.CATALOG.ref(CATALOG_ID);
    ResourceRef missingTable = PhysicalCatalogResourceType.TABLE.ref(UUID.randomUUID());

    Set<ResourceRef> handled =
        evaluator.handledAmong(
            Set.of(NAMESPACE_REF, TABLE_REF, dynamoDbNamespace, dataSource, catalog, missingTable));

    assertThat(handled).containsExactlyInAnyOrder(NAMESPACE_REF, TABLE_REF);
  }

  @Test
  void handledAmong_shouldLookUpEachTypeOnce() {
    evaluator.handledAmong(Set.of(NAMESPACE_REF, TABLE_REF));

    verify(tableRepository).findByIds(any(), eq(Set.of(TABLE.getInfo().getId())));
    verify(namespaceRepository).findByIds(any(), eq(Set.of(NAMESPACE.getId())));
    verify(dataSourceRepository).findByIds(any(), eq(Set.of(SCALARDB_DATA_SOURCE.getId())));
    verify(tableRepository, never()).findById(any(), any());
    verify(namespaceRepository, never()).findById(any(), any());
  }

  @Test
  void handledAmong_withoutNamespacesOrTables_shouldNotLookUpAnything() {
    assertThat(evaluator.handledAmong(Set.of(PhysicalCatalogResourceType.CATALOG.ref(CATALOG_ID))))
        .isEmpty();
    verify(txManager, never()).withTransaction(any());
  }

  // --- Privilege checks ---

  @Test
  void isGranted_onNamespace_shouldFollowTheSelectPrivilege() {
    stubScalarDbUser();
    when(privilegeClient.hasSelectPrivilege(BACKEND_TOKEN, SCALARDB_USERNAME, NAMESPACE_NAME, null))
        .thenReturn(true, false);

    assertThat(evaluator.isGranted(USER_ID, NAMESPACE_REF, GET_NAMESPACE)).isTrue();
    assertThat(evaluator.isGranted(USER_ID, NAMESPACE_REF, GET_NAMESPACE)).isFalse();
  }

  @Test
  void isGranted_onTable_shouldFollowTheSelectPrivilege() {
    stubScalarDbUser();
    when(privilegeClient.hasSelectPrivilege(
            BACKEND_TOKEN, SCALARDB_USERNAME, NAMESPACE_NAME, TABLE_NAME))
        .thenReturn(true, false);

    assertThat(evaluator.isGranted(USER_ID, TABLE_REF, GET_TABLE)).isTrue();
    assertThat(evaluator.isGranted(USER_ID, TABLE_REF, GET_TABLE)).isFalse();
  }

  @Test
  void isGranted_withoutScalarDbIdentity_shouldDeny() {
    when(passwordIdentityRepository.findByUserId(any(), eq(USER_ID)))
        .thenReturn(List.of(INTERNAL_IDENTITY));

    assertThat(evaluator.isGranted(USER_ID, TABLE_REF, GET_TABLE)).isFalse();
    verify(privilegeClient, never()).hasSelectPrivilege(any(), any(), any(), any());
  }

  @Test
  void isGranted_onTableThatNoLongerExists_shouldDeny() {
    when(passwordIdentityRepository.findByUserId(any(), eq(USER_ID)))
        .thenReturn(List.of(SCALARDB_IDENTITY));

    assertThat(
            evaluator.isGranted(
                USER_ID, PhysicalCatalogResourceType.TABLE.ref(UUID.randomUUID()), GET_TABLE))
        .isFalse();
    verify(privilegeClient, never()).hasSelectPrivilege(any(), any(), any(), any());
  }

  @Test
  void everyActionOnNamespacesAndTables_shouldBeMappedToTheSelectPrivilege() {
    stubScalarDbUser();
    when(privilegeClient.hasSelectPrivilege(any(), any(), any(), any())).thenReturn(true);

    for (Action action : PhysicalCatalogActions.ALL) {
      if (action.resourceType().equals(PhysicalCatalogResourceType.NAMESPACE.resourceType())) {
        assertThat(evaluator.isGranted(USER_ID, NAMESPACE_REF, action)).as(action.name()).isTrue();
      } else if (action.resourceType().equals(PhysicalCatalogResourceType.TABLE.resourceType())) {
        assertThat(evaluator.isGranted(USER_ID, TABLE_REF, action)).as(action.name()).isTrue();
      }
    }
  }

  @Test
  void isGranted_withActionWithoutPrivilegeMapping_shouldThrow() {
    ResourceRef dataSource =
        PhysicalCatalogResourceType.DATA_SOURCE.ref(SCALARDB_DATA_SOURCE.getId());

    assertThatThrownBy(() -> evaluator.isGranted(USER_ID, dataSource, GET_DATA_SOURCE))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // --- Backend token ---

  @Test
  void isGranted_withoutBackendToken_shouldThrowTokenExpired() {
    when(passwordIdentityRepository.findByUserId(any(), eq(USER_ID)))
        .thenReturn(List.of(SCALARDB_IDENTITY));
    when(backendTokenStore.get(USER_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> evaluator.isGranted(USER_ID, NAMESPACE_REF, GET_NAMESPACE))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            e ->
                assertThat(e.getErrorCode())
                    .isEqualTo(AnalyticsErrorCode.SCALARDB_BACKEND_TOKEN_EXPIRED));
    verify(privilegeClient, never()).hasSelectPrivilege(any(), any(), any(), any());
  }

  @Test
  void isGranted_withClientError_shouldPropagate() {
    stubScalarDbUser();
    when(privilegeClient.hasSelectPrivilege(BACKEND_TOKEN, SCALARDB_USERNAME, NAMESPACE_NAME, null))
        .thenThrow(
            new AnalyticsException(
                AnalyticsErrorCode.SCALARDB_PRIVILEGE_CHECK_FAILURE, new RuntimeException()));

    assertThatThrownBy(() -> evaluator.isGranted(USER_ID, NAMESPACE_REF, GET_NAMESPACE))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            e ->
                assertThat(e.getErrorCode())
                    .isEqualTo(AnalyticsErrorCode.SCALARDB_PRIVILEGE_CHECK_FAILURE));
    verify(backendTokenStore, never()).remove(USER_ID);
  }

  @Test
  void isGranted_withExpiredBackendToken_shouldForgetTheTokenAndThrow() {
    stubScalarDbUser();
    when(privilegeClient.hasSelectPrivilege(BACKEND_TOKEN, SCALARDB_USERNAME, NAMESPACE_NAME, null))
        .thenThrow(
            new AnalyticsException(
                AnalyticsErrorCode.SCALARDB_BACKEND_TOKEN_EXPIRED,
                new StatusRuntimeException(Status.UNAUTHENTICATED)));

    assertThatThrownBy(() -> evaluator.isGranted(USER_ID, NAMESPACE_REF, GET_NAMESPACE))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            e ->
                assertThat(e.getErrorCode())
                    .isEqualTo(AnalyticsErrorCode.SCALARDB_BACKEND_TOKEN_EXPIRED));
    verify(backendTokenStore).remove(USER_ID);
  }
}
