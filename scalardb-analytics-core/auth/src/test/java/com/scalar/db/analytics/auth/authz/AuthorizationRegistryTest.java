/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.CATEGORY;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.DELETE_FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.DOCUMENT;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_ADMIN;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_READ;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.NO_NAMES;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_FOLDER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthorizationRegistryTest {
  private static final RequirementResolver NONE = (resources, action) -> Map.of();

  @Test
  void qualifiedNames_shouldBeFormedFromTheCategory() {
    assertThat(FOLDER.qualifiedName()).isEqualTo("test:FOLDER");
    assertThat(READ_FOLDER.qualifiedName()).isEqualTo("test:ReadFolder");
    assertThat(FOLDER_READ.qualifiedName()).isEqualTo("test:FOLDER_READ");
  }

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
  void nameResolver_shouldBeTheOneRegisteredWithTheType() {
    TestAuthorizationModel model = new TestAuthorizationModel();
    UUID folderId = model.addFolder();
    UUID documentId = model.addDocument(folderId);
    AuthorizationRegistry registry = model.registry();

    Map<UUID, ResourcePath> paths =
        registry.nameResolver(DOCUMENT).resolveNames(Set.of(documentId, UUID.randomUUID()));

    assertThat(paths)
        .containsOnlyKeys(documentId)
        .extractingByKey(documentId)
        .isEqualTo(
            new ResourcePath(
                List.of(
                    new ResourcePath.Part(FOLDER, List.of("folder-" + folderId)),
                    new ResourcePath.Part(DOCUMENT, List.of("document-" + documentId)))));
  }

  @Test
  void duplicateResourceType_shouldBeRejected() {
    assertThatThrownBy(
            () ->
                AuthorizationRegistry.builder()
                    .category(CATEGORY)
                    .resourceType(FOLDER, NONE, NO_NAMES)
                    .resourceType(new ResourceType(CATEGORY, "FOLDER"), NONE, NO_NAMES)
                    .build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate name: test:FOLDER");
  }

  @Test
  void sameNameInAnotherCategory_shouldBeAccepted() {
    ResourceType other = new ResourceType(new ResourceCategory("other"), "FOLDER");

    AuthorizationRegistry registry =
        new TestAuthorizationModel()
            .registryBuilder()
            .category(other.category())
            .resourceType(other, NONE, NO_NAMES)
            .build();

    assertThat(registry.nameResolver(other)).isSameAs(NO_NAMES);
  }

  @Test
  void duplicateCategory_shouldBeRejected() {
    assertThatThrownBy(
            () -> new TestAuthorizationModel().registryBuilder().category(CATEGORY).build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate category: test");
  }

  @Test
  void resourceTypeOfUnregisteredCategory_shouldBeRejected() {
    ResourceType other = new ResourceType(new ResourceCategory("other"), "FOLDER");

    assertThatThrownBy(
            () ->
                new TestAuthorizationModel()
                    .registryBuilder()
                    .resourceType(other, NONE, NO_NAMES)
                    .build())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("unregistered category: other");
  }

  @Test
  void duplicatePermissionId_shouldBeRejected() {
    Permission sameId = new Permission(FOLDER_READ.id(), "OTHER", FOLDER, Set.of(READ_FOLDER));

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
        .hasMessageContaining("Duplicate name: test:FOLDER_READ");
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
        .hasMessageContaining("Duplicate name: test:ReadFolder");
  }

  @Test
  void permissionOfUnregisteredAction_shouldBeRejected() {
    Action unregistered = new Action("Rename", FOLDER);
    Permission permission =
        new Permission(UUID.randomUUID(), "RENAME", FOLDER, Set.of(unregistered));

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

  @Test
  void namesThatBreakTheRules_shouldBeRejected() {
    assertThatThrownBy(() -> new ResourceCategory("Physical"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ResourceCategory("a:b"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ResourceType(CATEGORY, "x:FOLDER"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Action("", FOLDER)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Permission(UUID.randomUUID(), "READ ME", FOLDER, Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
