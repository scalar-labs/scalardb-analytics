/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.UUID;

/**
 * A type of resource that can be protected by access control, such as a catalog or a table. A
 * product registers its resource types in an {@link AuthorizationRegistry}.
 *
 * @param id the stable identifier of the type
 * @param name the name of the type, unique among registered types
 */
public record ResourceType(UUID id, String name) {
  public ResourceType {
    if (name.isBlank()) {
      throw new IllegalArgumentException("A resource type name must not be blank");
    }
  }
}
