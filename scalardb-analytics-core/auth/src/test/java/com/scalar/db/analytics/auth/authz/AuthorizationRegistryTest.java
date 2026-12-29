/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.DELETE_FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_ADMIN;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_READ;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_FOLDER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthorizationRegistryTest {
  private static final RequirementResolver NONE = (resources, action) -> Map.of();

  @Test
  void satisfyingPermissions_shouldBeThePermissionsThatAllowTheAction() {
    AuthorizationRegistry registry = new TestAuthorizationModel().registry();

    assertThat(registry.satisfyingPermissions(READ_FOLDER))
        .containsExactlyInAnyOrder(FOLDER_READ, FOLDER_ADMIN);
    assertThat(registry.satisfyingPermissions(DELETE_FOLDER)).containsExactly(FOLDER_ADMIN);
  }

  @Test
  void findPermission_shouldFindRegisteredPermissionsById() {
    AuthorizationRegistry registry = new TestAuthorizationModel().registry();

    assertThat(registry.findPermission(FOLDER_READ.id())).contains(FOLDER_READ);
    assertThat(registry.findPermission(UUID.randomUUID())).isEmpty();
  }

  @Test
  void duplicateResourceTypeId_shouldBeRejected() {
    ResourceType sameId = new ResourceType(FOLDER.id(), "test:OTHER");

    assertThatThrownBy(
            () ->
                AuthorizationRegistry.builder()
                    .resourceType(FOLDER, NONE)
                    .resourceType(sameId, NONE)
                    .build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate resource type ID");
  }

  @Test
  void duplicateResourceTypeName_shouldBeRejected() {
    ResourceType sameName = new ResourceType(UUID.randomUUID(), FOLDER.name());

    assertThatThrownBy(
            () ->
                AuthorizationRegistry.builder()
                    .resourceType(FOLDER, NONE)
                    .resourceType(sameName, NONE)
                    .build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate resource type name");
  }

  @Test
  void duplicatePermissionId_shouldBeRejected() {
    Permission sameId = new Permission(FOLDER_READ.id(), "test:OTHER", FOLDER, Set.of(READ_FOLDER));

    assertThatThrownBy(
            () -> new TestAuthorizationModel().registryBuilder().permission(sameId).build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate permission ID");
  }

  @Test
  void duplicatePermissionName_shouldBeRejected() {
    Permission sameName =
        new Permission(UUID.randomUUID(), FOLDER_READ.name(), FOLDER, Set.of(READ_FOLDER));

    assertThatThrownBy(
            () -> new TestAuthorizationModel().registryBuilder().permission(sameName).build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate permission name");
  }

  @Test
  void duplicateAction_shouldBeRejected() {
    assertThatThrownBy(
            () ->
                new TestAuthorizationModel()
                    .registryBuilder()
                    .action(new Action(READ_FOLDER.name(), FOLDER))
                    .build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate action");
  }

  @Test
  void permissionOfUnregisteredAction_shouldBeRejected() {
    Action unregistered = new Action("Rename", FOLDER);
    Permission permission =
        new Permission(UUID.randomUUID(), "test:RENAME", FOLDER, Set.of(unregistered));

    assertThatThrownBy(
            () -> new TestAuthorizationModel().registryBuilder().permission(permission).build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("unregistered action");
  }

  @Test
  void actionOfUnregisteredResourceType_shouldBeRejected() {
    assertThatThrownBy(() -> AuthorizationRegistry.builder().action(READ_FOLDER).build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("unregistered resource type");
  }
}
