/*
 * Copyright Scalar, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package com.scalar.db.analytics.physicalcatalog;

import com.scalar.db.analytics.api.model.Column;
import com.scalar.db.analytics.repository.transaction.RepositoryTransactionContext;
import java.util.List;
import java.util.UUID;

public interface ColumnRepository<T extends RepositoryTransactionContext> {
  List<Column> listByTableId(T ctx, UUID tableId);
}
