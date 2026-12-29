/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.Catalog;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface CatalogRepository<T extends RepositoryTransactionContext> {
  Optional<Catalog> findById(T ctx, UUID id);

  /**
   * Returns the catalogs with the given IDs, in no particular order. An ID that no catalog has is
   * left out.
   */
  List<Catalog> findByIds(T ctx, Set<UUID> ids);

  Optional<Catalog> findByName(T ctx, String name);

  List<Catalog> list(T ctx);

  void create(T ctx, Catalog catalog);

  void deleteByName(T ctx, String name);

  void deleteById(T ctx, UUID id);
}
