/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.repository.impl.spring.repositories.authz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.auth.authz.AccessControlEntry;
import com.scalar.db.analytics.auth.authz.GranteeType;
import com.scalar.db.analytics.physicalcatalog.PhysicalCatalogPermission;
import com.scalar.db.analytics.repository.impl.spring.repository.authz.AccessControlEntryRepositoryImpl;
import com.scalar.db.analytics.repository.impl.spring.support.AbstractScalarDbIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AccessControlEntryRepositoryIntegrationTest extends AbstractScalarDbIntegrationTest {

  @Autowired private AccessControlEntryRepositoryImpl accessControlEntryRepository;

  @Test
  void createShouldPersistEntry() {
    UUID granteeId = UUID.randomUUID();
    UUID resourceId = UUID.randomUUID();
    AccessControlEntry entry =
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resourceId,
            PhysicalCatalogPermission.CATALOG_READ.permission());

    accessControlEntryRepository.create(ctx, entry);

    var found = accessControlEntryRepository.findByGrantee(ctx, GranteeType.USER, granteeId);
    assertThat(found).hasSize(1);
    assertThat(found.get(0).granteeType()).isEqualTo(GranteeType.USER);
    assertThat(found.get(0).granteeId()).isEqualTo(granteeId);
    assertThat(found.get(0).resourceId()).isEqualTo(resourceId);
    assertThat(found.get(0).permission())
        .isEqualTo(PhysicalCatalogPermission.CATALOG_READ.permission());
  }

  @Test
  void createDuplicateGranteeSamePermissionSameResourceShouldThrowEntityAlreadyExists() {
    UUID granteeId = UUID.randomUUID();
    UUID resourceId = UUID.randomUUID();
    AccessControlEntry entry =
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resourceId,
            PhysicalCatalogPermission.TABLE_READ.permission());
    accessControlEntryRepository.create(ctx, entry);

    AccessControlEntry duplicate =
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resourceId,
            PhysicalCatalogPermission.TABLE_READ.permission());

    assertThatThrownBy(() -> accessControlEntryRepository.create(ctx, duplicate))
        .isInstanceOfSatisfying(
            AnalyticsException.class,
            ex -> {
              assertThat(ex.getErrorCode())
                  .isEqualTo(AnalyticsErrorCode.PERMISSION_ALREADY_GRANTED);
              assertThat(ex.getMetadata())
                  .containsEntry("permission", "physical_catalog:TABLE_READ");
            });
  }

  @Test
  void createSameGranteeSameResourceDifferentPermissionShouldSucceed() {
    UUID granteeId = UUID.randomUUID();
    UUID resourceId = UUID.randomUUID();
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resourceId,
            PhysicalCatalogPermission.CATALOG_READ.permission()));

    assertThatCode(
            () ->
                accessControlEntryRepository.create(
                    ctx,
                    AccessControlEntry.create(
                        GranteeType.USER,
                        granteeId,
                        resourceId,
                        PhysicalCatalogPermission.CATALOG_ADMIN.permission())))
        .doesNotThrowAnyException();
  }

  @Test
  void findByGranteeShouldReturnMatchingEntries() {
    UUID granteeId = UUID.randomUUID();
    UUID resource1 = UUID.randomUUID();
    UUID resource2 = UUID.randomUUID();
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resource1,
            PhysicalCatalogPermission.CATALOG_READ.permission()));
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resource2,
            PhysicalCatalogPermission.NAMESPACE_READ.permission()));

    var entries = accessControlEntryRepository.findByGrantee(ctx, GranteeType.USER, granteeId);

    assertThat(entries).hasSize(2);
  }

  @Test
  void deleteByGranteeShouldRemoveAllEntriesForGrantee() {
    UUID granteeId = UUID.randomUUID();
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            UUID.randomUUID(),
            PhysicalCatalogPermission.CATALOG_READ.permission()));
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            UUID.randomUUID(),
            PhysicalCatalogPermission.TABLE_READ.permission()));

    accessControlEntryRepository.deleteByGrantee(ctx, GranteeType.USER, granteeId);

    assertThat(accessControlEntryRepository.findByGrantee(ctx, GranteeType.USER, granteeId))
        .isEmpty();
  }

  @Test
  void deleteByGranteeShouldNotThrowWhenNoEntries() {
    assertThatCode(
            () ->
                accessControlEntryRepository.deleteByGrantee(
                    ctx, GranteeType.USER, UUID.randomUUID()))
        .doesNotThrowAnyException();
  }

  @Test
  void deleteByResourceIdShouldRemoveAllEntriesForResource() {
    UUID grantee1 = UUID.randomUUID();
    UUID grantee2 = UUID.randomUUID();
    UUID resourceId = UUID.randomUUID();
    UUID otherResourceId = UUID.randomUUID();

    // Create ACEs for the target resource from different grantees
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            grantee1,
            resourceId,
            PhysicalCatalogPermission.CATALOG_READ.permission()));
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.ROLE,
            grantee2,
            resourceId,
            PhysicalCatalogPermission.CATALOG_ADMIN.permission()));

    // Create ACE for a different resource (should not be affected)
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            grantee1,
            otherResourceId,
            PhysicalCatalogPermission.TABLE_READ.permission()));

    accessControlEntryRepository.deleteByResourceId(ctx, resourceId);

    // Verify target resource ACEs are deleted
    assertThat(accessControlEntryRepository.findByGrantee(ctx, GranteeType.USER, grantee1))
        .hasSize(1)
        .allSatisfy(entry -> assertThat(entry.resourceId()).isEqualTo(otherResourceId));
    assertThat(accessControlEntryRepository.findByGrantee(ctx, GranteeType.ROLE, grantee2))
        .isEmpty();
  }

  @Test
  void deleteByResourceIdShouldNotThrowWhenNoEntries() {
    assertThatCode(() -> accessControlEntryRepository.deleteByResourceId(ctx, UUID.randomUUID()))
        .doesNotThrowAnyException();
  }

  @Test
  void deleteShouldRemoveSpecificEntry() {
    UUID granteeId = UUID.randomUUID();
    UUID resource1 = UUID.randomUUID();
    UUID resource2 = UUID.randomUUID();
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resource1,
            PhysicalCatalogPermission.CATALOG_READ.permission()));
    accessControlEntryRepository.create(
        ctx,
        AccessControlEntry.create(
            GranteeType.USER,
            granteeId,
            resource2,
            PhysicalCatalogPermission.NAMESPACE_READ.permission()));

    accessControlEntryRepository.delete(
        ctx,
        GranteeType.USER,
        granteeId,
        resource1,
        PhysicalCatalogPermission.CATALOG_READ.permission());

    var remaining = accessControlEntryRepository.findByGrantee(ctx, GranteeType.USER, granteeId);
    assertThat(remaining).hasSize(1);
    assertThat(remaining.get(0).resourceId()).isEqualTo(resource2);
    assertThat(remaining.get(0).permission())
        .isEqualTo(PhysicalCatalogPermission.NAMESPACE_READ.permission());
  }

  @Test
  void deleteShouldNotThrowWhenEntryMissing() {
    assertThatCode(
            () ->
                accessControlEntryRepository.delete(
                    ctx,
                    GranteeType.USER,
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    PhysicalCatalogPermission.CATALOG_READ.permission()))
        .doesNotThrowAnyException();
  }
}
