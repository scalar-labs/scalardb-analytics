/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.List;

/**
 * The names that identify a resource: the path from the top of its hierarchy down to the resource
 * itself. A table of the physical catalog, for example, has the path {@code [(CATALOG, [c]),
 * (DATA_SOURCE, [ds]), (NAMESPACE, [db, schema]), (TABLE, [t])]}.
 *
 * @param parts the parts of the path, from the top down; the last one is the resource itself
 */
public record ResourcePath(List<Part> parts) {
  public ResourcePath {
    if (parts.isEmpty()) {
      throw new IllegalArgumentException("A resource path needs at least one part");
    }
    parts = List.copyOf(parts);
  }

  /**
   * One level of a resource path.
   *
   * @param resourceType the type of the resource at this level
   * @param names the name of the resource at this level; more than one for a name of several parts,
   *     such as a namespace
   */
  public record Part(ResourceType resourceType, List<String> names) {
    public Part {
      names = List.copyOf(names);
    }
  }
}
