/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BCryptPasswordHasherTest {

  private final BCryptPasswordHasher hasher = new BCryptPasswordHasher();

  @Test
  void hash_shouldReturnHashThatMatchesOnlyTheSamePassword() {
    String hash = hasher.hash("s3cret");

    assertThat(hash).isNotEqualTo("s3cret");
    assertThat(hasher.matches("s3cret", hash)).isTrue();
    assertThat(hasher.matches("wrong", hash)).isFalse();
  }

  @Test
  void hash_shouldReturnDifferentHashesForTheSamePassword() {
    // BCrypt salts every hash, so equal passwords are not recognizable from their stored hashes.
    assertThat(hasher.hash("s3cret")).isNotEqualTo(hasher.hash("s3cret"));
  }
}
