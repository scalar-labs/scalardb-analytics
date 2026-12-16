/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static com.scalar.db.analytics.physicalcatalog.PhysicalCatalogActions.MANAGE_PERMISSIONS;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.auth.AuthUserRepository;
import com.scalar.db.analytics.auth.authz.AccessControlEntry;
import com.scalar.db.analytics.auth.authz.AccessControlEntryRepository;
import com.scalar.db.analytics.auth.authz.AuthorizationService;
import com.scalar.db.analytics.auth.authz.EffectivePermission;
import com.scalar.db.analytics.auth.authz.GranteeType;
import com.scalar.db.analytics.auth.authz.Permission;
import com.scalar.db.analytics.auth.authz.PermissionSource;
import com.scalar.db.analytics.auth.authz.ResourceNames;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.auth.authz.Role;
import com.scalar.db.analytics.auth.authz.RoleAssignment;
import com.scalar.db.analytics.auth.authz.RoleAssignmentRepository;
import com.scalar.db.analytics.auth.authz.RoleRepository;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class PermissionUseCaseImpl<T extends RepositoryTransactionContext>
    implements PermissionUseCase {

  private final AccessControlEntryRepository<T> aceRepository;
  private final RoleRepository<T> roleRepository;
  private final RoleAssignmentRepository<T> roleAssignmentRepository;
  private final CatalogRepository<T> catalogRepository;
  private final DataSourceRepository<T> dataSourceRepository;
  private final NamespaceRepository<T> namespaceRepository;
  private final TableRepository<T> tableRepository;
  private final AuthUserRepository<T> authUserRepository;
  private final RepositoryTransactionManager<T> txManager;
  private final AuthorizationService authorizationService;

  public PermissionUseCaseImpl(
      AccessControlEntryRepository<T> aceRepository,
      RoleRepository<T> roleRepository,
      RoleAssignmentRepository<T> roleAssignmentRepository,
      CatalogRepository<T> catalogRepository,
      DataSourceRepository<T> dataSourceRepository,
      NamespaceRepository<T> namespaceRepository,
      TableRepository<T> tableRepository,
      AuthUserRepository<T> authUserRepository,
      RepositoryTransactionManager<T> txManager,
      AuthorizationService authorizationService) {
    this.aceRepository = aceRepository;
    this.roleRepository = roleRepository;
    this.roleAssignmentRepository = roleAssignmentRepository;
    this.catalogRepository = catalogRepository;
    this.dataSourceRepository = dataSourceRepository;
    this.namespaceRepository = namespaceRepository;
    this.tableRepository = tableRepository;
    this.authUserRepository = authUserRepository;
    this.txManager = txManager;
    this.authorizationService = authorizationService;
  }

  // --- Grant by name (per resource type) ---

  @Override
  public void grantCatalogPermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId = resolveCatalogResourceId(ctx, catalogName);
          doGrantPermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void grantDataSourcePermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName,
      String dataSourceName) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId = resolveDataSourceResourceId(ctx, catalogName, dataSourceName);
          doGrantPermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void grantNamespacePermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName,
      String dataSourceName,
      List<String> namespaceNames) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId =
              resolveNamespaceResourceId(ctx, catalogName, dataSourceName, namespaceNames);
          doGrantPermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void grantTablePermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName,
      String dataSourceName,
      List<String> namespaceNames,
      String tableName) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId =
              resolveTableResourceId(ctx, catalogName, dataSourceName, namespaceNames, tableName);
          doGrantPermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void grantPermissionById(
      UUID userId,
      GranteeType granteeType,
      UUID granteeId,
      Permission permission,
      UUID resourceId) {
    txManager.withTransaction(
        ctx -> {
          doGrantPermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  // --- Revoke by name (per resource type) ---

  @Override
  public void revokeCatalogPermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId = resolveCatalogResourceId(ctx, catalogName);
          doRevokePermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void revokeDataSourcePermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName,
      String dataSourceName) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId = resolveDataSourceResourceId(ctx, catalogName, dataSourceName);
          doRevokePermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void revokeNamespacePermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName,
      String dataSourceName,
      List<String> namespaceNames) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId =
              resolveNamespaceResourceId(ctx, catalogName, dataSourceName, namespaceNames);
          doRevokePermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void revokeTablePermission(
      UUID userId,
      GranteeType granteeType,
      String granteeName,
      Permission permission,
      String catalogName,
      String dataSourceName,
      List<String> namespaceNames,
      String tableName) {
    txManager.withTransaction(
        ctx -> {
          UUID granteeId = resolveGranteeId(ctx, granteeType, granteeName);
          UUID resourceId =
              resolveTableResourceId(ctx, catalogName, dataSourceName, namespaceNames, tableName);
          doRevokePermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  @Override
  public void revokePermissionById(
      UUID userId,
      GranteeType granteeType,
      UUID granteeId,
      Permission permission,
      UUID resourceId) {
    txManager.withTransaction(
        ctx -> {
          doRevokePermission(ctx, userId, granteeType, granteeId, permission, resourceId);
          return null;
        });
  }

  // --- List ---

  @Override
  public List<EffectivePermission> listPermissions(UUID userId, String username) {
    return txManager.withTransaction(
        ctx -> {
          UUID targetUserId =
              authUserRepository
                  .findByUsername(ctx, username)
                  .orElseThrow(
                      () ->
                          new AnalyticsException(
                              AnalyticsErrorCode.USER_NOT_FOUND, Map.of("username", username)))
                  .getUserId();
          return collectPermissionsForUser(ctx, userId, targetUserId);
        });
  }

  @Override
  public List<EffectivePermission> listPermissionsById(UUID userId, UUID targetUserId) {
    return txManager.withTransaction(ctx -> collectPermissionsForUser(ctx, userId, targetUserId));
  }

  @Override
  public List<EffectivePermission> listPermissionsForRole(UUID userId, String roleName) {
    return txManager.withTransaction(
        ctx -> {
          Role role =
              roleRepository
                  .findByName(ctx, roleName)
                  .orElseThrow(
                      () ->
                          new AnalyticsException(
                              AnalyticsErrorCode.ROLE_NOT_FOUND, Map.of("role_name", roleName)));
          return collectPermissionsForRole(ctx, userId, role.id());
        });
  }

  @Override
  public List<EffectivePermission> listPermissionsForRoleById(UUID userId, UUID roleId) {
    return txManager.withTransaction(
        ctx -> {
          // Validate the role exists; throws if not. The return value is intentionally
          // discarded (ACEs are looked up by role ID below).
          @SuppressWarnings("unused")
          Role unused =
              roleRepository
                  .findById(ctx, roleId)
                  .orElseThrow(
                      () ->
                          new AnalyticsException(
                              AnalyticsErrorCode.ROLE_NOT_FOUND,
                              Map.of("role_id", roleId.toString())));
          return collectPermissionsForRole(ctx, userId, roleId);
        });
  }

  // --- Internal helpers ---

  private void doGrantPermission(
      T ctx,
      UUID userId,
      GranteeType granteeType,
      UUID granteeId,
      Permission permission,
      UUID resourceId) {
    DataSource dataSource = resolveOwningDataSource(ctx, permission, resourceId);
    UUID catalogId = dataSource != null ? dataSource.getCatalogId() : resourceId;
    if (!authorizationService.authorize(
        userId, MANAGE_PERMISSIONS, PhysicalCatalogResourceType.CATALOG.ref(catalogId))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED, Map.of("user_id", userId.toString()));
    }
    // An ACE on a resource under ACL delegation would be stored but never evaluated, so the
    // grant would silently have no effect. Reject it instead.
    if (dataSource != null
        && authorizationService.isAclDelegated(
            new ResourceRef(permission.resourceType(), resourceId))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.RESOURCE_UNDER_ACL_DELEGATION,
          Map.of(
              "permission", permission.name(),
              "resource_id", resourceId.toString(),
              "data_source_name", dataSource.getName()));
    }
    aceRepository.create(
        ctx, AccessControlEntry.create(granteeType, granteeId, resourceId, permission));
  }

  private void doRevokePermission(
      T ctx,
      UUID userId,
      GranteeType granteeType,
      UUID granteeId,
      Permission permission,
      UUID resourceId) {
    UUID catalogId = resolveCatalogId(ctx, permission, resourceId);
    if (!authorizationService.authorize(
        userId, MANAGE_PERMISSIONS, PhysicalCatalogResourceType.CATALOG.ref(catalogId))) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED, Map.of("user_id", userId.toString()));
    }
    aceRepository.delete(ctx, granteeType, granteeId, resourceId, permission);
  }

  /**
   * Returns a role's directly-granted ACEs as effective permissions. Authorization (SUPERADMIN) is
   * verified before fetching. The caller owns the transaction context.
   */
  private List<EffectivePermission> collectPermissionsForRole(T ctx, UUID userId, UUID roleId) {
    if (!authorizationService.authorizeSuperAdmin(userId)) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED, Map.of("user_id", userId.toString()));
    }
    List<AccessControlEntry> roleAces = aceRepository.findByGrantee(ctx, GranteeType.ROLE, roleId);
    List<EffectivePermission> result = new ArrayList<>();
    for (AccessControlEntry ace : roleAces) {
      result.add(
          new EffectivePermission(
              ace.permission(), ace.resourceId(), PermissionSource.DIRECT, null, null));
    }
    return withResourceNames(ctx, result);
  }

  /**
   * Returns a user's effective permissions (direct ACEs + ACEs via role assignments). Authorization
   * (self-query or SUPERADMIN) is verified before fetching. The caller owns the transaction
   * context.
   */
  private List<EffectivePermission> collectPermissionsForUser(
      T ctx, UUID userId, UUID targetUserId) {
    if (!userId.equals(targetUserId) && !authorizationService.authorizeSuperAdmin(userId)) {
      throw new AnalyticsException(
          AnalyticsErrorCode.ACCESS_DENIED, Map.of("user_id", userId.toString()));
    }
    List<EffectivePermission> result = new ArrayList<>();

    List<AccessControlEntry> directAces =
        aceRepository.findByGrantee(ctx, GranteeType.USER, targetUserId);
    for (AccessControlEntry ace : directAces) {
      result.add(
          new EffectivePermission(
              ace.permission(), ace.resourceId(), PermissionSource.DIRECT, null, null));
    }

    // One read per role is deliberate, not an N+1 to batch away: together with the resource cache
    // in withResourceNames, it was the fastest option measured. ScalarDB SQL's WHERE can only
    // filter the FROM table, so a join version needs one query per resource type, each re-reading
    // the grantee's ACE partition. That sends about twice the backend statements (10 roles on
    // PostgreSQL: 98 here, 186 with joins) and was slower. Indexing grantee_id is not an option:
    // as the table's only partition-key column, it would turn every partition-key read into an
    // index read and break the grant duplicate check (DB-CORE-10003). See #64 and #65.
    List<RoleAssignment> assignments = roleAssignmentRepository.findByUserId(ctx, targetUserId);
    for (RoleAssignment assignment : assignments) {
      Role role =
          roleRepository
              .findById(ctx, assignment.roleId())
              .orElseThrow(
                  () -> new IllegalStateException("Role not found: " + assignment.roleId()));
      List<AccessControlEntry> roleAces =
          aceRepository.findByGrantee(ctx, GranteeType.ROLE, assignment.roleId());
      for (AccessControlEntry ace : roleAces) {
        result.add(
            new EffectivePermission(
                ace.permission(),
                ace.resourceId(),
                PermissionSource.VIA_ROLE,
                role.id(),
                role.name()));
      }
    }
    return withResourceNames(ctx, result);
  }

  /**
   * Returns the permissions with the names of their resources resolved, so that a caller can show a
   * permission the way it is granted rather than by resource ID. Each resource, including the
   * parents looked up on the way, is resolved once. A resource that can no longer be found is left
   * without names instead of failing the listing.
   *
   * <p>Resources are looked up one by one on purpose rather than joined; with the cache, this was
   * the fastest option measured. The cache does not save backend statements, since the transaction
   * snapshot already serves repeated Gets of the same key. It saves the app-side cost of each
   * ScalarDB SQL statement (about 0.2-0.4 ms), which made uncached lookups twice as slow. See the
   * comment in {@link #collectPermissionsForUser} and #64.
   */
  private List<EffectivePermission> withResourceNames(
      T ctx, List<EffectivePermission> permissions) {
    Map<UUID, Optional<ResourceNames>> cache = new HashMap<>();
    List<EffectivePermission> result = new ArrayList<>(permissions.size());
    for (EffectivePermission permission : permissions) {
      Optional<ResourceNames> names =
          resolveResourceNames(
              ctx, cache, physicalResourceType(permission.permission()), permission.resourceId());
      result.add(permission.withResourceNames(names.orElse(null)));
    }
    return result;
  }

  // Not Map.computeIfAbsent: resolving a resource resolves its parents through the same cache, and
  // HashMap rejects a modification from inside computeIfAbsent.
  private Optional<ResourceNames> resolveResourceNames(
      T ctx,
      Map<UUID, Optional<ResourceNames>> cache,
      PhysicalCatalogResourceType resourceType,
      UUID resourceId) {
    Optional<ResourceNames> cached = cache.get(resourceId);
    if (cached != null) {
      return cached;
    }
    Optional<ResourceNames> names = lookUpResourceNames(ctx, cache, resourceType, resourceId);
    cache.put(resourceId, names);
    return names;
  }

  private Optional<ResourceNames> lookUpResourceNames(
      T ctx,
      Map<UUID, Optional<ResourceNames>> cache,
      PhysicalCatalogResourceType resourceType,
      UUID resourceId) {
    return switch (resourceType) {
      case CATALOG ->
          catalogRepository
              .findById(ctx, resourceId)
              .map(c -> new ResourceNames(c.getName(), null, List.of(), null));
      case DATA_SOURCE ->
          dataSourceRepository
              .findById(ctx, resourceId)
              .flatMap(
                  ds ->
                      resolveResourceNames(
                              ctx, cache, PhysicalCatalogResourceType.CATALOG, ds.getCatalogId())
                          .map(
                              c ->
                                  new ResourceNames(
                                      c.catalogName(), ds.getName(), List.of(), null)));
      case NAMESPACE ->
          namespaceRepository
              .findById(ctx, resourceId)
              .flatMap(
                  ns ->
                      resolveResourceNames(
                              ctx,
                              cache,
                              PhysicalCatalogResourceType.DATA_SOURCE,
                              ns.getDataSourceId())
                          .map(
                              ds ->
                                  new ResourceNames(
                                      ds.catalogName(), ds.dataSourceName(), ns.getNames(), null)));
      case TABLE ->
          tableRepository
              .findById(ctx, resourceId)
              .flatMap(
                  table ->
                      resolveResourceNames(
                              ctx,
                              cache,
                              PhysicalCatalogResourceType.NAMESPACE,
                              table.getInfo().getNamespaceId())
                          .map(
                              ns ->
                                  new ResourceNames(
                                      ns.catalogName(),
                                      ns.dataSourceName(),
                                      ns.namespaceNames(),
                                      table.getInfo().getName())));
    };
  }

  // --- Name resolution helpers ---

  private UUID resolveGranteeId(T ctx, GranteeType granteeType, String granteeName) {
    return switch (granteeType) {
      case USER ->
          authUserRepository
              .findByUsername(ctx, granteeName)
              .orElseThrow(
                  () ->
                      new AnalyticsException(
                          AnalyticsErrorCode.USER_NOT_FOUND, Map.of("username", granteeName)))
              .getUserId();
      case ROLE ->
          roleRepository
              .findByName(ctx, granteeName)
              .orElseThrow(
                  () ->
                      new AnalyticsException(
                          AnalyticsErrorCode.ROLE_NOT_FOUND, Map.of("role_name", granteeName)))
              .id();
    };
  }

  private UUID resolveCatalogResourceId(T ctx, String catalogName) {
    return findCatalogByName(ctx, catalogName).getId();
  }

  private UUID resolveDataSourceResourceId(T ctx, String catalogName, String dataSourceName) {
    return findDataSourceByName(ctx, catalogName, dataSourceName).getId();
  }

  private UUID resolveNamespaceResourceId(
      T ctx, String catalogName, String dataSourceName, List<String> namespaceNames) {
    return findNamespaceByNames(ctx, catalogName, dataSourceName, namespaceNames).getId();
  }

  private UUID resolveTableResourceId(
      T ctx,
      String catalogName,
      String dataSourceName,
      List<String> namespaceNames,
      String tableName) {
    var namespace = findNamespaceByNames(ctx, catalogName, dataSourceName, namespaceNames);
    return tableRepository
        .findByNamespaceIdAndName(ctx, namespace.getId(), tableName)
        .orElseThrow(
            () ->
                new AnalyticsException(
                    AnalyticsErrorCode.TABLE_NOT_FOUND,
                    Map.of(
                        "catalog_name", catalogName,
                        "data_source_name", dataSourceName,
                        "namespace_name", String.join(".", namespaceNames),
                        "table_name", tableName)))
        .getInfo()
        .getId();
  }

  private Catalog findCatalogByName(T ctx, String catalogName) {
    return catalogRepository
        .findByName(ctx, catalogName)
        .orElseThrow(
            () ->
                new AnalyticsException(
                    AnalyticsErrorCode.CATALOG_NOT_FOUND, Map.of("catalog_name", catalogName)));
  }

  private DataSource findDataSourceByName(T ctx, String catalogName, String dataSourceName) {
    var catalog = findCatalogByName(ctx, catalogName);
    return dataSourceRepository
        .findByCatalogIdAndName(ctx, catalog.getId(), dataSourceName)
        .orElseThrow(
            () ->
                new AnalyticsException(
                    AnalyticsErrorCode.DATA_SOURCE_NOT_FOUND,
                    Map.of("catalog_name", catalogName, "data_source_name", dataSourceName)));
  }

  private Namespace findNamespaceByNames(
      T ctx, String catalogName, String dataSourceName, List<String> namespaceNames) {
    var dataSource = findDataSourceByName(ctx, catalogName, dataSourceName);
    return namespaceRepository
        .findByDataSourceIdAndNames(ctx, dataSource.getId(), namespaceNames)
        .orElseThrow(
            () ->
                new AnalyticsException(
                    AnalyticsErrorCode.NAMESPACE_NOT_FOUND,
                    Map.of(
                        "catalog_name", catalogName,
                        "data_source_name", dataSourceName,
                        "namespace_name", String.join(".", namespaceNames))));
  }

  private UUID resolveCatalogId(T ctx, Permission permission, UUID resourceId) {
    DataSource dataSource = resolveOwningDataSource(ctx, permission, resourceId);
    return dataSource != null ? dataSource.getCatalogId() : resourceId;
  }

  /**
   * Returns the data source that the resource of the permission belongs to, or the resource itself
   * for a data source permission. Returns null for a catalog permission, whose resource belongs to
   * no data source.
   */
  private @Nullable DataSource resolveOwningDataSource(
      T ctx, Permission permission, UUID resourceId) {
    return switch (physicalResourceType(permission)) {
      case CATALOG -> null;
      case DATA_SOURCE ->
          dataSourceRepository
              .findById(ctx, resourceId)
              .orElseThrow(
                  () ->
                      new AnalyticsException(
                          AnalyticsErrorCode.DATA_SOURCE_NOT_FOUND,
                          Map.of("data_source_id", resourceId.toString())));
      case NAMESPACE -> {
        var namespace =
            namespaceRepository
                .findById(ctx, resourceId)
                .orElseThrow(
                    () ->
                        new AnalyticsException(
                            AnalyticsErrorCode.NAMESPACE_NOT_FOUND,
                            Map.of("namespace_id", resourceId.toString())));
        yield findParentDataSource(ctx, namespace);
      }
      case TABLE -> {
        var table =
            tableRepository
                .findById(ctx, resourceId)
                .orElseThrow(
                    () ->
                        new AnalyticsException(
                            AnalyticsErrorCode.TABLE_NOT_FOUND,
                            Map.of("table_id", resourceId.toString())));
        UUID namespaceId = table.getInfo().getNamespaceId();
        // The parent of an existing entity is not caller input, so its absence is reported as an
        // integrity problem rather than as NOT_FOUND.
        var namespace =
            namespaceRepository
                .findById(ctx, namespaceId)
                .orElseThrow(
                    () ->
                        new AnalyticsException(
                            AnalyticsErrorCode.DATA_INCONSISTENCY,
                            Map.of(
                                "table_id",
                                resourceId.toString(),
                                "namespace_id",
                                namespaceId.toString())));
        yield findParentDataSource(ctx, namespace);
      }
    };
  }

  /** Returns the data source of an existing namespace, whose absence is an integrity problem. */
  private static PhysicalCatalogResourceType physicalResourceType(Permission permission) {
    return PhysicalCatalogResourceType.of(permission.resourceType())
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    "Not a physical catalog permission: " + permission.name()));
  }

  private DataSource findParentDataSource(T ctx, Namespace namespace) {
    return dataSourceRepository
        .findById(ctx, namespace.getDataSourceId())
        .orElseThrow(
            () ->
                new AnalyticsException(
                    AnalyticsErrorCode.DATA_INCONSISTENCY,
                    Map.of(
                        "namespace_id",
                        namespace.getId().toString(),
                        "data_source_id",
                        namespace.getDataSourceId().toString())));
  }
}
