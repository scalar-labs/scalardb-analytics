/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.datasource;

import com.scalar.db.analytics.api.model.datasource.DataSourceProvider;
import com.scalar.db.analytics.api.model.datasource.DataSourceProviderVisitor;
import com.scalar.db.analytics.api.model.datasource.provider.DynamoDbProvider;
import com.scalar.db.analytics.api.model.datasource.provider.ScalarDbProvider;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.Databricks;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.MySql;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.Oracle;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.PostgreSql;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.Snowflake;
import com.scalar.db.analytics.api.model.datasource.provider.rdbms.SqlServer;
import com.scalar.db.analytics.api.request.schema.DataSourceSchema;
import com.scalar.db.analytics.datasource.jdbc.schema.DatabricksSchemaReader;
import com.scalar.db.analytics.datasource.jdbc.schema.JdbcSchemaReader;
import com.scalar.db.analytics.datasource.jdbc.schema.JdbcSchemaReaderOption;
import com.scalar.db.analytics.datasource.jdbc.schema.MySqlSchemaReader;
import com.scalar.db.analytics.datasource.jdbc.schema.OracleSchemaReader;
import com.scalar.db.analytics.datasource.jdbc.schema.PostgreSqlSchemaReader;
import com.scalar.db.analytics.datasource.jdbc.schema.SnowflakeSchemaReader;
import com.scalar.db.analytics.datasource.jdbc.schema.SqlServerSchemaReader;
import com.scalar.db.analytics.datasource.scalardb.schema.ScalarDbSchemaReader;
import com.scalar.db.analytics.schema.ResolvedSchema;
import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException;
import com.scalar.db.analytics.schema.SuppliedSchemaRejectedException.Reason;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The server's {@link SchemaResolver}: the catalog connects to the source itself.
 *
 * <p>A provider that {@linkplain DataSourceProvider#supportsSchemaResolution() supports schema
 * resolution} is read over a connection the catalog opens (JDBC for the RDBMS providers, ScalarDB
 * for ScalarDB), and a supplied schema is refused for it. Any other provider requires a supplied
 * schema, which is used as is.
 */
public final class DefaultSchemaResolver implements SchemaResolver {

  @Override
  public ResolvedSchema resolve(
      UUID dataSourceId, DataSourceProvider provider, @Nullable DataSourceSchema schema) {
    if (provider.supportsSchemaResolution()) {
      if (schema != null) {
        throw new SuppliedSchemaRejectedException(
            Reason.NOT_ALLOWED_FOR_PROVIDER,
            "Provider type '%s' resolves schemas automatically; omit manual schema."
                .formatted(provider.getType()));
      }
      return provider.accept(new ReaderVisitor(dataSourceId));
    }

    if (schema == null) {
      throw new SuppliedSchemaRejectedException(
          Reason.REQUIRED_FOR_PROVIDER,
          "Provider type '%s' requires a schema specification.".formatted(provider.getType()));
    }
    return ResolvedSchema.fromSupplied(dataSourceId, schema);
  }

  /** Reads the schema of a provider that supports schema resolution with its reader. */
  private static final class ReaderVisitor implements DataSourceProviderVisitor<ResolvedSchema> {
    private final UUID dataSourceId;

    private ReaderVisitor(UUID dataSourceId) {
      this.dataSourceId = dataSourceId;
    }

    @Override
    public ResolvedSchema visit(MySql mySql) {
      try (JdbcSchemaReader reader =
          MySqlSchemaReader.open(
              dataSourceId, mySql, JdbcSchemaReaderOption.DEFAULT, mySql.getDatabase())) {
        return reader.read();
      }
    }

    @Override
    public ResolvedSchema visit(PostgreSql postgreSql) {
      try (JdbcSchemaReader reader =
          PostgreSqlSchemaReader.open(dataSourceId, postgreSql, JdbcSchemaReaderOption.DEFAULT)) {
        return reader.read();
      }
    }

    @Override
    public ResolvedSchema visit(Oracle oracle) {
      try (JdbcSchemaReader reader =
          OracleSchemaReader.open(dataSourceId, oracle, JdbcSchemaReaderOption.DEFAULT)) {
        return reader.read();
      }
    }

    @Override
    public ResolvedSchema visit(SqlServer sqlServer) {
      try (JdbcSchemaReader reader =
          SqlServerSchemaReader.open(
              dataSourceId, sqlServer, JdbcSchemaReaderOption.DEFAULT, sqlServer.getDatabase())) {
        return reader.read();
      }
    }

    @Override
    public ResolvedSchema visit(ScalarDbProvider scalarDb) {
      return ScalarDbSchemaReader.create(dataSourceId, scalarDb).read();
    }

    @Override
    public ResolvedSchema visit(DynamoDbProvider dynamoDb) {
      throw new IllegalStateException(
          "DynamoDB does not support schema resolution, so its schema must be supplied");
    }

    @Override
    public ResolvedSchema visit(Databricks databricks) {
      try (JdbcSchemaReader reader =
          DatabricksSchemaReader.open(
              dataSourceId, databricks, JdbcSchemaReaderOption.DEFAULT, databricks.getCatalog())) {
        return reader.read();
      }
    }

    @Override
    public ResolvedSchema visit(Snowflake snowflake) {
      try (JdbcSchemaReader reader =
          SnowflakeSchemaReader.open(
              dataSourceId, snowflake, JdbcSchemaReaderOption.DEFAULT, snowflake.getDatabase())) {
        return reader.read();
      }
    }
  }
}
