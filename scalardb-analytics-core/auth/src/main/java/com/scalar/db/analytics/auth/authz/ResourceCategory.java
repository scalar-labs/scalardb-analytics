/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.regex.Pattern;

/**
 * A category of resources, such as {@code physical_catalog} or {@code semantic_catalog}. Every
 * resource type belongs to one, and the qualified names of resource types, actions, and permissions
 * are formed from it, such as {@code physical_catalog:TABLE_READ}. A category is named after the
 * resources, not the product that registers them, so that it keeps its names if it moves between
 * products.
 *
 * @param name the name of the category: lowercase letters, digits, and underscores, starting with a
 *     letter
 */
public record ResourceCategory(String name) {
  private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]*");

  public ResourceCategory {
    if (!NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Invalid resource category name: " + name);
    }
  }

  /** Returns the qualified name of {@code localName} in this category. */
  String qualify(String localName) {
    return name + ":" + localName;
  }
}
