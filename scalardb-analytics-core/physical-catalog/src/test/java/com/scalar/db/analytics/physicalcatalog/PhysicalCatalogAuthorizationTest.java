/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.DELETE_CATALOG;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.DELETE_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_CATALOG;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_NAMESPACE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.GET_TABLE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.MANAGE_PERMISSIONS;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.REGISTER_DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.CATALOG_ADMIN;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.CATALOG_READ;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.CATALOG_WRITE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.DATA_SOURCE_ADMIN;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.DATA_SOURCE_READ;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.NAMESPACE_READ;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission.TABLE_READ;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.CATALOG;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.DATA_SOURCE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.NAMESPACE;
import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType.TABLE;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.api.model.Table;
import com.scalar.db.analytics.api.model.TableInfo;
import com.scalar.db.analytics.api.model.datasource.provider.ScalarDbProvider;
import com.scalar.db.analytics.auth.authz.AccessControlEntry;
import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.Action;
import com.scalar.db.analytics.auth.authz.AuthorizationRegistry;
import com.scalar.db.analytics.auth.authz.AuthorizationServiceImpl;
import com.scalar.db.analytics.auth.authz.GranteeType;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.auth.authz.RoleAssignmentRepository;
import com.scalar.db.analytics.auth.authz.RoleRepository;
import com.scalar.db.analytics.lib.functional.ThrowableFunction;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Checks the physical catalog resolvers with the authorization service against the permission
 * requirements that the use cases built before actions were introduced: for every action and every
 * single grant on the resource or one of its ancestors, the decision is the same.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PhysicalCatalogAuthorizationTest {
  private static final UUID USER_ID = UUID.randomUUID();

  private static final Catalog CATALOG_ENTITY = Catalog.of(UUID.randomUUID(), "catalog");
  private static final DataSource DATA_SOURCE_ENTITY =
      new DataSource(
          UUID.randomUUID(),
          CATALOG_ENTITY.getId(),
          "ds",
          ScalarDbProvider.builder()
              .configs(Collections.singletonMap("scalar.db.storage", "cassandra"))
              .build());
  private static final Namespace NAMESPACE_ENTITY =
      new Namespace(UUID.randomUUID(), DATA_SOURCE_ENTITY.getId(), List.of("ns"));
  private static final Table TABLE_ENTITY =
      new Table(new TableInfo(UUID.randomUUID(), NAMESPACE_ENTITY.getId(), "tbl"));

  private static final ResourceRef CATALOG_REF = CATALOG.ref(CATALOG_ENTITY.getId());
  private static final ResourceRef DATA_SOURCE_REF = DATA_SOURCE.ref(DATA_SOURCE_ENTITY.getId());
  private static final ResourceRef NAMESPACE_REF = NAMESPACE.ref(NAMESPACE_ENTITY.getId());
  private static final ResourceRef TABLE_REF = TABLE.ref(TABLE_ENTITY.getInfo().getId());

  /**
   * The permission requirements that the use cases built before actions were introduced: the
   * permissions that satisfy each action, on the resource and on each of its ancestors.
   */
  private static final Map<Action, Map<ResourceRef, Set<PhysicalCatalogPermission>>> LEGACY =
      Map.of(
          GET_CATALOG, Map.of(CATALOG_REF, Set.of(CATALOG_READ, CATALOG_ADMIN)),
          DELETE_CATALOG, Map.of(CATALOG_REF, Set.of(CATALOG_ADMIN)),
          REGISTER_DATA_SOURCE, Map.of(CATALOG_REF, Set.of(CATALOG_WRITE, CATALOG_ADMIN)),
          MANAGE_PERMISSIONS, Map.of(CATALOG_REF, Set.of(CATALOG_ADMIN)),
          GET_DATA_SOURCE,
              Map.of(
                  DATA_SOURCE_REF, Set.of(DATA_SOURCE_READ, DATA_SOURCE_ADMIN),
                  CATALOG_REF, Set.of(CATALOG_READ, CATALOG_ADMIN)),
          DELETE_DATA_SOURCE,
              Map.of(
                  DATA_SOURCE_REF, Set.of(DATA_SOURCE_ADMIN),
                  CATALOG_REF, Set.of(CATALOG_ADMIN)),
          GET_NAMESPACE,
              Map.of(
                  NAMESPACE_REF, Set.of(NAMESPACE_READ),
                  DATA_SOURCE_REF, Set.of(DATA_SOURCE_READ, DATA_SOURCE_ADMIN),
                  CATALOG_REF, Set.of(CATALOG_READ, CATALOG_ADMIN)),
          GET_TABLE,
              Map.of(
                  TABLE_REF, Set.of(TABLE_READ),
                  NAMESPACE_REF, Set.of(NAMESPACE_READ),
                  DATA_SOURCE_REF, Set.of(DATA_SOURCE_READ, DATA_SOURCE_ADMIN),
                  CATALOG_REF, Set.of(CATALOG_READ, CATALOG_ADMIN)));

  private static final Map<Action, ResourceRef> TARGETS =
      Map.of(
          GET_CATALOG, CATALOG_REF,
          DELETE_CATALOG, CATALOG_REF,
          REGISTER_DATA_SOURCE, CATALOG_REF,
          MANAGE_PERMISSIONS, CATALOG_REF,
          GET_DATA_SOURCE, DATA_SOURCE_REF,
          DELETE_DATA_SOURCE, DATA_SOURCE_REF,
          GET_NAMESPACE, NAMESPACE_REF,
          GET_TABLE, TABLE_REF);

  @Mock private CatalogRepository<RepositoryTransactionContext> catalogRepository;
  @Mock private DataSourceRepository<RepositoryTransactionContext> dataSourceRepository;
  @Mock private NamespaceRepository<RepositoryTransactionContext> namespaceRepository;
  @Mock private TableRepository<RepositoryTransactionContext> tableRepository;
  @Mock private RoleRepository<RepositoryTransactionContext> roleRepository;
  @Mock private RoleAssignmentRepository<RepositoryTransactionContext> roleAssignmentRepository;
  @Mock private AccessControlEntryRepository<RepositoryTransactionContext> aceRepository;
  @Mock private RepositoryTransactionManager<RepositoryTransactionContext> txManager;

  private final List<AccessControlEntry> userEntries = new ArrayList<>();
  private AuthorizationServiceImpl<RepositoryTransactionContext> service;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() throws Exception {
    when(txManager.withTransaction(any()))
        .thenAnswer(
            invocation ->
                ((ThrowableFunction<RepositoryTransactionContext, Object, Throwable>)
                        invocation.getArgument(0))
                    .apply(mock(RepositoryTransactionContext.class)));
    when(catalogRepository.findByIds(any(), any()))
        .thenAnswer(
            invocation -> existing(invocation.getArgument(1), CATALOG_ENTITY, Catalog::getId));
    when(dataSourceRepository.findByIds(any(), any()))
        .thenAnswer(
            invocation ->
                existing(invocation.getArgument(1), DATA_SOURCE_ENTITY, DataSource::getId));
    when(namespaceRepository.findByIds(any(), any()))
        .thenAnswer(
            invocation -> existing(invocation.getArgument(1), NAMESPACE_ENTITY, Namespace::getId));
    when(tableRepository.findByIds(any(), any()))
        .thenAnswer(
            invocation ->
                existing(invocation.getArgument(1), TABLE_ENTITY, t -> t.getInfo().getId()));
    when(roleRepository.findByName(any(), any())).thenReturn(Optional.empty());
    when(roleAssignmentRepository.findByUserId(any(), any())).thenReturn(List.of());
    when(aceRepository.findByGrantee(any(), eq(GranteeType.USER), eq(USER_ID)))
        .thenReturn(userEntries);

    AuthorizationRegistry registry =
        new PhysicalCatalogRequirementResolvers<>(
                catalogRepository,
                dataSourceRepository,
                namespaceRepository,
                tableRepository,
                txManager)
            .registerTo(AuthorizationRegistry.builder())
            .build();
    service =
        new AuthorizationServiceImpl<>(
            registry,
            roleRepository,
            roleAssignmentRepository,
            aceRepository,
            txManager,
            List.of());
  }

  private static ResourceRef target(Action action) {
    return requireNonNull(TARGETS.get(action));
  }

  /** Returns the one existing entity of a type if its ID is among {@code ids}. */
  private static <E> List<E> existing(Set<UUID> ids, E entity, Function<E, UUID> idOf) {
    return ids.contains(idOf.apply(entity)) ? List.of(entity) : List.of();
  }

  static Stream<Arguments> singleGrants() {
    List<Arguments> arguments = new ArrayList<>();
    List<ResourceRef> resources = List.of(CATALOG_REF, DATA_SOURCE_REF, NAMESPACE_REF, TABLE_REF);
    for (Action action : PhysicalCatalogActions.ALL) {
      for (ResourceRef resource : resources) {
        for (PhysicalCatalogPermission permission : PhysicalCatalogPermission.values()) {
          if (!permission.permission().resourceType().equals(resource.resourceType())) {
            continue;
          }
          boolean expected =
              requireNonNull(LEGACY.get(action))
                  .getOrDefault(resource, Set.of())
                  .contains(permission);
          arguments.add(Arguments.of(action.name(), resource, permission, expected));
        }
      }
    }
    return arguments.stream();
  }

  @ParameterizedTest(name = "{0} with {2} on {1} -> {3}")
  @MethodSource("singleGrants")
  void singleGrant_shouldDecideAsTheLegacyRequirements(
      String actionName,
      ResourceRef grantedOn,
      PhysicalCatalogPermission permission,
      boolean expected) {
    Action action =
        PhysicalCatalogActions.ALL.stream()
            .filter(a -> a.name().equals(actionName))
            .findFirst()
            .orElseThrow();
    userEntries.add(
        AccessControlEntry.create(
            GranteeType.USER, USER_ID, grantedOn.resourceId(), permission.permission()));

    assertThat(service.authorize(USER_ID, action, target(action))).isEqualTo(expected);
  }

  @Test
  void everyActionWithoutGrants_shouldBeDenied() {
    for (Action action : PhysicalCatalogActions.ALL) {
      assertThat(service.authorize(USER_ID, action, target(action))).as(action.name()).isFalse();
    }
  }

  @Test
  void grantOnAnotherCatalog_shouldNotAllowReadingTheTable() {
    userEntries.add(
        AccessControlEntry.create(
            GranteeType.USER, USER_ID, UUID.randomUUID(), CATALOG_ADMIN.permission()));

    assertThat(service.authorize(USER_ID, GET_TABLE, TABLE_REF)).isFalse();
  }

  @Test
  void tableThatDoesNotExist_shouldBeDeniedEvenWithCatalogAdmin() {
    userEntries.add(
        AccessControlEntry.create(
            GranteeType.USER, USER_ID, CATALOG_ENTITY.getId(), CATALOG_ADMIN.permission()));

    assertThat(service.authorize(USER_ID, GET_TABLE, TABLE.ref(UUID.randomUUID()))).isFalse();
  }
}
