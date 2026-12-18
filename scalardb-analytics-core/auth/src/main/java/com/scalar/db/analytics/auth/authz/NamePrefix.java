/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.regex.Pattern;

/**
 * The prefix of the names of resource types, actions, and permissions, such as {@code
 * physical_catalog}. It qualifies their names, such as {@code physical_catalog:TABLE_READ}, so that
 * names registered by different modules cannot collide; it says nothing about the resources
 * themselves. A prefix is registered once, by the module that owns the resource types under it.
 *
 * @param name the prefix: lowercase letters, digits, and underscores, starting with a letter
 */
public record NamePrefix(String name) {
  private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]*");

  public NamePrefix {
    if (!NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Invalid name prefix: " + name);
    }
  }

  /** Returns {@code localName} qualified by this prefix. */
  String qualify(String localName) {
    return name + ":" + localName;
  }
}
