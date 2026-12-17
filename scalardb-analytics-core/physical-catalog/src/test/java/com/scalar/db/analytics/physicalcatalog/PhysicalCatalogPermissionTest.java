/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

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
  void qualifiedName_shouldBeThePhysicalCatalogCategoryAndTheConstantName(
      PhysicalCatalogPermission value) {
    assertThat(value.permission().qualifiedName()).isEqualTo("physical_catalog:" + value.name());
  }

  @ParameterizedTest
  @EnumSource(PhysicalCatalogResourceType.class)
  void resourceTypeQualifiedName_shouldBeThePhysicalCatalogCategoryAndTheConstantName(
      PhysicalCatalogResourceType value) {
    assertThat(value.resourceType().qualifiedName()).isEqualTo("physical_catalog:" + value.name());
  }

  @Test
  void permissions_shouldHaveTheResourceTypeOfTheirPrefix() {
    for (PhysicalCatalogPermission value : PhysicalCatalogPermission.values()) {
      String typeName = value.permission().resourceType().name();
      assertThat(value.name()).startsWith(typeName + "_");
    }
  }

  /**
   * Access control entries store these IDs, so changing one makes the grants of that permission
   * unreadable.
   */
  @Test
  void ids_shouldStayTheOnesStoredByAccessControlEntries() {
    assertThat(PhysicalCatalogPermission.values())
        .extracting(value -> value.name() + "=" + value.permission().id())
        .containsExactly(
            "CATALOG_READ=874156db-0664-47c6-83b0-033e3ec3d42c",
            "CATALOG_WRITE=12b63896-df44-421a-9ff2-3270c906285c",
            "CATALOG_ADMIN=f797f994-184b-45d4-b551-d62704384872",
            "DATA_SOURCE_READ=9b979df5-2424-483f-9500-8451878564fd",
            "DATA_SOURCE_ADMIN=c945a3bd-3701-48ee-b07d-83aed6917e34",
            "NAMESPACE_READ=c6636515-9ece-449a-9729-0a4c6e3dfa04",
            "TABLE_READ=1a2f72b2-4cb0-43eb-aa6e-975e7232bf29");
  }

  @Test
  void ids_shouldBeUniqueAndNotCollideWithTheSuperAdminRole() {
    Set<UUID> ids = new HashSet<>();
    for (PhysicalCatalogPermission value : PhysicalCatalogPermission.values()) {
      assertThat(ids.add(value.permission().id())).isTrue();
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
