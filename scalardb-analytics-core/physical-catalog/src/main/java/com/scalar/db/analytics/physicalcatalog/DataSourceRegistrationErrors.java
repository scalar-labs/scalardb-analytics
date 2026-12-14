/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.error.AnalyticsErrorCode;
import com.scalar.db.analytics.api.error.AnalyticsException;
import com.scalar.db.analytics.api.request.RegisterDataSourceRequest;
import com.scalar.db.analytics.schema.InvalidDataSourceConfigurationException;
import com.scalar.db.analytics.schema.InvalidSchemaMetadataException;
import com.scalar.db.analytics.schema.SchemaResolverException;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException;
import java.util.Map;

/**
 * Maps a failure to resolve or validate the schema of a data source being registered to the {@link
 * AnalyticsException} returned to the caller.
 */
final class DataSourceRegistrationErrors {

  private DataSourceRegistrationErrors() {}

  /**
   * Returns the error for a member of the {@link SchemaResolverException} family thrown while
   * resolving or validating the schema of a data source.
   *
   * @param request the registration request of the data source
   * @param e the failure
   * @return the exception to throw
   */
  static AnalyticsException from(RegisterDataSourceRequest request, SchemaResolverException e) {
    return switch (e) {
      case SuppliedSchemaRejectedException rejected -> suppliedSchemaRejected(request, rejected);
      case InvalidDataSourceConfigurationException invalid ->
          invalidProviderConfiguration(request, invalid);
      case InvalidSchemaMetadataException invalid -> invalidSchemaMetadata(request, invalid);
      default -> new AnalyticsException(AnalyticsErrorCode.DATA_SOURCE_UNREACHABLE, e);
    };
  }

  /**
   * Returns the error for a schema that is supplied for a provider whose schema is resolved without
   * one, or that is missing for a provider whose schema can only be supplied.
   */
  private static AnalyticsException suppliedSchemaRejected(
      RegisterDataSourceRequest request, SuppliedSchemaRejectedException e) {
    String reason =
        switch (e.getReason()) {
          case NOT_ALLOWED_FOR_PROVIDER -> "not_allowed_for_provider";
          case REQUIRED_FOR_PROVIDER -> "required_for_provider";
        };
    return new AnalyticsException(
        AnalyticsErrorCode.INVALID_ARGUMENT,
        Map.of(
            "field", "schema_json",
            "reason", reason,
            "catalog_name", request.getCatalogName(),
            "data_source_name", request.getName(),
            "provider_type", request.getProvider().getType()));
  }

  /**
   * Returns the error for a provider whose configuration the data source's client library (such as
   * ScalarDB or a JDBC driver) rejects. The library's message is kept in the cause for server logs
   * but not returned, since it can echo configuration values, which may include credentials.
   */
  private static AnalyticsException invalidProviderConfiguration(
      RegisterDataSourceRequest request, InvalidDataSourceConfigurationException e) {
    return new AnalyticsException(
        AnalyticsErrorCode.INVALID_ARGUMENT,
        Map.of(
            "field", "provider_payload_json",
            "reason", "invalid_configuration",
            "catalog_name", request.getCatalogName(),
            "data_source_name", request.getName(),
            "provider_type", request.getProvider().getType()),
        e);
  }

  /** Returns the error for a data source whose schema contains a prohibited name. */
  private static AnalyticsException invalidSchemaMetadata(
      RegisterDataSourceRequest request, InvalidSchemaMetadataException e) {
    return new AnalyticsException(
        AnalyticsErrorCode.INVALID_SCHEMA_METADATA,
        Map.of(
            "catalog_name", request.getCatalogName(),
            "data_source_name", request.getName(),
            "field", e.getField().label(),
            "path", e.getPath(),
            "value", e.getValue()),
        e);
  }
}
