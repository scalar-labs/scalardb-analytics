/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.auth;

import com.scalar.db.analytics.api.auth.PasswordBackendType;
import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.api.model.Table;
import com.scalar.db.analytics.api.model.datasource.provider.ScalarDbProvider;
import com.scalar.db.analytics.auth.authn.BackendAuthResult;
import com.scalar.db.analytics.auth.authn.BackendTokenStore;
import com.scalar.db.analytics.auth.authn.PasswordIdentity;
import com.scalar.db.analytics.auth.authn.PasswordIdentityRepository;
import com.scalar.db.analytics.auth.authz.Action;
import com.scalar.db.analytics.auth.authz.GrantEvaluator;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.auth.authz.ScalarDbPrivilegeClient;
import com.scalar.db.analytics.physicalcatalog.DataSourceRepository;
import com.scalar.db.analytics.physicalcatalog.NamespaceRepository;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType;
import com.scalar.db.analytics.physicalcatalog.TableRepository;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides the grants on the namespaces and tables of ScalarDB data sources by the user's ScalarDB
 * Cluster privileges: reading a namespace or a table needs the SELECT privilege on it. Analytics
 * access control entries are not evaluated for these resources.
 *
 * <p>A grant is denied when the user has no ScalarDB Cluster identity. An expired backend token is
 * reported as {@link AnalyticsErrorCode#SCALARDB_BACKEND_TOKEN_EXPIRED}.
 *
 * <p>Every action on a namespace or a table must have a privilege mapping here: an action added to
 * {@link PhysicalCatalogActions} for these types fails with {@link IllegalArgumentException} until
 * it is mapped.
 *
 * @param <T> the type of the transaction context
 */
public class ScalarDbGrantEvaluator<T extends RepositoryTransactionContext>
    implements GrantEvaluator {
  private static final Logger logger = LoggerFactory.getLogger(ScalarDbGrantEvaluator.class);

  private final DataSourceRepository<T> dataSourceRepository;
  private final NamespaceRepository<T> namespaceRepository;
  private final TableRepository<T> tableRepository;
  private final PasswordIdentityRepository<T> passwordIdentityRepository;
  private final RepositoryTransactionManager<T> txManager;
  private final ScalarDbPrivilegeClient privilegeClient;
  private final BackendTokenStore backendTokenStore;

  @SuppressFBWarnings("EI_EXPOSE_REP2")
  public ScalarDbGrantEvaluator(
      DataSourceRepository<T> dataSourceRepository,
      NamespaceRepository<T> namespaceRepository,
      TableRepository<T> tableRepository,
      PasswordIdentityRepository<T> passwordIdentityRepository,
      RepositoryTransactionManager<T> txManager,
      ScalarDbPrivilegeClient privilegeClient,
      BackendTokenStore backendTokenStore) {
    this.dataSourceRepository = dataSourceRepository;
    this.namespaceRepository = namespaceRepository;
    this.tableRepository = tableRepository;
    this.passwordIdentityRepository = passwordIdentityRepository;
    this.txManager = txManager;
    this.privilegeClient = privilegeClient;
    this.backendTokenStore = backendTokenStore;
  }

  /**
   * Returns the namespaces and tables among {@code resources} that belong to ScalarDB sources.
   * Reads the tables, then the namespaces, then the data sources, each with one lookup.
   */
  @Override
  public Set<ResourceRef> handledAmong(Set<ResourceRef> resources) {
    Set<UUID> tableIds = idsOf(resources, PhysicalCatalogResourceType.TABLE);
    Set<UUID> namespaceIds = idsOf(resources, PhysicalCatalogResourceType.NAMESPACE);
    if (tableIds.isEmpty() && namespaceIds.isEmpty()) {
      return Set.of();
    }
    return txManager.withTransaction(
        ctx -> {
          Map<UUID, UUID> namespaceOfTable = new HashMap<>();
          for (Table table : tableRepository.findByIds(ctx, tableIds)) {
            namespaceOfTable.put(table.getInfo().getId(), table.getInfo().getNamespaceId());
          }
          Set<UUID> allNamespaceIds = new HashSet<>(namespaceIds);
          allNamespaceIds.addAll(namespaceOfTable.values());
          Map<UUID, UUID> dataSourceOfNamespace = new HashMap<>();
          for (Namespace namespace : namespaceRepository.findByIds(ctx, allNamespaceIds)) {
            dataSourceOfNamespace.put(namespace.getId(), namespace.getDataSourceId());
          }
          Set<UUID> scalarDbDataSources = new HashSet<>();
          for (DataSource dataSource :
              dataSourceRepository.findByIds(ctx, Set.copyOf(dataSourceOfNamespace.values()))) {
            if (ScalarDbProvider.TYPE.equals(dataSource.getProvider().getType())) {
              scalarDbDataSources.add(dataSource.getId());
            }
          }
          Set<ResourceRef> handled = new HashSet<>();
          for (ResourceRef resource : resources) {
            @Nullable UUID namespaceId = null;
            if (isOf(resource, PhysicalCatalogResourceType.TABLE)) {
              namespaceId = namespaceOfTable.get(resource.resourceId());
            } else if (isOf(resource, PhysicalCatalogResourceType.NAMESPACE)) {
              namespaceId = resource.resourceId();
            }
            @Nullable UUID dataSourceId =
                namespaceId == null ? null : dataSourceOfNamespace.get(namespaceId);
            if (dataSourceId != null && scalarDbDataSources.contains(dataSourceId)) {
              handled.add(resource);
            }
          }
          return handled;
        });
  }

  private static boolean isOf(ResourceRef resource, PhysicalCatalogResourceType type) {
    return resource.resourceType().equals(type.resourceType());
  }

  private static Set<UUID> idsOf(Set<ResourceRef> resources, PhysicalCatalogResourceType type) {
    Set<UUID> ids = new HashSet<>();
    for (ResourceRef resource : resources) {
      if (isOf(resource, type)) {
        ids.add(resource.resourceId());
      }
    }
    return ids;
  }

  @Override
  public boolean isGranted(UUID userId, ResourceRef resource, Action action) {
    if (!action.equals(PhysicalCatalogActions.GET_NAMESPACE)
        && !action.equals(PhysicalCatalogActions.GET_TABLE)) {
      throw new IllegalArgumentException(
          "No ScalarDB Cluster privilege is mapped to action " + action.qualifiedName());
    }
    Optional<PrivilegeCheck> maybeCheck =
        txManager.withTransaction(
            ctx ->
                findScalarDbUsername(ctx, userId)
                    .flatMap(username -> privilegeCheck(ctx, username, resource)));
    if (maybeCheck.isEmpty()) {
      return false;
    }
    PrivilegeCheck check = maybeCheck.get();
    Optional<BackendAuthResult> authResult = backendTokenStore.get(userId);
    if (authResult.isEmpty() || authResult.get().backendToken() == null) {
      throw new AnalyticsException(AnalyticsErrorCode.SCALARDB_BACKEND_TOKEN_EXPIRED);
    }
    String backendToken = authResult.get().backendToken();
    boolean hasPrivilege;
    try {
      hasPrivilege =
          privilegeClient.hasSelectPrivilege(
              backendToken, check.username(), check.namespaceName(), check.tableName());
    } catch (AnalyticsException e) {
      if (e.getErrorCode() == AnalyticsErrorCode.SCALARDB_BACKEND_TOKEN_EXPIRED) {
        backendTokenStore.remove(userId);
      }
      throw e;
    }
    if (!hasPrivilege) {
      if (check.tableName() != null) {
        logger.warn(
            "ScalarDB privilege denied: user={}, namespace={}, table={}",
            check.username(),
            check.namespaceName(),
            check.tableName());
      } else {
        logger.warn(
            "ScalarDB privilege denied: user={}, namespace={}",
            check.username(),
            check.namespaceName());
      }
    }
    return hasPrivilege;
  }

  private Optional<String> findScalarDbUsername(T ctx, UUID userId) {
    List<PasswordIdentity> identities = passwordIdentityRepository.findByUserId(ctx, userId);
    return identities.stream()
        .filter(id -> id.backend() == PasswordBackendType.SCALARDB_CLUSTER)
        .map(PasswordIdentity::backendUserId)
        .findFirst();
  }

  private Optional<PrivilegeCheck> privilegeCheck(T ctx, String username, ResourceRef resource) {
    if (isOf(resource, PhysicalCatalogResourceType.NAMESPACE)) {
      return namespaceRepository
          .findById(ctx, resource.resourceId())
          .map(ns -> new PrivilegeCheck(username, ns.getNames().get(0), null));
    }
    if (isOf(resource, PhysicalCatalogResourceType.TABLE)) {
      return tableRepository
          .findById(ctx, resource.resourceId())
          .flatMap(
              table ->
                  namespaceRepository
                      .findById(ctx, table.getInfo().getNamespaceId())
                      .map(
                          ns ->
                              new PrivilegeCheck(
                                  username, ns.getNames().get(0), table.getInfo().getName())));
    }
    throw new IllegalArgumentException("Not a namespace or a table: " + resource);
  }

  private record PrivilegeCheck(
      String username, String namespaceName, @Nullable String tableName) {}
}
