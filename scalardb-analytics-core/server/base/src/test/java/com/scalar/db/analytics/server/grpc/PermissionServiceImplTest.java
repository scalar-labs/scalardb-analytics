/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.scalar.db.analytics.auth.authz.EffectivePermission;
import com.scalar.db.analytics.auth.authz.GranteeType;
import com.scalar.db.analytics.auth.authz.PermissionSource;
import com.scalar.db.analytics.auth.authz.ResourcePath;
import com.scalar.db.analytics.grpc.generated.auth.v1.GrantCatalogPermissionRequest;
import com.scalar.db.analytics.grpc.generated.auth.v1.GrantDataSourcePermissionRequest;
import com.scalar.db.analytics.grpc.generated.auth.v1.ListPermissionsRequest;
import com.scalar.db.analytics.grpc.generated.auth.v1.ListPermissionsResponse;
import com.scalar.db.analytics.grpc.generated.auth.v1.PermissionServiceGrpc;
import com.scalar.db.analytics.grpc.generated.auth.v1.PermissionType;
import com.scalar.db.analytics.grpc.generated.auth.v1.RevokeCatalogPermissionRequest;
import com.scalar.db.analytics.physicalcatalog.PermissionUseCase;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogResourceType;
import io.grpc.Channel;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PermissionServiceImplTest {
  private static final UUID USER_ID = UUID.randomUUID();
  private PermissionUseCase useCase;
  private PermissionServiceGrpc.PermissionServiceBlockingStub stub;

  @BeforeEach
  void setUp() throws IOException {
    useCase = mock(PermissionUseCase.class);
    PermissionServiceImpl service = new PermissionServiceImpl(useCase);

    String serverName = InProcessServerBuilder.generateName();
    InProcessServerBuilder.forName(serverName)
        .addService(service)
        .intercept(userIdInterceptor())
        .build()
        .start();

    Channel channel = InProcessChannelBuilder.forName(serverName).build();
    stub = PermissionServiceGrpc.newBlockingStub(channel);
  }

  @Test
  void grantCatalogPermission_shouldDelegateToUseCase() {
    String granteeName = "alice";

    stub.grantCatalogPermission(
        GrantCatalogPermissionRequest.newBuilder()
            .setGranteeType(
                com.scalar.db.analytics.grpc.generated.auth.v1.GranteeType.GRANTEE_TYPE_USER)
            .setGranteeName(granteeName)
            .setPermission(PermissionType.PERMISSION_TYPE_CATALOG_READ)
            .setCatalogName("prod")
            .build());

    verify(useCase)
        .grantCatalogPermission(
            USER_ID,
            GranteeType.USER,
            granteeName,
            PhysicalCatalogPermission.CATALOG_READ.permission(),
            "prod");
  }

  @Test
  void grantDataSourcePermission_shouldDelegateToUseCase() {
    String granteeName = "alice";

    stub.grantDataSourcePermission(
        GrantDataSourcePermissionRequest.newBuilder()
            .setGranteeType(
                com.scalar.db.analytics.grpc.generated.auth.v1.GranteeType.GRANTEE_TYPE_USER)
            .setGranteeName(granteeName)
            .setPermission(PermissionType.PERMISSION_TYPE_DATA_SOURCE_ADMIN)
            .setCatalogName("prod")
            .setDataSourceName("ds1")
            .build());

    verify(useCase)
        .grantDataSourcePermission(
            USER_ID,
            GranteeType.USER,
            granteeName,
            PhysicalCatalogPermission.DATA_SOURCE_ADMIN.permission(),
            "prod",
            "ds1");
  }

  @Test
  void revokeCatalogPermission_shouldDelegateToUseCase() {
    String granteeName = "viewer";

    stub.revokeCatalogPermission(
        RevokeCatalogPermissionRequest.newBuilder()
            .setGranteeType(
                com.scalar.db.analytics.grpc.generated.auth.v1.GranteeType.GRANTEE_TYPE_ROLE)
            .setGranteeName(granteeName)
            .setPermission(PermissionType.PERMISSION_TYPE_DATA_SOURCE_ADMIN)
            .setCatalogName("prod")
            .build());

    verify(useCase)
        .revokeCatalogPermission(
            USER_ID,
            GranteeType.ROLE,
            granteeName,
            PhysicalCatalogPermission.DATA_SOURCE_ADMIN.permission(),
            "prod");
  }

  private static ResourcePath.Part part(PhysicalCatalogResourceType type, String name) {
    return new ResourcePath.Part(type.resourceType(), List.of(name));
  }

  @Test
  void listPermissions_shouldMapResourceNames() {
    String username = "alice";
    UUID tableId = UUID.randomUUID();
    UUID catalogId = UUID.randomUUID();
    when(useCase.listPermissions(USER_ID, username))
        .thenReturn(
            List.of(
                new EffectivePermission(
                    PhysicalCatalogPermission.TABLE_READ.permission(),
                    tableId,
                    PermissionSource.DIRECT,
                    null,
                    null,
                    new ResourcePath(
                        List.of(
                            part(PhysicalCatalogResourceType.CATALOG, "cat"),
                            part(PhysicalCatalogResourceType.DATA_SOURCE, "ds"),
                            new ResourcePath.Part(
                                PhysicalCatalogResourceType.NAMESPACE.resourceType(),
                                List.of("db", "public")),
                            part(PhysicalCatalogResourceType.TABLE, "orders")))),
                new EffectivePermission(
                    PhysicalCatalogPermission.CATALOG_READ.permission(),
                    catalogId,
                    PermissionSource.DIRECT,
                    null,
                    null,
                    new ResourcePath(List.of(part(PhysicalCatalogResourceType.CATALOG, "cat")))),
                new EffectivePermission(
                    PhysicalCatalogPermission.TABLE_READ.permission(),
                    UUID.randomUUID(),
                    PermissionSource.DIRECT,
                    null,
                    null)));

    ListPermissionsResponse response =
        stub.listPermissions(ListPermissionsRequest.newBuilder().setUsername(username).build());

    var table = response.getPermissions(0);
    assertThat(table.getCatalogName()).isEqualTo("cat");
    assertThat(table.getDataSourceName()).isEqualTo("ds");
    assertThat(table.getNamespaceNamesList()).containsExactly("db", "public");
    assertThat(table.getTableName()).isEqualTo("orders");

    var catalog = response.getPermissions(1);
    assertThat(catalog.getCatalogName()).isEqualTo("cat");
    assertThat(catalog.hasDataSourceName()).isFalse();
    assertThat(catalog.getNamespaceNamesList()).isEmpty();
    assertThat(catalog.hasTableName()).isFalse();

    var unresolved = response.getPermissions(2);
    assertThat(unresolved.hasCatalogName()).isFalse();
    assertThat(unresolved.hasTableName()).isFalse();
  }

  @Test
  void listPermissions_shouldReturnMappedResults() {
    String username = "alice";
    UUID catalogId = UUID.randomUUID();
    UUID roleId = UUID.randomUUID();

    List<EffectivePermission> permissions =
        List.of(
            new EffectivePermission(
                PhysicalCatalogPermission.CATALOG_READ.permission(),
                catalogId,
                PermissionSource.DIRECT,
                null,
                null),
            new EffectivePermission(
                PhysicalCatalogPermission.DATA_SOURCE_READ.permission(),
                catalogId,
                PermissionSource.VIA_ROLE,
                roleId,
                "viewer"));
    when(useCase.listPermissions(USER_ID, username)).thenReturn(permissions);

    ListPermissionsResponse response =
        stub.listPermissions(ListPermissionsRequest.newBuilder().setUsername(username).build());

    assertThat(response.getPermissionsList()).hasSize(2);

    var direct = response.getPermissions(0);
    assertThat(direct.getPermission()).isEqualTo(PermissionType.PERMISSION_TYPE_CATALOG_READ);
    assertThat(direct.getResourceId()).isEqualTo(catalogId.toString());
    assertThat(direct.getSource())
        .isEqualTo(
            com.scalar.db.analytics.grpc.generated.auth.v1.PermissionSource
                .PERMISSION_SOURCE_DIRECT);

    var viaRole = response.getPermissions(1);
    assertThat(viaRole.getPermission()).isEqualTo(PermissionType.PERMISSION_TYPE_DATA_SOURCE_READ);
    assertThat(viaRole.getSource())
        .isEqualTo(
            com.scalar.db.analytics.grpc.generated.auth.v1.PermissionSource
                .PERMISSION_SOURCE_VIA_ROLE);
    assertThat(viaRole.getViaRoleId()).isEqualTo(roleId.toString());
    assertThat(viaRole.getViaRoleName()).isEqualTo("viewer");
  }

  private static ServerInterceptor userIdInterceptor() {
    return new ServerInterceptor() {
      @Override
      public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
          ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        Context ctx =
            Context.current().withValue(AuthenticationInterceptor.AUTHENTICATED_USER_ID, USER_ID);
        return Contexts.interceptCall(ctx, call, headers, next);
      }
    };
  }
}
