/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.DataSource;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface DataSourceRepository<T extends RepositoryTransactionContext> {
  Optional<DataSource> findById(T ctx, UUID id);

  /**
   * Returns the data sources with the given IDs, in no particular order. An ID that no data source
   * has is left out.
   */
  List<DataSource> findByIds(T ctx, Set<UUID> ids);

  // Required for staged resolution in ScalarDB SQL implementation
  Optional<DataSource> findByCatalogIdAndName(T ctx, UUID catalogId, String name);

  void create(T ctx, DataSource dataSource);

  void deleteById(T ctx, UUID id);
}
