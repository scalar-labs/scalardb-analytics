/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.scalar.db.analytics.auth.authz.BuiltInRole;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PhysicalCatalogPermissionTest {
  @ParameterizedTest
  @EnumSource(PhysicalCatalogPermission.class)
  void permissionIdAndName_shouldBeThoseStoredByExistingGrants(PhysicalCatalogPermission value) {
    assertThat(value.permission().id())
        .isEqualTo(UUID.nameUUIDFromBytes(("permission:" + value.name()).getBytes(UTF_8)));
    assertThat(value.permission().name()).isEqualTo(value.name());
  }

  @ParameterizedTest
  @EnumSource(PhysicalCatalogResourceType.class)
  void resourceTypeIdAndName_shouldBeThoseStoredInTheMasterData(PhysicalCatalogResourceType value) {
    assertThat(value.resourceType().id())
        .isEqualTo(UUID.nameUUIDFromBytes(("resource_type:" + value.name()).getBytes(UTF_8)));
    assertThat(value.resourceType().name()).isEqualTo(value.name());
  }

  @Test
  void permissions_shouldHaveTheResourceTypeOfTheirPrefix() {
    for (PhysicalCatalogPermission value : PhysicalCatalogPermission.values()) {
      String typeName = value.permission().resourceType().name();
      assertThat(value.name()).startsWith(typeName + "_");
    }
  }

  @Test
  void ids_shouldBeUniqueAndNotCollideWithTheSuperAdminRole() {
    Set<UUID> ids = new HashSet<>();
    for (PhysicalCatalogPermission value : PhysicalCatalogPermission.values()) {
      assertThat(ids.add(value.permission().id())).isTrue();
    }
    for (PhysicalCatalogResourceType value : PhysicalCatalogResourceType.values()) {
      assertThat(ids.add(value.resourceType().id())).isTrue();
    }
    assertThat(ids).doesNotContain(BuiltInRole.SUPERADMIN_ID);
  }

  @Test
  void of_shouldFindThePhysicalCatalogValues() {
    for (PhysicalCatalogPermission value : PhysicalCatalogPermission.values()) {
      assertThat(PhysicalCatalogPermission.of(value.permission())).contains(value);
    }
    for (PhysicalCatalogResourceType value : PhysicalCatalogResourceType.values()) {
      assertThat(PhysicalCatalogResourceType.of(value.resourceType())).contains(value);
    }
  }
}
