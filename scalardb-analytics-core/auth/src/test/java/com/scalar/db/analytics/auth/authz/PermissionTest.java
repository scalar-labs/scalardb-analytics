/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.DOCUMENT;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.FOLDER_ADMIN;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_DOCUMENT;
import static com.scalar.db.analytics.auth.authz.TestAuthorizationModel.READ_FOLDER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PermissionTest {
  @Test
  void allows_shouldBeTrueOnlyForItsActions() {
    assertThat(FOLDER_ADMIN.allows(READ_FOLDER)).isTrue();
    assertThat(FOLDER_ADMIN.allows(READ_DOCUMENT)).isFalse();
  }

  @Test
  void actionOfAnotherResourceType_shouldBeRejected() {
    assertThatThrownBy(
            () -> new Permission(UUID.randomUUID(), "test:X", FOLDER, Set.of(READ_DOCUMENT)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void canWithActionOfAnotherResourceType_shouldBeRejected() {
    ResourceRef document = new ResourceRef(DOCUMENT, UUID.randomUUID());

    assertThatThrownBy(() -> Requirement.can(document, READ_FOLDER))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void allOfWithoutParts_shouldBeRejected() {
    assertThatThrownBy(() -> new Requirement.AllOf(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
