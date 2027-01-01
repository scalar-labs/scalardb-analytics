/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.auth;

import static java.util.Objects.requireNonNull;

import com.scalar.db.analytics.auth.authn.internal.PasswordHasher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** A {@link PasswordHasher} that hashes passwords with BCrypt. */
public final class BCryptPasswordHasher implements PasswordHasher {

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

  @Override
  public String hash(CharSequence password) {
    return requireNonNull(encoder.encode(password));
  }

  @Override
  public boolean matches(CharSequence password, String hash) {
    return encoder.matches(password, hash);
  }
}
