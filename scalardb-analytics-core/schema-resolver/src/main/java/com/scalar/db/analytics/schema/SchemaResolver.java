/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.schema;

import com.scalar.db.analytics.api.model.datasource.DataSourceProvider;
import com.scalar.db.analytics.api.request.schema.DataSourceSchema;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Resolves the schema of a data source that is being registered.
 *
 * <p>How a schema is resolved is a choice of the environment the catalog runs in, not of the
 * provider alone. The server connects to the source itself, while an environment that embeds the
 * catalog can resolve the schema over a connection it already has. An implementation therefore also
 * decides whether it accepts a schema supplied with the registration request. It must refuse a
 * supplied schema that it does not use with {@link SuppliedSchemaRejectedException}, rather than
 * ignore it.
 *
 * <p>An implementation reports only why it cannot resolve a schema, through the {@link
 * SchemaResolverException} family. The caller turns that into the error returned to the client and
 * validates the returned schema before it persists anything. Any other {@link RuntimeException} is
 * treated as a defect and reaches the client as an internal error, so an implementation must wrap
 * the expected failures of the libraries it uses.
 */
@FunctionalInterface
public interface SchemaResolver {

  /**
   * Resolves the schema of a data source.
   *
   * @param dataSourceId the ID of the data source being registered
   * @param provider the provider of the data source
   * @param schema the schema supplied with the registration request, or {@code null} if none was
   *     supplied
   * @return the namespaces and tables of the data source
   * @throws SuppliedSchemaRejectedException if this implementation requires a supplied schema for
   *     the provider and none was given, or does not accept one and one was given
   * @throws InvalidDataSourceConfigurationException if the data source's client library rejects the
   *     provider's configuration
   * @throws SchemaResolverException if the source cannot be read for another reason
   */
  ResolvedSchema resolve(
      UUID dataSourceId, DataSourceProvider provider, @Nullable DataSourceSchema schema);
}
