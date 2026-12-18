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
 * @param prefix the prefix of the type's name
 * @param name the name of the type under its prefix
 */
public record ResourceType(NamePrefix prefix, String name) {
  public ResourceType {
    LocalNames.check("resource type", name);
  }

  /** Returns the name qualified by the prefix, such as {@code physical_catalog:TABLE}. */
  public String qualifiedName() {
    return prefix.qualify(name);
  }
}
