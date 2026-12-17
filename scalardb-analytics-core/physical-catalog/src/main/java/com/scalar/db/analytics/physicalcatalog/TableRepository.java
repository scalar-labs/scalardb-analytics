/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.Table;
import com.scalar.db.analytics.api.model.TableDetail;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface TableRepository<T extends RepositoryTransactionContext> {
  Optional<Table> findById(T ctx, UUID id);

  /**
   * Returns the tables with the given IDs, in no particular order. An ID that no table has is left
   * out.
   */
  List<Table> findByIds(T ctx, Set<UUID> ids);

  List<Table> listByNamespaceId(T ctx, UUID namespaceId);

  Optional<Table> findByNamespaceIdAndName(T ctx, UUID namespaceId, String name);

  void create(T ctx, TableDetail table);

  void deleteById(T ctx, UUID id);
}
