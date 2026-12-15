/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authn.internal;

/**
 * Hashes the passwords that the internal password backend stores, and checks a password against a
 * stored hash.
 *
 * <p>The component defines this interface so that it does not depend on a hashing library; the
 * product that assembles the catalog chooses the algorithm.
 */
public interface PasswordHasher {

  /**
   * Returns the hash of a password, to be stored in place of the password.
   *
   * @param password the password to hash
   * @return the hash
   */
  String hash(CharSequence password);

  /**
   * Returns whether a password matches a stored hash.
   *
   * @param password the password to check
   * @param hash a hash that {@link #hash} returned
   * @return {@code true} if the password matches the hash
   */
  boolean matches(CharSequence password, String hash);
}
