/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.auth.authz.NamePrefix;
import com.scalar.db.analytics.auth.authz.ResourceRef;
import com.scalar.db.analytics.auth.authz.ResourceType;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/** The resource types of the physical catalog, all under the {@code physical_catalog} prefix. */
public enum PhysicalCatalogResourceType {
  CATALOG,
  DATA_SOURCE,
  NAMESPACE,
  TABLE;

  private final ResourceType resourceType;

  PhysicalCatalogResourceType() {
    this.resourceType = new ResourceType(Prefix.VALUE, name());
  }

  /** Returns the {@code physical_catalog} name prefix. */
  public static NamePrefix prefix() {
    return Prefix.VALUE;
  }

  /** Returns the registered resource type, such as {@code physical_catalog:TABLE}. */
  public ResourceType resourceType() {
    return resourceType;
  }

  /** Returns a reference to the resource of this type with the given ID. */
  public ResourceRef ref(UUID resourceId) {
    return new ResourceRef(resourceType, resourceId);
  }

  /** Returns the physical catalog type of {@code resourceType}, if it is one. */
  public static Optional<PhysicalCatalogResourceType> of(ResourceType resourceType) {
    return Arrays.stream(values()).filter(t -> t.resourceType.equals(resourceType)).findFirst();
  }

  /** Holds the prefix apart, because an enum constructor cannot read the enum's own statics. */
  private static final class Prefix {
    static final NamePrefix VALUE = new NamePrefix("physical_catalog");
  }
}
