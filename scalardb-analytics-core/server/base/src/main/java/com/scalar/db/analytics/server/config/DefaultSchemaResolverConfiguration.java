/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.server.config;

import com.scalar.db.analytics.schema.SchemaResolver;
import com.scalar.db.analytics.server.datasource.DefaultSchemaResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declares the server's {@link SchemaResolver}.
 *
 * <p>It is separate from {@link UseCaseConfiguration} so that an environment that embeds the
 * catalog can import the use cases without it and declare its own {@link SchemaResolver} instead.
 */
@Configuration
public class DefaultSchemaResolverConfiguration {

  @Bean
  public SchemaResolver schemaResolver() {
    return new DefaultSchemaResolver();
  }
}
