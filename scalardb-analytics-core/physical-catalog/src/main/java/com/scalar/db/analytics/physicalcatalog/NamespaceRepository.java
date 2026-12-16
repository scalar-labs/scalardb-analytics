/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.Namespace;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface NamespaceRepository<T extends RepositoryTransactionContext> {
  Optional<Namespace> findById(T ctx, UUID id);

  /**
   * Returns the namespaces with the given IDs, in no particular order. An ID that no namespace has
   * is left out.
   */
  List<Namespace> findByIds(T ctx, Set<UUID> ids);

  Optional<Namespace> findByDataSourceIdAndNames(T ctx, UUID dataSourceId, List<String> names);

  void create(T ctx, Namespace namespace);

  void deleteById(T ctx, UUID id);
}
