/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NoOpAuthorizationServiceTest {
  private final NoOpAuthorizationService service = new NoOpAuthorizationService();

  @Test
  void authorizeSuperAdmin_shouldAlwaysPass() {
    assertThat(service.authorizeSuperAdmin(UUID.randomUUID())).isTrue();
  }

  @Test
  void authorize_shouldAlwaysPass() {
    assertThat(
            service.authorize(
                UUID.randomUUID(),
                TestAuthorizationModel.DELETE_FOLDER,
                TestAuthorizationModel.folder(UUID.randomUUID())))
        .isTrue();
  }

  @Test
  void isAclDelegated_shouldAlwaysReturnFalse() {
    assertThat(service.isAclDelegated(TestAuthorizationModel.folder(UUID.randomUUID()))).isFalse();
  }

  @Test
  void filterAuthorized_shouldReturnAllItems() {
    UUID id1 = UUID.randomUUID();
    UUID id2 = UUID.randomUUID();

    List<UUID> result =
        service.filterAuthorized(
            UUID.randomUUID(),
            TestAuthorizationModel.READ_FOLDER,
            List.of(id1, id2),
            TestAuthorizationModel::folder);

    assertThat(result).containsExactly(id1, id2);
  }
}
