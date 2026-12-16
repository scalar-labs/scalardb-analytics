/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.auth.authz;

import java.util.UUID;

/**
 * A reference to a resource for authorization checks. This is a non-persistent value object.
 *
 * @param resourceType the type of the resource
 * @param resourceId the unique identifier of the resource
 */
public record ResourceRef(ResourceType resourceType, UUID resourceId) {}
