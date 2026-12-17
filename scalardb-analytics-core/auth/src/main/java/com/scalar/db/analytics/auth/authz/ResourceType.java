/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

/**
 * A type of resource that can be protected by access control, such as a catalog or a table. A
 * product registers its resource types in an {@link AuthorizationRegistry}. A resource type is
 * identified by its qualified name, such as {@code physical_catalog:TABLE}.
 *
 * @param category the category the type belongs to
 * @param name the name of the type within its category
 */
public record ResourceType(ResourceCategory category, String name) {
  public ResourceType {
    LocalNames.check("resource type", name);
  }

  /** Returns the name qualified by the category, such as {@code physical_catalog:TABLE}. */
  public String qualifiedName() {
    return category.qualify(name);
  }
}
