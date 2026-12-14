/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.datasource.DataSourceProvider;
import com.scalar.db.analytics.api.request.schema.DataSourceSchema;
import com.scalar.db.analytics.schema.ResolvedSchema;
import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException.Reason;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A {@link SchemaResolver} that uses the schema supplied with the request and requires one, for
 * tests of the code that consumes the resolved schema without connecting to a source.
 */
public final class SuppliedSchemaResolver implements SchemaResolver {

  @Override
  public ResolvedSchema resolve(
      UUID dataSourceId, DataSourceProvider provider, @Nullable DataSourceSchema schema) {
    if (schema == null) {
      throw new SuppliedSchemaRejectedException(
          Reason.REQUIRED_FOR_PROVIDER, "A schema must be supplied");
    }
    return ResolvedSchema.fromSupplied(dataSourceId, schema);
  }
}
