/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.regex.Pattern;

/** The rule for the names of resource types, actions, and permissions within their category. */
final class LocalNames {
  private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

  private LocalNames() {}

  /**
   * Checks that {@code name} is letters, digits, and underscores, starting with a letter.
   *
   * @param kind what is named, for the error message
   * @param name the name to check
   * @throws IllegalArgumentException if the name breaks the rule
   */
  static void check(String kind, String name) {
    if (!NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("Invalid " + kind + " name: " + name);
    }
  }
}
